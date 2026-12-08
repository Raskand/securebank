package com.securebank.core.concurrency;

import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.service.TransferService;
import java.time.Duration;
import java.util.Currency;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Gün 5 deneyi (README "Concurrency deneyi"). Çalıştırma:
 * {@code java -cp target/classes com.securebank.core.concurrency.ConcurrencyExperiment}
 *
 * <ol>
 *   <li>100 thread aynı hesaptan çeker: kilitsiz → kayıp güncelleme (yanlış bakiye), kilitli → doğru.</li>
 *   <li>A→B ve B→A aynı anda, kilitler from→to sırasıyla alınırsa → deadlock (ThreadMXBean ile tespit).</li>
 *   <li>Kilitler IBAN sırasıyla alınırsa → aynı yük deadlock'suz biter.</li>
 * </ol>
 */
public final class ConcurrencyExperiment {

    private static final Currency TRY = Currency.getInstance("TRY");
    static final int THREADS = 100;
    static final long TASK_TIMEOUT_SECONDS = 30;
    static final int WITHDRAWALS_PER_THREAD = 1_000;
    static final String IBAN_A = "TR330006100519786457841326";
    static final String IBAN_B = "TR560001001234567890123456";

    private ConcurrencyExperiment() {}

    public static void main(String[] args) throws InterruptedException {
        Money unsafe = withdrawConcurrently(Account::withdraw);
        System.out.println("1a) Kilitsiz  : beklenen 0.00 TRY, gerçek " + unsafe);

        ConcurrentTransferService safe = newService();
        Money locked = withdrawConcurrently(safe::withdraw);
        System.out.println("1b) Kilitli   : beklenen 0.00 TRY, gerçek " + locked);

        System.out.println("2)  from→to sırasıyla kilit, A→B + B→A:");
        naiveDeadlock().forEach(line -> System.out.println("    " + line));

        boolean finished = orderedTransfersFinish(10_000, Duration.ofSeconds(10));
        System.out.println("3)  IBAN sırasıyla kilit, 2×10.000 ters yönlü transfer bitti mi? " + finished);
    }

    // ---------------------------------------------------------------- 1. Yarış durumu (race condition)

