package com.securebank.core.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.securebank.core.exception.DuplicateAccountException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import java.util.Currency;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryAccountRepositoryTest {

    private static final Currency TRY = Currency.getInstance("TRY");
    private static final String IBAN_A = "TR330006100519786457841326";
    private static final String IBAN_B = "TR560001001234567890123456";

    private InMemoryAccountRepository repo;
    private User aras;
    private User elif;

    @BeforeEach
    void setUp() {
        repo = new InMemoryAccountRepository();
        aras = User.create("aras", "hash", Role.CUSTOMER);
        elif = User.create("elif", "hash", Role.CUSTOMER);
    }

    @Test
    void kaydetVeIbanIleBul() {
        Account a = repo.save(Account.open(IBAN_A, aras, TRY));
        assertSame(a, repo.findById(IBAN_A).orElseThrow());
        assertTrue(repo.existsById(IBAN_A));
    }

    @Test
    void olmayanHesapIcinOptionalBos() {
        assertTrue(repo.findById("TR000000000000000000000000").isEmpty());
    }

    @Test
    void ayniIbanIleIkinciHesapEngellenirIlkiKorunur() {
        Account first = repo.save(Account.open(IBAN_A, aras, TRY));
        Account impostor = Account.open(IBAN_A, elif, TRY);

        assertThrows(DuplicateAccountException.class, () -> repo.save(impostor));
        assertSame(first, repo.findById(IBAN_A).orElseThrow());
        assertEquals(1, repo.findAll().size());
    }

    @Test
    void ayniHesabiTekrarKaydetmekGuncellemedir() {
        Account a = repo.save(Account.open(IBAN_A, aras, TRY));
        a.deposit(Money.of("10", TRY));
        repo.save(a);
        assertEquals(Money.of("10", TRY), repo.findById(IBAN_A).orElseThrow().getBalance());
        assertEquals(1, repo.findAll().size());
    }

    @Test
    void sahibeGoreBulEklemeSirasiyla() {
        Account a1 = repo.save(Account.open(IBAN_A, aras, TRY));
        repo.save(Account.open(IBAN_B, elif, TRY));
        Account a2 = repo.save(Account.open("TR120004600011888000012345", aras, Currency.getInstance("USD")));

        assertEquals(List.of(a1, a2), repo.findByOwner(aras.getId()));
        assertEquals(1, repo.findByOwner(elif.getId()).size());
    }

    @Test
    void silme() {
        repo.save(Account.open(IBAN_A, aras, TRY));
        assertTrue(repo.deleteById(IBAN_A));
        assertFalse(repo.deleteById(IBAN_A));
        assertTrue(repo.findAll().isEmpty());
    }

    @Test
    void findAllDegistirilemez() {
        repo.save(Account.open(IBAN_A, aras, TRY));
        List<Account> all = repo.findAll();
        assertThrows(UnsupportedOperationException.class, all::clear);
        assertEquals(1, repo.findAll().size());
    }

    @Test
    void hicHesabiOlmayanKullaniciIcinBosListe() {
        repo.save(Account.open(IBAN_A, aras, TRY));
        assertEquals(List.of(), repo.findByOwner(elif.getId()));
    }

    @Test
    void findByOwnerNullIcinNpe() {
        assertThrows(NullPointerException.class, () -> repo.findByOwner(null));
    }

    @Test
    void boslukluVeKucukHarfIbanIleDeBulunurVeSilinir() {
        Account a = repo.save(Account.open(IBAN_A, aras, TRY));
        String typed = "tr33 0006 1005 1978 6457 8413 26";

        assertSame(a, repo.findById(typed).orElseThrow());
        assertTrue(repo.deleteById(typed));
        assertFalse(repo.existsById(IBAN_A));
    }

    /**
     * Gün 9 (Gün 8 denetimi): depo artık Spring singleton'ı, istekler paralel. Aynı IBAN'ı 50 thread aynı anda
     * kaydetmeye çalışırsa kilitsiz "kontrol et, sonra yaz" iki kaydı da kabul edebilirdi. Tam olarak biri başarılı olmalı.
     */
    @Test
    void ayniIbanEszamanliKayittaSadeceBiriBasarili() throws Exception {
        int threads = 50;
        var start = new CountDownLatch(1);
        var successes = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    start.await();
                    try {
                        repo.save(Account.open(IBAN_A, aras, TRY));
                        successes.incrementAndGet();
                    } catch (DuplicateAccountException expected) {
                        // beklenen: biri kazandı
                    }
                    return null;
                });
            }
            start.countDown();
        }
        assertEquals(1, successes.get());
        assertEquals(1, repo.findAll().size());
    }

    @Test
    void eszamanliFarkliKayitlarKaybolmaz() throws Exception {
        int threads = 100;
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(16)) {
            for (int i = 0; i < threads; i++) {
                String iban = "TR%024d".formatted(i);
                pool.submit(() -> {
                    start.await();
                    repo.save(Account.open(iban, aras, TRY));
                    return null;
                });
            }
            start.countDown();
        }
        assertEquals(threads, repo.findAll().size());
    }
}
