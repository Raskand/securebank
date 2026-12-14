package com.securebank.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.securebank.core.exception.AccountFrozenException;
import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.exception.TransferRejectedException;
import com.securebank.core.transfer.FailureReason;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import java.util.Currency;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Gün 6: mock, stub, spy, ArgumentCaptor.
 *
 * <ul>
 *   <li><b>Mock</b> ({@code @Mock}): sahte nesne, hiçbir gerçek kod çalışmaz; "hangi metot kaç kez, hangi argümanla
 *       çağrıldı?" doğrulanır ({@code verify}). Depolar mock: test veritabanı/bellek durumuna bağlı olmasın.</li>
 *   <li><b>Stub</b> ({@code when(...).thenReturn(...)}): mock'un bir çağrıya ne DÖNECEĞİNİ belirlemek.</li>
 *   <li><b>Spy</b> ({@code @Spy}): GERÇEK nesne; metotlar gerçekten çalışır, ama çağrılar da kaydedilir.</li>
 *   <li><b>ArgumentCaptor</b>: mock'a geçirilen argümanı yakalayıp alanlarını tek tek doğrulamak.</li>
 * </ul>
 *
 * <p>{@code MockitoExtension} "strict stubs" modunda: kullanılmayan bir {@code when(...)} testi kırar
 * ({@code UnnecessaryStubbingException}). Testte gereksiz kurulum kalmaz.
 */
@ExtendWith(MockitoExtension.class)
class AccountTransferServiceTest {

    private static final Currency TRY = Currency.getInstance("TRY");
    private static final String IBAN_A = "TR330006100519786457841326";
    private static final String IBAN_B = "TR560001001234567890123456";
    private static final String IBAN_USD = "TR120004600011888000012345";

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Spy
    private AuditService audit = new AuditService();

    @Captor
    private ArgumentCaptor<Transaction> txCaptor;

    private AccountTransferService service;
    private Account from;
    private Account to;

    @BeforeEach
    void setUp() {
        service = new AccountTransferService(accountRepository, transactionRepository, audit);
        User aras = User.create("aras", "hash", Role.CUSTOMER);
        User elif = User.create("elif", "hash", Role.CUSTOMER);
        from = Account.open(IBAN_A, aras, TRY);
        to = Account.open(IBAN_B, elif, TRY);
        from.deposit(tl("1000.00"));
    }

    private static Money tl(String amount) {
        return Money.of(amount, TRY);
    }

    /** Stub: depo bu IBAN'lar sorulunca bu hesapları dönsün. */
    private void stubBothAccounts() {
        when(accountRepository.findById(IBAN_A)).thenReturn(Optional.of(from));
        when(accountRepository.findById(IBAN_B)).thenReturn(Optional.of(to));
    }

    @Nested
    class Basarili {

        @Test
        void bakiyelerDegisirIkiHesapKaydedilirMock() {
            stubBothAccounts();

            service.transfer(IBAN_A, IBAN_B, tl("250.00"));

            assertEquals(tl("750.00"), from.getBalance());
            assertEquals(tl("250.00"), to.getBalance());
            // Mock doğrulaması: save tam İKİ kez çağrıldı (gönderen + alıcı)
            verify(accountRepository, times(2)).save(any(Account.class));
            verify(accountRepository).save(from);
            verify(accountRepository).save(to);
        }

        @Test
        void kaydedilenTransactionArgumentCaptorIleDogrulanir() {
            stubBothAccounts();

            Transaction returned = service.transfer(IBAN_A, IBAN_B, tl("99.90"));

            verify(transactionRepository).save(txCaptor.capture());
            Transaction saved = txCaptor.getValue();
            assertEquals(IBAN_A, saved.fromIban());
            assertEquals(IBAN_B, saved.toIban());
            assertEquals(tl("99.90"), saved.amount());
            assertEquals(TransactionStatus.COMPLETED, saved.status());
            assertSame(returned, saved); // dönen ile kaydedilen aynı nesne
        }

        @Test
        void auditSpyGercekMetotCalisirVeCagriDogrulanir() {
            stubBothAccounts();

            Transaction tx = service.transfer(IBAN_A, IBAN_B, tl("10.00"));

            // Spy: çağrı doğrulanır...
            verify(audit).record(eq("TRANSFER"), eq(tx));
            // ...ve GERÇEK metot çalıştı: kayıt listeye eklendi, IBAN'lar maskeli
            assertEquals(1, audit.entries().size());
            String detail = audit.entries().get(0).detail();
            assertTrue(detail.startsWith("TR33****1326 → TR56****3456"), detail);
            assertFalse(detail.contains(IBAN_A), "audit kaydında tam IBAN olmamalı");
        }

        @Test
        void siraOnceHesaplarSonraIslemEnSonAudit() {
            stubBothAccounts();

            service.transfer(IBAN_A, IBAN_B, tl("1.00"));

            InOrder order = inOrder(accountRepository, transactionRepository, audit);
            order.verify(accountRepository, times(2)).save(any(Account.class));
            order.verify(transactionRepository).save(any(Transaction.class));
            order.verify(audit).record(eq("TRANSFER"), any(Transaction.class));
        }
    }

    @Nested
    class Hatalar {

