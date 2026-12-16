package com.securebank.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Gün 15: yenileme (refresh) token'ı. JWT DEĞİL, opak: 32 rastgele bayt; Redis'te SHA-256 özeti → kullanıcı kimliği,
 * 7 gün ömürle. Sunucuda tutulduğu için anında iptal edilebilir; içinde okunabilir bilgi yok.
 *
 * <p><b>Rotasyon:</b> her kullanımda eskisi silinir, yenisi verilir ({@link #rotate}). Silme ve okuma TEK atomik Redis
 * komutu ({@code GETDEL}): aynı refresh token'la aynı anda gelen iki istekten sadece biri yeni token alır, çalınmış
 * bir token'ın tekrar kullanılması da reddedilir.
 *
 * <p>Önyüze HttpOnly cookie ile gider (bkz. {@code AuthController}): JavaScript okuyamaz, XSS ile çalınamaz.
 */
@Service
public class RefreshTokenService {

    /** GET + PTTL + DEL, atomik. Dönen: {değer, kalan ms} ya da {false, -2} (yok). */
    private static final DefaultRedisScript<List> GET_TTL_DELETE = new DefaultRedisScript<>("""
            local v = redis.call('GET', KEYS[1])
            if not v then return {false, -2} end
            local ttl = redis.call('PTTL', KEYS[1])
            redis.call('DEL', KEYS[1])
            return {v, ttl}""", List.class);

    private final StringRedisTemplate redis;
    private final AuthProperties properties;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(StringRedisTemplate redis, AuthProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public String issue(UUID userId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(key(token), userId.toString(), properties.refreshTtl());
        return token;
    }

    /**
     * Geçerliyse tüketir (siler) ve sahibini + kalan ömrünü döner; geçersiz, süresi dolmuş ya da zaten kullanılmışsa
     * boş. Okuma, kalan ömür ve silme TEK atomik adım (Lua): aynı token'la aynı anda gelen iki istekten sadece biri alır.
     */
    public Optional<Consumed> consume(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        List<?> result = redis.execute(GET_TTL_DELETE, List.of(key(token)));
        if (result == null || result.size() < 2 || result.get(0) == null) {
            return Optional.empty();
        }
        long ttlMillis = Long.parseLong(String.valueOf(result.get(1)));
        return Optional.of(new Consumed(token, UUID.fromString(String.valueOf(result.get(0))),
                Duration.ofMillis(Math.max(ttlMillis, 1))));
    }

    /**
     * Gün 15 fix: token tüketildikten SONRA bir altyapı hatası olursa (DB, Redis) token geri konur; yoksa kullanıcının
     * geçerli oturumu bir kesinti yüzünden yanardı ve tekrar deneme de 401 alırdı.
     */
    public void restore(Consumed consumed) {
        redis.opsForValue().set(key(consumed.token()), consumed.userId().toString(), consumed.remaining());
    }

    public void revoke(String token) {
        if (token != null && !token.isBlank() && token.length() <= 100) {
            redis.delete(key(token));
        }
    }

    private static String key(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return "auth:refresh:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tüketilen token: geri koymak için değer ve kalan ömür. {@code token} log'a düşmesin. */
    public record Consumed(String token, UUID userId, Duration remaining) {
        @Override
        public String toString() {
            return "Consumed[userId=" + userId + ", remaining=" + remaining + ", token=***]";
        }
    }
}
