package com.securebank.gateway;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.util.Date;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Gün 19: access token'ın DURUMSUZ doğrulaması: HS256 imzası, süresi, issuer'ı, kimliği. bank-service'teki
 * {@code JwtService.parse} ile aynı kurallar.
 *
 * <p>Gateway'in YAPMADIĞI: oturumun iptal edilip edilmediği (çıkış yapılmış token'ın kara listesi), kullanıcının hâlâ
 * var/aktif olduğu, rol bazlı yetki. Bunlar bank-service'te (veri orada). Gateway çöp ve süresi dolmuş token'ı içeri
 * almaz ve hız sınırı anahtarını güvenilir bir kimlikten (imzalı {@code sub}) üretir.
 */
@Component
class JwtVerifier {

    private final MACVerifier verifier;
    private final String issuer;
    private final Clock clock;

    @Autowired // iki kurucu var: Spring'in hangisini kullanacağı açıkça (diğeri testler için, Clock'lu)
    JwtVerifier(@Value("${securebank.auth.jwt-secret}") String secret,
            @Value("${securebank.auth.issuer}") String issuer) {
        this(secret, issuer, Clock.systemUTC());
    }

    JwtVerifier(String secret, String issuer, Clock clock) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            // HS256 için en az 256 bit. Boş anahtarla açılmak, imzasız token'ı kabul etmeye giden yolun ilk adımı.
            throw new IllegalStateException("securebank.auth.jwt-secret (JWT_SECRET) en az 32 bayt olmalı");
        }
        try {
            this.verifier = new MACVerifier(key);
        } catch (JOSEException e) {
            throw new IllegalStateException("JWT anahtarı geçersiz", e);
        }
        this.issuer = issuer;
        this.clock = clock;
    }

    /** Geçerliyse kullanıcının kimliği ({@code sub}); değilse boş. Ayrıntı (neden geçersiz) dışarı verilmez. */
    Optional<String> verify(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            // "alg: none" ya da başka algoritma: imza doğrulamasına hiç girmeden reddet
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date exp = claims.getExpirationTime();
            if (exp == null || !exp.toInstant().isAfter(clock.instant()) || !issuer.equals(claims.getIssuer())
                    || claims.getSubject() == null || claims.getJWTID() == null) {
                return Optional.empty();
            }
            return Optional.of(claims.getSubject());
        } catch (ParseException | JOSEException e) {
            return Optional.empty();
        }
    }
}
