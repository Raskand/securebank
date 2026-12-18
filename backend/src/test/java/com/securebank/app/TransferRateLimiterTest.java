package com.securebank.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Gün 17: dakikalık transfer sınırı, gerçek Redis ile. Sınır uygulamada 10; burada 3 ve sabit saatle kurulur: pencere
 * sınırı ve Retry-After deterministik.
 */
@SpringBootTest
class TransferRateLimiterTest {

    /** Dakikanın 45. saniyesi: pencerenin bitimine 15 sn */
    private static final Instant AT = Instant.parse("2026-12-18T10:15:45Z");

    @Autowired
    StringRedisTemplate redis;

    private TransferRateLimiter limiter(Instant now) {
        return new TransferRateLimiter(redis, 3, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void sinirAsilincaRetryAfterPencereninBitimine() {
        UUID user = UUID.randomUUID();
        var limiter = limiter(AT);
        limiter.check(user);
        limiter.check(user);
        limiter.check(user);

        assertThatThrownBy(() -> limiter.check(user))
                .isInstanceOfSatisfying(TooManyTransfersException.class,
                        e -> assertThat(e.retryAfter()).isEqualTo(Duration.ofSeconds(15)));
    }

    @Test
    void sayacKullaniciBasinaVeDakikaBasina() {
        UUID user = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            limiter(AT).check(user);
        }
        limiter(AT).check(UUID.randomUUID()); // başka kullanıcı etkilenmez
        limiter(AT.plusSeconds(15)).check(user); // yeni dakika: sayaç sıfır
    }

    @Test
    void anahtarPencereKadarYasar() {
        UUID user = UUID.randomUUID();
        limiter(AT).check(user);

        String key = "rl:transfer:" + user + ":" + AT.toEpochMilli() / 60_000;
        assertThat(redis.getExpire(key)).isBetween(1L, 60L);
    }
}
