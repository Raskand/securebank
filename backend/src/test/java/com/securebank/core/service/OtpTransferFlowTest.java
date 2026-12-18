package com.securebank.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.InMemoryAccountRepository;
import com.securebank.core.repository.InMemoryTransactionRepository;
import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Gün 17: OTP'li transferin alan katmanı: hazırla (para hareket etmez) → tamamla / iptal. Spring'siz. */
class OtpTransferFlowTest {

    private static final Currency TRY = Currency.getInstance("TRY");
    private static final String A = "TR330006100519786457841326";
    private static final String B = "TR560001001234567890123456";
    private static final String USD_IBAN = "TR120004600011888000012345";

    private InMemoryAccountRepository accounts;
    private InMemoryTransactionRepository transactions;
    private AccountTransferService service;

    @BeforeEach
    void setUp() {
        accounts = new InMemoryAccountRepository();
        transactions = new InMemoryTransactionRepository();
        service = new AccountTransferService(accounts, transactions, new AuditService());
        Account from = Account.open(A, User.create("aras", "h", Role.CUSTOMER), TRY);
        from.deposit(tl("20000.00"));
        accounts.save(from);
        accounts.save(Account.open(B, User.create("elif", "h", Role.CUSTOMER), TRY));
    }

    private static Money tl(String amount) {
        return Money.of(amount, TRY);
    }

    private Money balance(String iban) {
        return accounts.findById(iban).orElseThrow().getBalance();
    }

    @Test
    void hazirlamaParaHareketEttirmez() {
        Transaction pending = service.prepare(A, B, tl("15000.00"), null, null, "kira");

        assertEquals(TransactionStatus.PENDING_OTP, pending.status());
        assertEquals(tl("20000.00"), balance(A));
        assertEquals(TransactionStatus.PENDING_OTP, transactions.findById(pending.id()).orElseThrow().status());
    }

    @Test
    void hazirlamaKurallariHemenKontrolEder() {
        assertThrows(InsufficientBalanceException.class, () -> service.prepare(A, B, tl("20000.01"), null, null, null));
        assertTrue(transactions.findAll().isEmpty());
    }

    @Test
    void tamamlamaParayiTasirVeDurumuCevirir() {
        Transaction done = service.complete(service.prepare(A, B, tl("15000.00"), null, null, null));

        assertEquals(TransactionStatus.COMPLETED, done.status());
        assertEquals(tl("5000.00"), balance(A));
        assertEquals(tl("15000.00"), balance(B));
        assertEquals(TransactionStatus.COMPLETED, transactions.findById(done.id()).orElseThrow().status());
    }

    @Test
    void ikinciTamamlamaReddedilirParaIkiKezCikmaz() {
        Transaction pending = service.prepare(A, B, tl("5000.00"), null, null, null);
        service.complete(pending);

        assertThrows(IllegalStateException.class, () -> service.complete(pending));
        assertEquals(tl("15000.00"), balance(A));
    }

    @Test
    void onayAnindaKurallarYenidenKontrolEdilir() {
        Transaction pending = service.prepare(A, B, tl("15000.00"), null, null, null);
        service.transfer(A, B, tl("9000.00")); // kod beklenirken bakiye harcandı

        assertThrows(InsufficientBalanceException.class, () -> service.complete(pending));
        assertEquals(TransactionStatus.PENDING_OTP, transactions.findById(pending.id()).orElseThrow().status());
    }

    @Test
    void iptalSadeceBekleyenIslemde() {
        Transaction pending = service.prepare(A, B, tl("15000.00"), null, null, null);

        assertTrue(service.cancel(pending));
        assertFalse(service.cancel(pending));
        assertThrows(IllegalStateException.class, () -> service.complete(pending));
        assertEquals(tl("20000.00"), balance(A));
    }

    @Test
    void dovizliHazirlamaKuruSabitlerTamamlamaKarsiTutariYatirir() {
        accounts.save(Account.open(USD_IBAN, accounts.findById(A).orElseThrow().getOwner(),
                Currency.getInstance("USD")));
        Transaction pending = service.prepare(A, USD_IBAN, tl("17250.00"), Money.of("500.00", "USD"),
                new BigDecimal("0.02898551"), null);

        service.complete(pending);

        assertEquals(Money.of("500.00", "USD"), balance(USD_IBAN));
        assertEquals(tl("2750.00"), balance(A));
    }
}
