package com.securebank.core.statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.InMemoryAccountRepository;
import com.securebank.core.repository.InMemoryTransactionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StatementServiceTest {

    private static final String MINE = "TR330006100519786457841326";
    private static final String OTHER = "TR560001001234567890123456";
    private static final Currency TRY = Currency.getInstance("TRY");

    private InMemoryTransactionRepository txRepo;
    private StatementService service;

    @BeforeEach
    void setUp() {
        InMemoryAccountRepository accounts = new InMemoryAccountRepository();
        accounts.save(Account.open(MINE, User.create("aras", "h", Role.CUSTOMER), TRY));
        txRepo = new InMemoryTransactionRepository();
        service = new StatementService(accounts, txRepo);
    }

    private Transaction add(String from, String to, String amount, String instant) {
        return add(from, to, amount, instant, TransactionStatus.COMPLETED);
    }

    private Transaction add(String from, String to, String amount, String instant, TransactionStatus status) {
        return txRepo.save(new Transaction(UUID.randomUUID(), from, to, Money.of(amount, TRY), status,
                Instant.parse(instant)));
    }

    @Test
    void tarihAraligiIkiUcuDahilVeTurkiyeSaatineGore() {
        Transaction before = add(OTHER, MINE, "1", "2026-10-31T20:59:00Z"); // 31 Ekim 23:59 TSİ → dışarıda
        Transaction firstDay = add(OTHER, MINE, "2", "2026-10-31T21:00:00Z"); // 1 Kasım 00:00 TSİ → içeride
        Transaction lastDay = add(MINE, OTHER, "3", "2026-11-30T20:59:00Z"); // 30 Kasım 23:59 TSİ → içeride
        Transaction after = add(MINE, OTHER, "4", "2026-11-30T21:00:00Z"); // 1 Aralık 00:00 TSİ → dışarıda

        Statement s = service.getStatement(MINE, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertEquals(List.of(lastDay, firstDay), s.transactions());
        assertFalse(s.transactions().contains(before));
        assertFalse(s.transactions().contains(after));
    }

    @Test
    void gelenVeGidenToplamlariAyriHesaplanir() {
        add(OTHER, MINE, "1000.50", "2026-11-03T09:00:00Z");
        add(OTHER, MINE, "200", "2026-11-04T09:00:00Z");
        add(MINE, OTHER, "300.25", "2026-11-05T09:00:00Z");

        Statement s = service.getStatement(MINE, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertEquals(Money.of("1200.50", TRY), s.totalIncoming());
        assertEquals(Money.of("300.25", TRY), s.totalOutgoing());
    }

    @Test
    void enYuksekBesIslemBuyuktenKucugeVeEnFazlaBes() {
        String[] amounts = {"10", "500", "75", "1000", "5", "250", "999.99"};
        for (int i = 0; i < amounts.length; i++) { // testte for serbest; kural servis koduna
            add(OTHER, MINE, amounts[i], "2026-11-1" + i + "T09:00:00Z");
        }

        Statement s = service.getStatement(MINE, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertEquals(5, s.topTransactions().size());
        assertEquals(List.of("1000.00", "999.99", "500.00", "250.00", "75.00"),
                s.topTransactions().stream().map(tx -> tx.amount().amount().toPlainString()).toList());
    }

    @Test
    void bosAraliktaToplamlarSifir() {
        Statement s = service.getStatement(MINE, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        assertTrue(s.transactions().isEmpty());
        assertEquals(Money.zero(TRY), s.totalIncoming());
        assertEquals(Money.zero(TRY), s.totalOutgoing());
    }

    @Test
    void failedVePendingIslemlerListedeGorunurAmaToplamlaraVeTop5eGirmez() {
        Transaction ok = add(MINE, OTHER, "100", "2026-11-03T09:00:00Z");
        Transaction failed = add(MINE, OTHER, "5000", "2026-11-04T09:00:00Z", TransactionStatus.FAILED);
        Transaction pending = add(OTHER, MINE, "7000", "2026-11-05T09:00:00Z", TransactionStatus.PENDING);

        Statement s = service.getStatement(MINE, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        assertEquals(List.of(pending, failed, ok), s.transactions()); // liste: hepsi, durumlarıyla
        assertEquals(Money.of("100", TRY), s.totalOutgoing()); // FAILED 5000 hesaptan çıkmadı
        assertEquals(Money.of("0", TRY), s.totalIncoming()); // PENDING 7000 henüz girmedi
        assertEquals(List.of(ok), s.topTransactions());
    }

    @Test
    void boslukluKucukHarfIbanIleBulunamazsaMesajKanonikMaskeli() {
        AccountNotFoundException e = assertThrows(AccountNotFoundException.class,
                () -> service.getStatement("tr99 0000 0000 0000 0000 0012 34", LocalDate.now(), LocalDate.now()));
        assertTrue(e.getMessage().contains("TR99****1234"), e.getMessage());
    }

    @Test
    void olmayanHesapMaskeliMesajlaAccountNotFound() {
        AccountNotFoundException e = assertThrows(AccountNotFoundException.class,
                () -> service.getStatement("TR990000000000000000001234", LocalDate.now(), LocalDate.now()));
        assertTrue(e.getMessage().contains("TR99****1234"));
    }

    @Test
    void baslangicBitistenSonraOlamaz() {
        assertThrows(IllegalArgumentException.class,
                () -> service.getStatement(MINE, LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)));
    }

    @Test
    void ekstreListeleriDegistirilemez() {
        add(OTHER, MINE, "1", "2026-11-03T09:00:00Z");
        Statement s = service.getStatement(MINE, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        assertThrows(UnsupportedOperationException.class, () -> s.transactions().clear());
    }
}
