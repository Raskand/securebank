package com.securebank.app;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Gün 17: kullanıcı başına dakikalık transfer deneme sınırı (sabit pencere, fixed window), Redis {@code INCR}.
 *
 * <p>Anahtar {@code rl:transfer:<kullanıcı>:<dakika>}. İlk {@code INCR} 1 döner ve anahtara 60 sn ömür verilir;
 * sınırı aşan istek 429 ve pencerenin bitimine kalan süre ({@code Retry-After}). {@code INCR} atomik: eşzamanlı
 * istekler sayacı kaçırmaz.
 *
 * <p><b>Neden sabit pencere, token bucket değil?</b> Tek {@code INCR} + {@code EXPIRE}, anlaşılır ve yeterli. Bilinen
 * zaafı: pencere sınırında kısa süreli 2× patlama (59. saniyede N, 61. saniyede N). Token bucket bunu yumuşatır ama
 * Redis'te Lua ile durum (jeton sayısı + son dolum zamanı) tutmak gerekir.
 *
 * <p><b>Redis yoksa</b> sınır uygulanmaz (fail-open): sınırlama koruyucu bir kolaylık; asıl korumalar (idempotency,
 * günlük limit, OTP) Redis'e bağlı değil. Kimlik doğrulamadaki kara listenin tersine: orada fail-closed.
 */
@Component
public class TransferRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(TransferRateLimiter.class);
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final StringRedisTemplate redis;
    private final int perMinute;
    private final Clock clock;

    public TransferRateLimiter(StringRedisTemplate redis,
            @Value("${securebank.transfers.rate-limit-per-minute:10}") int perMinute, Clock clock) {
        this.redis = redis;
        this.perMinute = perMinute;
        this.clock = clock;
    }

    /** @throws TooManyTransfersException bu dakikada sınır aşıldı */
    public void check(UUID userId) {
        long nowMillis = clock.millis();
        long window = nowMillis / WINDOW.toMillis();
        String key = "rl:transfer:" + userId + ":" + window;
        Long count;
        try {
            count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, WINDOW);
            }
        } catch (DataAccessException e) {
            log.warn("Transfer sınırı Redis'e ulaşılamadığı için uygulanmadı ({})", e.getMessage());
            return;
        }
        if (count != null && count > perMinute) {
            long remaining = (window + 1) * WINDOW.toMillis() - nowMillis;
            throw new TooManyTransfersException(Duration.ofMillis(Math.max(1000, remaining)));
        }
    }
}