    /**
     * {@value #THREADS} thread × {@value #WITHDRAWALS_PER_THREAD} kez 1.00 TRY çeker. Başlangıç bakiyesi tam bu kadar:
     * doğru sonuç 0.00. {@code withdraw} kilitsizse "oku → kontrol et → yaz" adımları iç içe geçer, iki thread aynı eski
     * bakiyeyi okuyup üstüne yazar ve çekilen para bakiyeden düşmez (lost update).
     */
    static Money withdrawConcurrently(WithdrawAction withdraw) throws InterruptedException {
        Account account = newAccount(IBAN_A);
        account.deposit(tl(THREADS * WITHDRAWALS_PER_THREAD));
        Money one = tl(1);
        CountDownLatch start = new CountDownLatch(1); // hepsi hazır olunca aynı anda başlasın: çakışma artar

        // ExecutorService Java 19+ AutoCloseable: close() tüm görevlerin bitmesini bekler
        try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
            List<Future<Void>> futures = new ArrayList<>(THREADS);
            for (int t = 0; t < THREADS; t++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < WITHDRAWALS_PER_THREAD; i++) {
                        withdraw.withdraw(account, one);
                    }
                    return null;
                }));
            }
            start.countDown();
            // Future'lar okunmazsa görevdeki exception SESSİZCE yutulur; sonuçta sadece "bakiye yanlış" görülür, nedeni
            // görülmez (Gün 5 denetimi). get() görevin exception'ını ExecutionException olarak yüzeye çıkarır.
            // invokeAll kullanılamaz: hepsi bitene kadar bloklar, ama görevler start.countDown()'ı bekliyor.
            for (Future<Void> future : futures) {
                try {
                    // Zaman aşımlı: takılan bir görev testi/CI'ı sonsuza kadar asılı bırakmasın
                    future.get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    throw new IllegalStateException("Çekim görevi başarısız: " + e.getCause(), e.getCause());
                } catch (TimeoutException e) {
                    pool.shutdownNow(); // görevleri kes; close() sonsuza kadar beklemesin
                    throw new IllegalStateException("Çekim görevi " + TASK_TIMEOUT_SECONDS + " sn içinde bitmedi", e);
                }
            }
        }
        return account.getBalance();
    }

    @FunctionalInterface
    interface WithdrawAction {
        void withdraw(Account account, Money amount);
    }

    // ---------------------------------------------------------------- 2. Deadlock

    /**
     * Kilitleri "önce gönderen, sonra alıcı" sırasıyla alan YANLIŞ transfer. T1: A'yı alır, B'yi bekler.
     * T2: B'yi alır, A'yı bekler. Barrier ikisinin de ilk kilidi aldığından emin olur: deadlock her seferinde oluşur.
     *
     * @return ThreadMXBean'in raporladığı kilitlenmiş thread'ler (jstack'teki "Found one Java-level deadlock" bölümü)
     */
    static List<String> naiveDeadlock() throws InterruptedException {
        ReentrantLock lockA = new ReentrantLock();
        ReentrantLock lockB = new ReentrantLock();
        CyclicBarrier bothHoldFirstLock = new CyclicBarrier(2);

        Thread t1 = Thread.ofPlatform().name("transfer-A→B").daemon().unstarted(
                () -> lockFromThenTo(lockA, lockB, bothHoldFirstLock));
        Thread t2 = Thread.ofPlatform().name("transfer-B→A").daemon().unstarted(
                () -> lockFromThenTo(lockB, lockA, bothHoldFirstLock));
        t1.start();
        t2.start();

        List<String> report = List.of();
        for (int i = 0; i < 50 && report.isEmpty(); i++) { // en fazla ~5 sn
            TimeUnit.MILLISECONDS.sleep(100);
            report = DeadlockDetector.findDeadlocks();
        }
        // Gerçek bir deadlock'tan çıkış yoktur; burada lockInterruptibly sayesinde deney temizlenebiliyor
        t1.interrupt();
        t2.interrupt();
        t1.join(2_000);
        t2.join(2_000);
        return report;
    }

    private static void lockFromThenTo(ReentrantLock from, ReentrantLock to, CyclicBarrier barrier) {
        try {
            from.lockInterruptibly();
            try {
                barrier.await();
                to.lockInterruptibly(); // burada sonsuza kadar bekler
                try {
                    // transfer burada yapılırdı
                } finally {
                    to.unlock();
                }
            } finally {
                from.unlock();
            }
        } catch (InterruptedException | BrokenBarrierException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---------------------------------------------------------------- 3. Sıralı kilit

    /** Aynı ters yönlü yük, {@link AccountLocks#withBothLocks} ile (IBAN sırası). Süre içinde bitmesi beklenir. */
    static boolean orderedTransfersFinish(int rounds, Duration timeout) throws InterruptedException {
        Account a = newAccount(IBAN_A);
        Account b = newAccount(IBAN_B);
        a.deposit(tl(1_000));
        b.deposit(tl(1_000));
        ConcurrentTransferService service = newService();

        Thread aToB = Thread.ofPlatform().name("ordered-A→B").daemon().start(
                () -> repeat(rounds, () -> service.transfer(a, b, tl(1))));
        Thread bToA = Thread.ofPlatform().name("ordered-B→A").daemon().start(
                () -> repeat(rounds, () -> service.transfer(b, a, tl(1))));
        aToB.join(timeout);
        bToA.join(timeout);
        return !aToB.isAlive() && !bToA.isAlive();
    }

    // ---------------------------------------------------------------- yardımcılar

    static ConcurrentTransferService newService() {
        return new ConcurrentTransferService(new TransferService(), new AccountLocks());
    }

    static Account newAccount(String iban) {
        User owner = User.create("deney-" + iban.substring(iban.length() - 4), "$2a$10$demoHashDemoHashDemoHa", Role.CUSTOMER);
        return Account.open(iban, owner, TRY);
    }

    static Money tl(long amount) {
        return Money.of(Long.toString(amount), TRY);
    }

    private static void repeat(int times, Runnable action) {
        for (int i = 0; i < times; i++) {
            action.run();
        }
    }
}