        @Test
        void yetersizBakiye() {
            stubBothAccounts();

            assertThrows(InsufficientBalanceException.class, () -> service.transfer(IBAN_A, IBAN_B, tl("1000.01")));

            assertEquals(tl("1000.00"), from.getBalance());
            assertEquals(tl("0.00"), to.getBalance());
            verify(accountRepository, never()).save(any());
            verifyNoInteractions(transactionRepository);
            verify(audit, never()).record(any(), any());
        }

        @Test
        void gonderenBloke() {
            stubBothAccounts();
            from.freeze();

            assertThrows(AccountFrozenException.class, () -> service.transfer(IBAN_A, IBAN_B, tl("10.00")));
            verify(accountRepository, never()).save(any());
        }

        @Test
        void aliciBlokeIseGonderendenParaCikmaz() {
            stubBothAccounts();
            to.freeze();

            AccountFrozenException e =
                    assertThrows(AccountFrozenException.class, () -> service.transfer(IBAN_A, IBAN_B, tl("10.00")));

            assertEquals(tl("1000.00"), from.getBalance()); // para havada kalmadı
            assertTrue(e.getMessage().contains("TR56****3456"), e.getMessage()); // mesaj maskeli
            verify(accountRepository, never()).save(any());
        }

        /**
         * Characterization test (Gün 7 fix denetimi): refactor öncesi alıcı, gönderenden ÖNCE kontrol ediliyordu
         * ({@code requireCanReceive(to)}). İki hesap da kapalıyken hangi exception'ın fırladığı bu davranışa bağlı.
         */
        @Test
        void ikiHesapDaBlokeIseAlicininExceptioniFirlar() {
            stubBothAccounts();
            from.freeze();
            to.freeze();

            AccountFrozenException e =
                    assertThrows(AccountFrozenException.class, () -> service.transfer(IBAN_A, IBAN_B, tl("10.00")));

            assertTrue(e.getMessage().contains("TR56****3456"), e.getMessage());
            verify(accountRepository, never()).save(any());
        }

        @Test
        void gonderenHesapYok() {
            when(accountRepository.findById(IBAN_A)).thenReturn(Optional.empty());

            AccountNotFoundException e =
                    assertThrows(AccountNotFoundException.class, () -> service.transfer(IBAN_A, IBAN_B, tl("10.00")));

            assertEquals("ACCOUNT_NOT_FOUND", e.code());
            // Gönderen yoksa alıcı hiç sorgulanmaz
            verify(accountRepository, never()).findById(IBAN_B);
            verifyNoInteractions(transactionRepository, audit);
        }

        @Test
        void aliciHesapYok() {
            when(accountRepository.findById(IBAN_A)).thenReturn(Optional.of(from));
            when(accountRepository.findById(IBAN_B)).thenReturn(Optional.empty());

            assertThrows(AccountNotFoundException.class, () -> service.transfer(IBAN_A, IBAN_B, tl("10.00")));
            assertEquals(tl("1000.00"), from.getBalance());
        }

        @Test
        void farkliParaBirimi() {
            Account usd = Account.open(IBAN_USD, User.create("x", "hash", Role.CUSTOMER), Currency.getInstance("USD"));
            when(accountRepository.findById(IBAN_A)).thenReturn(Optional.of(from));
            when(accountRepository.findById(IBAN_USD)).thenReturn(Optional.of(usd));

            TransferRejectedException e = assertThrows(TransferRejectedException.class,
                    () -> service.transfer(IBAN_A, IBAN_USD, tl("10.00")));
            assertEquals(FailureReason.CURRENCY_MISMATCH, e.reason());
            verify(accountRepository, never()).save(any());
        }

        @Test
        void ayniHesapDepoyaGidilmedenReddedilir() {
            // Boşluklu/küçük harf yazım da aynı hesap sayılır
            TransferRejectedException e = assertThrows(TransferRejectedException.class,
                    () -> service.transfer(IBAN_A, "tr33 0006 1005 1978 6457 8413 26", tl("10.00")));
            assertEquals("SAME_ACCOUNT", e.code());

            verifyNoInteractions(accountRepository, transactionRepository, audit);
        }

        /**
         * Servisin KENDİ kuralı: tutar sıfırdan büyük olmalı. Sadece servise ulaşabilen değerler burada; negatif ve
         * 3 haneli kuruş zaten {@code Money.of}'ta reddedilir (değer nesnesi geçersiz durumda var olamaz) ve onların
         * testi {@code MoneyTest}'te. Önceki sürümde onlar da buradaydı: hata lambda içindeki {@code tl(...)}'den
         * geliyordu, servis hiç çağrılmıyordu ve {@code verifyNoInteractions} boş bir iddiaydı (Gün 6 denetimi).
         */
        @ParameterizedTest(name = "[{index}] tutar = \"{0}\"")
        @ValueSource(strings = {"0", "0.00", "0.0"})
        void sifirTutarServisteReddedilirDepoyaGidilmez(String amount) {
            Money zero = tl(amount); // geçerli bir Money: hata servisten gelmeli
            TransferRejectedException e =
                    assertThrows(TransferRejectedException.class, () -> service.transfer(IBAN_A, IBAN_B, zero));

            assertEquals("Tutar sıfırdan büyük olmalı", e.getMessage());
            verifyNoInteractions(accountRepository, transactionRepository, audit);
        }
    }
}
