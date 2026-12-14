package com.securebank.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.securebank.app.IbanGenerator;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.UserRepository;
import java.time.Duration;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** Gün 11: satır kilidi (PESSIMISTIC_WRITE) ve @Version, gerçek PostgreSQL üzerinde iki transaction ile. */
@SpringBootTest
class LockingTest {

    private static final Currency TRY = Currency.getInstance("TRY");

    @Autowired
    AccountRepository accounts;
    @Autowired
    UserRepository users;
    @Autowired
    IbanGenerator ibans;
    @Autowired
    TransactionTemplate tx;

    private Account newAccount(String balance) {
        User owner = users.save(User.create("lk-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x",
                Role.CUSTOMER));
        Account account = Account.open(ibans.next(), owner, TRY);
        account.deposit(Money.of(balance, TRY));
        return accounts.save(account);
    }

    @Test
    void forUpdateKilidiIkinciTransactioniCommiteKadarBekletir() throws Exception {
        Account account = newAccount("10.00");
        var locked = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> holder = pool.submit(() -> tx.executeWithoutResult(s -> {
                accounts.lockForUpdate(List.of(account.getIban()));
                locked.countDown();
                sleep(Duration.ofMillis(700)); // kilit bu transaction commit edene kadar tutulur
            }));
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();

            long start = System.nanoTime();
            tx.executeWithoutResult(s -> accounts.lockForUpdate(List.of(account.getIban())));
            long waitedMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

            holder.get();
            assertThat(waitedMs).as("ikinci kilit birinci commit edene kadar beklemeli").isGreaterThan(400);
        }
    }

    @Test
    void kilitTransactionDisindaAlinamaz() {
        // Kilit transaction'la yaşar; transaction yoksa anında bırakılır ve hiçbir şeyi korumaz. MANDATORY bunu yakalar.
        assertThatThrownBy(() -> accounts.lockForUpdate(List.of("TR330006100519786457841326")))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    /**
     * @Version: iki transaction aynı hesabı (kilitsiz) okur, ikisi de değiştirir. İlk commit kazanır; ikincisinin
     * {@code UPDATE ... WHERE version = 0}'ı 0 satır günceller → OptimisticLockingFailureException (API'de 409).
     */
    @Test
    void versionIleKayipGuncellemeYakalanir() throws Exception {
        Account account = newAccount("100.00");
        var bothRead = new CountDownLatch(2);

        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> first = pool.submit(() -> tx.executeWithoutResult(s -> {
                Account a = accounts.findById(account.getIban()).orElseThrow();
                bothRead.countDown();
                await(bothRead);
                a.deposit(Money.of("1.00", TRY));
                accounts.save(a);
            }));
            Future<?> second = pool.submit(() -> tx.executeWithoutResult(s -> {
                Account a = accounts.findById(account.getIban()).orElseThrow();
                bothRead.countDown();
                await(bothRead);
                sleep(Duration.ofMillis(300)); // birincisi önce commit etsin
                a.deposit(Money.of("2.00", TRY));
                accounts.save(a);
            }));

            first.get();
            assertThatThrownBy(second::get).hasCauseInstanceOf(OptimisticLockingFailureException.class);
        }
        // Sadece birincinin yatırımı kaldı; ikincisi "son yazan kazanır" ile onu silemedi
        assertThat(accounts.findById(account.getIban()).orElseThrow().getBalance().amount())
                .isEqualByComparingTo("101.00");
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
