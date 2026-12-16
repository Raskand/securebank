package com.securebank.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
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

    /** Geçerliyse tüketir (siler) ve sahibini döner; geçersiz, süresi dolmuş ya da zaten kullanılmışsa boş. */
    public Optional<UUID> consume(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return Optional.ofNullable(redis.opsForValue().getAndDelete(key(token))).map(UUID::fromString);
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
}
