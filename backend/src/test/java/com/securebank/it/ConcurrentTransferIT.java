package com.securebank.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.app.IbanGenerator;
import com.securebank.app.TransferCommand;
import com.securebank.app.TransferExecutor;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.UserRepository;
import com.securebank.support.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * Gün 16: 50 thread aynı İKİ hesap arasında karşılıklı transfer (A→B ve B→A aynı anda), gerçek PostgreSQL'de.
 *
 * <p>İki şey kanıtlanıyor:
 * <ul>
 *   <li><b>Kayıp güncelleme yok:</b> her bakiye kuruşu kuruşuna beklenen değerde. Kilitsiz "oku → hesapla → yaz"
 *   olsaydı iki thread aynı eski bakiyeyi okuyup birinin yazdığını diğeri ezerdi. Tutarlar bilinçli olarak farklı
 *   (7,33 ve 3,10): eşit tutarlarda kayıplar birbirini götürüp hatayı gizleyebilirdi.</li>
 *   <li><b>Deadlock yok:</b> A→B, A'yı sonra B'yi; B→A, B'yi sonra A'yı kilitleseydi iki transaction birbirini sonsuza
 *   dek beklerdi (PostgreSQL birini "deadlock detected" ile öldürür). {@code TransferExecutor} satırları her zaman
 *   hesap kimliği SIRASIYLA kilitler; yön ne olursa olsun kilit sırası aynı. Bir tanesi bile başarısız olsaydı
 *   {@code future.get()} istisnayı fırlatır, test kırılır.</li>
 * </ul>
 * Kapı ({@code start} latch'i): thread'ler hazır olunca aynı anda salınır; yoksa havuz onları sırayla bitirip yarışı
 * hiç oluşturmayabilirdi.
 *
 * <p>Not: Hikari havuzu varsayılan 10 bağlantı. 50 thread aynı anda başlar ama DB'de en çok 10 transaction açıktır;
 * kalan 40 thread {@code getConnection()}'da (havuz kuyruğunda, {@code connectionTimeout} 30 sn) bekler. Yarış yine
 * gerçek: 10 transaction aynı iki satır için {@code FOR UPDATE} kilidinde sıraya girer.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
// Kilit beklemesi sınırlı: bir hata (ör. kilit sırası bozulması) olursa sorgu 10 sn'de hata verir, test asılı kalmaz
@TestPropertySource(properties = "spring.datasource.hikari.connection-init-sql=SET lock_timeout = '10s'")
class ConcurrentTransferIT {

    private static final Currency TRY = Currency.getInstance("TRY");
    private static final int THREADS = 50;

    @Autowired
    TransferExecutor executor;
    @Autowired
    AccountRepository accounts;
    @Autowired
    UserRepository users;
    @Autowired
    IbanGenerator ibans;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void elliThreadCaprazTransferdeBakiyelerKurusuKurusunaDogruVeDeadlockYok() throws Exception {
        User owner = users.save(User.create("ct-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x",
                Role.CUSTOMER));
        Account a = funded(owner, "1000.00");
        Account b = funded(owner, "1000.00");

        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Transaction>> results = new ArrayList<>();
        // Gün 17 (Gün 16 denetimi, Sorun 3): try-with-resources DEĞİL. ExecutorService.close() bütün görevlerin
        // bitmesini bekler; takılan bir thread varken get()'in zaman aşımı testi kırmaz, close() sonsuza dek bekler.
        // finally'deki shutdownNow() bekleyenleri (start.await()) keser; DB'de takılan sorguyu lock_timeout keser.
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            for (int i = 0; i < THREADS; i++) {
                boolean aToB = i % 2 == 0;
                TransferCommand command = aToB
                        ? new TransferCommand(a.getIban(), b.getIban(), Money.of("7.33", TRY), "ab-" + i)
                        : new TransferCommand(b.getIban(), a.getIban(), Money.of("3.10", TRY), "ba-" + i);
                String key = "ct-" + UUID.randomUUID();
                String requestHash = "%064d".formatted(i); // sütun: SHA-256 hex (64)
                results.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return executor.transfer(command, key, requestHash);
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<Transaction> result : results) {
                // Deadlock ya da kilit zaman aşımı → ExecutionException; askıda kalma → TimeoutException
                assertThat(result.get(60, TimeUnit.SECONDS).status().name()).isEqualTo("COMPLETED");
            }
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).as("thread'ler durmalı").isTrue();
        }

        // 25 × 7,33 = 183,25 çıktı, 25 × 3,10 = 77,50 girdi
        assertThat(balance(a)).isEqualTo("894.25");
        assertThat(balance(b)).isEqualTo("1105.75");
        assertThat(jdbc.queryForObject("""
                select count(*) from transactions t
                join accounts f on f.id = t.from_account_id
                where f.iban in (?, ?) and t.status = 'COMPLETED'""", Integer.class, a.getIban(), b.getIban()))
                .isEqualTo(THREADS);
    }

    private Account funded(User owner, String amount) {
        Account account = Account.open(ibans.next(), owner, TRY);
        account.deposit(Money.of(amount, TRY));
        return accounts.save(account);
    }

    /** Doğrudan DB'den, metin olarak: önbellek ya da double dönüşümü araya girmesin. */
    private String balance(Account account) {
        return jdbc.queryForObject("select balance::text from accounts where iban = ?", String.class,
                account.getIban());
    }
}
