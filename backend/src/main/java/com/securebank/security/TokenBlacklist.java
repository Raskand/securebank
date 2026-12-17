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
     * Gün 15 fix-2: oturumun (sid) TAMAMINI iptal et: aynı tarayıcının bütün sekmelerindeki access token'lar.
     *
     * <p>Gün 15 fix-3 (denetim): anahtar REFRESH token ömrü kadar yaşar ve refresh de ona bakar
     * ({@link #isSessionRevoked}). "Refresh token çıkışta silindi" varsayımı her zaman tutmuyor: çalınmış bir token
     * zinciri ya da çıkışla yarışan bir refresh aynı sid'le yeni token yazmış olabilir. Bu oturumdan kalabilecek en
     * uzun ömürlü token refresh token; iptal ondan önce bitmemeli. Maliyet: çıkış başına bir küçük anahtar, en çok 7 gün.
     */
    public void revokeSession(String sid, Duration ttl) {
        redis.opsForValue().set(sessionKey(sid), "1", ttl);
    }

    /** Gün 15 fix-3: refresh sırasında oturum kontrolü. */
    public boolean isSessionRevoked(String sid) {
        return Boolean.TRUE.equals(redis.hasKey(sessionKey(sid)));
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
