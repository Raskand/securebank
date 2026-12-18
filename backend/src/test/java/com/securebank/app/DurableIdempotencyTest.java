package com.securebank.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.repository.UserRepository;
import java.util.Currency;
import java.util.UUID;
import com.securebank.security.SecureBankUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Gün 11 (Gün 10 denetimi): kalıcı idempotency yolu. "Yeniden başlatma" taklidi: bellekteki {@link IdempotencyStore}
 * boş yeni bir servis örneği, aynı veritabanı. Bellek anahtarı bilmiyor; DB'deki {@code transactions.idempotency_key}
 * ikinci transferi engellemeli.
 */
@SpringBootTest
class DurableIdempotencyTest {

    private static final Currency TRY = Currency.getInstance("TRY");

    @Autowired
    TransferApplicationService service;
    @Autowired
    TransferExecutor executor;
    @Autowired
    TransactionRepository transactions;
    @Autowired
    AccountApplicationService accountService;
    @Autowired
    IdempotencyRecords records;
    @Autowired
    AccountRepository accounts;
    @Autowired
    UserRepository users;
    @Autowired
    IbanGenerator ibans;
    @Autowired
    CurrentUserProvider currentUser;

    @Autowired
    StringRedisTemplate redis;

    /**
     * Gün 17: depo artık Redis'te; "yeniden başlatma" Redis'i boşaltmaz. Kalıcılık senaryosu artık: Redis anahtarı
     * kayboldu (24 saatlik TTL doldu, Redis yeniden kuruldu ya da veri silindi). İkinci savunma hattı DB'deki UNIQUE
     * sütun: ikinci transferi o engellemeli.
     */
    private TransferApplicationService restarted(String clientKey) {
        redis.delete(IdempotencyStore.PREFIX + me.getId() + ":" + clientKey);
        return service;
    }

    private User me;

    /** Gün 13: servisler oturumdaki kullanıcıyı SecurityContext'ten alıyor; HTTP olmadan testte elle konur. */
    @BeforeEach
    void authenticate() {
        me = users.save(User.create("di-me-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x",
                Role.CUSTOMER));
        var details = new SecureBankUserDetails(me);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static TransferCommand command(Account from, Account to, String amount) {
        return new TransferCommand(from.getIban(), to.getIban(), Money.of(amount, TRY), "kira");
    }

    private Account account(User owner, String balance) {
        Account a = Account.open(ibans.next(), owner, TRY);
        if (Money.of(balance, TRY).isPositive()) {
            a.deposit(Money.of(balance, TRY));
        }
        return accounts.save(a);
    }

    private User stranger() {
        return users.save(User.create("di-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x", Role.CUSTOMER));
    }

    @Test
    void yenidenBaslatmaSonrasiAyniAnahtarIkinciTransferYapmaz() {
        Account from = account(me, "100.00");
        Account to = account(stranger(), "0");
        String key = UUID.randomUUID().toString();

        Transaction first = service.transfer(key, command(from, to, "30.00"));
        Transaction again = restarted(key).transfer(key, command(from, to, "30.00"));

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(accounts.findById(from.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("70");
    }

    @Test
    void yenidenBaslatmaSonrasiAyniAnahtarFarkliIstekReddedilir() {
        Account from = account(me, "100.00");
        Account to = account(stranger(), "0");
        String key = UUID.randomUUID().toString();
        service.transfer(key, command(from, to, "30.00"));

        assertThatThrownBy(() -> restarted(key).transfer(key, command(from, to, "31.00")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertThat(accounts.findById(from.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("70");
    }

    /** Gün 17: anahtar Redis'te {@code SET NX EX 86400}: değer DONE + istek özeti + işlem id, ömür ~24 saat. */
    @Test
    void anahtarRedisteYirmiDortSaatDoneOlarakTutulur() {
        Account from = account(me, "100.00");
        Account to = account(stranger(), "0");
        String key = UUID.randomUUID().toString();

        Transaction done = service.transfer(key, command(from, to, "5.00"));

        String redisKey = IdempotencyStore.PREFIX + me.getId() + ":" + key;
        assertThat(redis.opsForValue().get(redisKey)).startsWith("DONE|").endsWith("|" + done.id());
        assertThat(redis.getExpire(redisKey)).isBetween(86_400L - 60, 86_400L);
    }

    /** İş hatası anahtarı tutmaz: para hareket etmedi, aynı anahtarla tekrar deneme kuralları yeniden değerlendirir. */
    @Test
    void isHatasindaAnahtarSerbestKalir() {
        Account from = account(me, "1.00");
        Account to = account(stranger(), "0");
        String key = UUID.randomUUID().toString();

        assertThatThrownBy(() -> service.transfer(key, command(from, to, "5.00")))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(redis.hasKey(IdempotencyStore.PREFIX + me.getId() + ":" + key)).isFalse();
    }

    @Autowired
    IdempotencyStore store;

    /**
     * Gün 17 fix: PENDING kısa ömürlü (60 sn), DONE 24 saat. İşlem sürerken anahtar en fazla 60 sn yaşar: süreç
     * çökerse anahtar bir gün boyunca "işleniyor" (409) kalmaz.
     */
    @Test
    void pendingKisaDoneUzunOmurlu() {
        Account from = account(me, "10.00");
        Account to = account(stranger(), "0");
        String key = "ttl-" + UUID.randomUUID();
        long[] pendingTtl = new long[1];

        store.execute(key, "parmak-izi", () -> {
            pendingTtl[0] = redis.getExpire(IdempotencyStore.PREFIX + key);
            return executor.transfer(command(from, to, "1.00"), key, "%064d".formatted(1));
        }, transactions::findById);

        assertThat(pendingTtl[0]).isBetween(1L, 60L);
        assertThat(redis.getExpire(IdempotencyStore.PREFIX + key)).isGreaterThan(86_000L);
    }
}
