package com.securebank.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.securebank.core.model.User;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Gün 15: erişim token'ı artık JWT (Gün 13'te Redis'te opak token'dı). İmzalı (HS256), içinde kullanıcı kimliği,
 * rol, {@code jti} ve bitiş zamanı var; sunucu DB'ye ya da Redis'e sormadan imzayı ve süreyi YERELDE doğrular.
 *
 * <p><b>Bedeli:</b> JWT verildiği anda "dışarıda"dır; sunucu onu geri alamaz. Bu yüzden ömrü kısa (15 dk) ve çıkışta
 * {@code jti} kalan ömrü kadar Redis kara listesine yazılır ({@link TokenBlacklist}). Uzun oturum, ayrı ve sunucuda
 * tutulan refresh token'la ({@link RefreshTokenService}) sağlanır.
 *
 * <p><b>Doğrulama sırası</b> (biri tutmazsa boş döner, sebep söylenmez):
 * <ol>
 *   <li>Algoritma TAM OLARAK HS256: başlıktaki {@code alg}'a güvenilmez ({@code alg: none} ya da RS256/HS256
 *       karışıklığı saldırıları);</li>
 *   <li>imza bizim anahtarımızla;</li>
 *   <li>{@code iss} bizim, {@code exp} geçmemiş ({@link Clock} ile, testte sabitlenebilir).</li>
 * </ol>
 */
@Service
public class JwtService {

    static final String ROLES = "roles";
    static final String USERNAME = "username";
    static final String SID = "sid";

    private final AuthProperties properties;
    private final Clock clock;
    private final MACSigner signer;
    private final MACVerifier verifier;

    public JwtService(AuthProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        byte[] secret = properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
        try {
            this.signer = new MACSigner(secret);
            this.verifier = new MACVerifier(secret);
        } catch (JOSEException e) {
            throw new IllegalStateException("JWT anahtarı geçersiz", e);
        }
    }

    /**
     * @param sid oturum kimliği (Gün 15 fix-2): girişte üretilir, refresh rotasyonunda korunur. Aynı tarayıcının bütün
     *            sekmeleri aynı refresh cookie'sini, dolayısıyla aynı {@code sid}'i paylaşır; çıkışta {@code sid} iptal
     *            edilince HER sekmenin access token'ı anında geçersiz olur (yalnızca çıkışı yapanınki değil).
     */
    public AccessToken issue(User user, String sid) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.accessTtl());
        String jti = UUID.randomUUID().toString();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .jwtID(jti)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt))
                .claim(USERNAME, user.getUsername())
                .claim(ROLES, List.of(user.getRole().name()))
                .claim(SID, sid)
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("JWT imzalanamadı", e);
        }
        return new AccessToken(jwt.serialize(), jti, expiresAt);
    }

    /** Geçerli bir token'ın içeriği; geçersizse (bozuk, imzasız, süresi dolmuş, başka issuer) boş. */
    public Optional<Claims> verify(String token) {
        if (token == null || token.isBlank() || token.length() > 4096) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date exp = claims.getExpirationTime();
            if (exp == null || !exp.toInstant().isAfter(clock.instant())
                    || !properties.issuer().equals(claims.getIssuer()) || claims.getJWTID() == null
                    || claims.getSubject() == null) {
                return Optional.empty();
            }
            return Optional.of(new Claims(UUID.fromString(claims.getSubject()), claims.getJWTID(), exp.toInstant(),
                    claims.getStringListClaim(ROLES), claims.getStringClaim(SID)));
        } catch (ParseException | JOSEException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * Gün 16 (Gün 15 fix-3 denetimi, Sorun 1): SADECE çıkış için, süresi DOLMUŞ ama imzası ve issuer'ı doğru token'dan
     * oturum kimliği. Kurban 15 dakikadan uzun boşta kalıp çıkış yaparsa access token süresi dolmuş olur; refresh token
     * da (saldırgan önce kullandığı için) tüketilmişse sid hiçbir yerden bulunamaz ve saldırganın zinciri yaşardı.
     *
     * <p>Güvenli çünkü sonuç kimlik doğrulamada KULLANILMAZ: süresi dolmuş token ile yapılabilecek tek şey kendi
     * oturumunu kapatmak. İmza yine zorunlu: sahte bir token'la başkasının oturumu kapatılamaz.
     */
    public Optional<String> sessionIdForLogout(String token) {
        if (token == null || token.isBlank() || token.length() > 4096) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)
                    || !properties.issuer().equals(jwt.getJWTClaimsSet().getIssuer())) {
                return Optional.empty();
            }
            return Optional.ofNullable(jwt.getJWTClaimsSet().getStringClaim(SID));
        } catch (ParseException | JOSEException e) {
            return Optional.empty();
        }
    }

    /** {@code token} log'a düşmesin. */
    public record AccessToken(String token, String jti, Instant expiresAt) {
        @Override
        public String toString() {
            return "AccessToken[jti=" + jti + ", expiresAt=" + expiresAt + ", token=***]";
        }
    }

    /** @param sid oturum kimliği; bu sürümden önce verilmiş token'larda yok (null), en geç 15 dk'da biterler */
    public record Claims(UUID userId, String jti, Instant expiresAt, List<String> roles, String sid) {
    }
}
