package com.securebank.core.concurrency;

import static com.securebank.core.concurrency.ConcurrencyExperiment.IBAN_A;
import static com.securebank.core.concurrency.ConcurrencyExperiment.IBAN_B;
import static com.securebank.core.concurrency.ConcurrencyExperiment.newAccount;
import static com.securebank.core.concurrency.ConcurrencyExperiment.newService;
import static com.securebank.core.concurrency.ConcurrencyExperiment.tl;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.model.Account;
import com.securebank.core.transfer.TransferResult;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Not: "kilitsiz sürüm yanlış sonuç verir" test EDİLMİYOR. Yarış durumu olasılıksaldır; tek çekirdekli bir CI makinesinde
 * şans eseri doğru çıkabilir ve test rastgele kırılır (flaky). Onu deney ({@code main}) gösterir; testler sadece
 * deterministik garantileri doğrular.
 */
class ConcurrencyTest {

    @Test
    void kilitliCekimde100ThreadSonundaBakiyeTamSifir() throws InterruptedException {
        ConcurrentTransferService service = newService();

        assertEquals(tl(0), ConcurrencyExperiment.withdrawConcurrently(service::withdraw));
    }

    @Test
    void yetersizBakiyedeKilitAltindaExceptionVeBakiyeDegismez() {
        ConcurrentTransferService service = newService();
        Account account = newAccount(IBAN_A);
        account.deposit(tl(5));

        assertThrows(InsufficientBalanceException.class, () -> service.withdraw(account, tl(10)));
        assertEquals(tl(5), service.balanceOf(account));
        // Exception'dan sonra kilit bırakılmış olmalı (finally): ikinci çağrı beklemeden çalışır
        service.withdraw(account, tl(5));
        assertEquals(tl(0), service.balanceOf(account));
    }

    @Test
    void fromToSirasiylaKilitDeadlockUretirVeThreadMxBeanBulur() throws InterruptedException {
        List<String> report = ConcurrencyExperiment.naiveDeadlock();

        assertEquals(2, report.size(), "iki thread birbirini beklemeli: " + report);
        assertTrue(report.stream().anyMatch(line -> line.contains("transfer-A→B")));
        assertTrue(report.stream().anyMatch(line -> line.contains("transfer-B→A")));
        // Deney sonrası JVM temiz: kalıcı deadlock kalmadı
        assertTrue(DeadlockDetector.findDeadlocks().isEmpty());
    }

    @Test
    void ibanSirasiylaKilitTersYonluTransferlerdeKilitlenmez() throws InterruptedException {
        assertTrue(ConcurrencyExperiment.orderedTransfersFinish(5_000, Duration.ofSeconds(20)));
        assertTrue(DeadlockDetector.findDeadlocks().isEmpty());
    }

    @Test
    void tersYonluTransferlerdeToplamParaKorunur() throws InterruptedException {
        ConcurrentTransferService service = newService();
        Account a = newAccount(IBAN_A);
        Account b = newAccount(IBAN_B);
        a.deposit(tl(1_000));
        b.deposit(tl(1_000));

        Thread t1 = Thread.ofPlatform().start(() -> {
            for (int i = 0; i < 2_000; i++) service.transfer(a, b, tl(1));
        });
        Thread t2 = Thread.ofPlatform().start(() -> {
            for (int i = 0; i < 1_000; i++) service.transfer(b, a, tl(1));
        });
        t1.join(20_000);
        t2.join(20_000);
        assertFalse(t1.isAlive() || t2.isAlive());

        // Para yoktan var olmaz, kaybolmaz: toplam 2.000 TL
        assertEquals(tl(2_000), service.balanceOf(a).add(service.balanceOf(b)));
    }

    @Test
    void ayniHesabaTransferTekKilitleCalisirVeSameAccountDoner() {
        ConcurrentTransferService service = newService();
        Account a = newAccount(IBAN_A);
        a.deposit(tl(10));

        assertInstanceOf(TransferResult.Failed.class, service.transfer(a, a, tl(1)));
        assertEquals(tl(10), service.balanceOf(a));
    }

    @Test
    void gorevdekiExceptionSessizceYutulmazYuzeyeCikar() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> ConcurrencyExperiment.withdrawConcurrently((account, amount) -> {
                    throw new UnsupportedOperationException("deney hatası");
                }));

        assertInstanceOf(UnsupportedOperationException.class, e.getCause());
    }
}
