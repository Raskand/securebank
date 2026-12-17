package com.securebank.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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

    /**
     * Gün 15 fix-2: oturumun (sid) TAMAMINI iptal et: aynı tarayıcının bütün sekmelerindeki access token'lar. Anahtar
     * access token ömrü kadar yaşar: o süreden sonra bu oturumdan kalan access token zaten yok, refresh token da
     * çıkışta silindi.
     */
    public void revokeSession(String sid, Duration accessTtl) {
        redis.opsForValue().set(sessionKey(sid), "1", accessTtl);
    }

    /** Token ya da oturumu iptal edilmiş mi; TEK Redis çağrısı ({@code EXISTS k1 k2}). */
    public boolean isRevoked(String jti, String sid) {
        List<String> keys = sid == null ? List.of(key(jti)) : List.of(key(jti), sessionKey(sid));
        Long existing = redis.countExistingKeys(keys);
        return existing != null && existing > 0;
    }

    private static String sessionKey(String sid) {
        return "auth:revoked-sid:" + sid;
    }

    private static String key(String jti) {
        return "auth:revoked:" + jti;
    }
}
