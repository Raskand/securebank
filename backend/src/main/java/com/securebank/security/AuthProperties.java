package com.securebank.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Gün 15: oturum ayarları ({@code securebank.auth.*}).
 *
 * @param jwtSecret           HS256 imza anahtarı. Ortam değişkeninden ({@code JWT_SECRET}); kodda varsayılanı YOK
 *                            (dev profili hariç). En az 32 bayt: HS256 anahtarı özet uzunluğundan (256 bit) kısa olamaz.
 * @param issuer              token'ı kimin verdiği ({@code iss}); başka bir sistemin token'ı kabul edilmesin
 * @param accessTtl           erişim token'ı ömrü (15 dk): çalınırsa zarar penceresi kısa
 * @param refreshTtl          yenileme token'ı ömrü (7 gün)
 * @param refreshCookieSecure refresh cookie'si sadece HTTPS'te gönderilsin (dev'de http://localhost için kapatılabilir)
 * @param allowedOrigins      CORS: tarayıcıdan doğrudan çağırabilecek önyüz adresleri (React dev sunucusu)
 */
@ConfigurationProperties("securebank.auth")
public record AuthProperties(
        String jwtSecret,
        String issuer,
        Duration accessTtl,
        Duration refreshTtl,
        boolean refreshCookieSecure,
        List<String> allowedOrigins) {

    public static final int MIN_SECRET_BYTES = 32;

    /** Uygulama açılırken: zayıf ya da eksik anahtarla hiç başlamasın (fail fast), ilk istekte değil. */
    public AuthProperties {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("securebank.auth.jwt-secret (JWT_SECRET) en az " + MIN_SECRET_BYTES
                    + " bayt olmalı");
        }
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }

    /** Record'un otomatik toString'i anahtarı log'a yazmasın. */
    @Override
    public String toString() {
        return "AuthProperties[issuer=" + issuer + ", accessTtl=" + accessTtl + ", refreshTtl=" + refreshTtl
                + ", jwtSecret=***]";
    }
}
