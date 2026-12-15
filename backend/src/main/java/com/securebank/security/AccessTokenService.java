package com.securebank.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Gün 13: erişim token'ı. <b>Opak referans token</b>: 32 rastgele baytın kendisi hiçbir bilgi taşımaz; Redis'te
 * {@code auth:token:<SHA-256(token)>} → kullanıcı kimliği, 30 dakika ömürle.
 *
 * <p><b>Neden şimdilik JWT değil?</b> JWT Gün 15'in konusu (access + refresh, blacklist). Bugün login'in uçtan uca
 * çalışması ve geçici {@code permitAll}'ın kalkması gerekiyor. Opak token'ın artısı: çıkışta anında geçersiz olur
 * (Redis'ten silinir), içinde okunabilir bilgi yoktur. Eksisi: her istekte Redis'e bir sorgu (JWT imzayı yerelde
 * doğrular). Önyüz sözleşmesi ({@code accessToken} + {@code expiresIn}) Gün 15'te aynı kalacak.
 *
 * <p>Neden cookie değil de {@code Authorization} header? Cookie'yi tarayıcı her isteğe kendiliğinden ekler; o zaman CSRF
 * koruması şart olurdu. Header'ı sadece bizim kodumuz ekler. Token bellekte tutulur (localStorage'da değil: XSS ile
 * çalınamasın); sayfa yenilenince yeniden giriş gerekir, Gün 15'te HttpOnly refresh cookie'si çözecek.
 *
 * <p>Redis'te token'ın kendisi değil özeti (hash) saklanır: Redis dökümü ele geçse bile kullanılabilir token yoktur.
 */
@Service
public class AccessTokenService {

    public static final Duration TTL = Duration.ofMinutes(30);

    private final StringRedisTemplate redis;
    private final SecureRandom random = new SecureRandom();

    public AccessTokenService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String issue(UUID userId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(key(token), userId.toString(), TTL);
        return token;
    }

    public Optional<UUID> resolve(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return Optional.ofNullable(redis.opsForValue().get(key(token))).map(UUID::fromString);
    }

    public void revoke(String token) {
        redis.delete(key(token));
    }

    private static String key(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return "auth:token:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
