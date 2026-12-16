package com.securebank.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Gün 15: çıkış yapılmış (iptal edilmiş) JWT'lerin {@code jti}'leri. Anahtar token'ın KALAN ömrü kadar yaşar: süresi
 * dolan token zaten reddedilir, kara listede tutmaya gerek yok; liste kendiliğinden temizlenir (Redis TTL).
 *
 * <p>Her istekte bir Redis {@code EXISTS}: JWT'nin "sunucuya sormadan doğrulama" avantajından bilinçli bir taviz,
 * karşılığında çıkış ANINDA geçerli. Alternatif (liste yok, 15 dk beklemek) bankacılıkta kabul edilmez.
 */
@Service
public class TokenBlacklist {

    private final StringRedisTemplate redis;
    private final Clock clock;

    public TokenBlacklist(StringRedisTemplate redis, Clock clock) {
        this.redis = redis;
        this.clock = clock;
    }

    public void revoke(String jti, Instant expiresAt) {
        Duration remaining = Duration.between(clock.instant(), expiresAt);
        if (!remaining.isNegative() && !remaining.isZero()) {
            redis.opsForValue().set(key(jti), "1", remaining);
        }
    }

    public boolean isRevoked(String jti) {
        return Boolean.TRUE.equals(redis.hasKey(key(jti)));
    }

    private static String key(String jti) {
        return "auth:revoked:" + jti;
    }
}
