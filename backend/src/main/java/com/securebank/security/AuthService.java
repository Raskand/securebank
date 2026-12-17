package com.securebank.security;

import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.repository.UserRepository;
import com.securebank.persistence.AuthAuditLog;
import com.securebank.security.AuthExceptions.AuthUnavailableException;
import com.securebank.security.AuthExceptions.InvalidCredentialsException;
import com.securebank.security.AuthExceptions.LoginLockedException;
import com.securebank.security.AuthExceptions.RefreshInvalidException;
import com.securebank.security.AuthExceptions.UsernameTakenException;
import com.securebank.security.AuthExceptions.WeakPasswordException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Gün 13: kayıt ve giriş. */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final PasswordPolicy policy;
    private final AuthenticationManager authenticationManager;
    private final LoginAttemptService attempts;
    private final JwtService jwt;
    private final RefreshTokenService refreshTokens;
    private final TokenBlacklist blacklist;
    private final AuthAuditLog audit;
    private final Duration accessTtl;
    /** Gün 15 fix-3: oturum iptali bu kadar yaşar (bu oturumdan kalabilecek son refresh token'ın ömrü) */
    private final Duration refreshTtl;

    public AuthService(UserRepository users, PasswordEncoder encoder, PasswordPolicy policy,
            AuthenticationManager authenticationManager, LoginAttemptService attempts, JwtService jwt,
            RefreshTokenService refreshTokens, TokenBlacklist blacklist, AuthAuditLog audit,
            AuthProperties properties) {
        this.users = users;
        this.encoder = encoder;
        this.policy = policy;
        this.authenticationManager = authenticationManager;
        this.attempts = attempts;
        this.jwt = jwt;
        this.refreshTokens = refreshTokens;
        this.blacklist = blacklist;
        this.audit = audit;
        this.accessTtl = properties.accessTtl();
        this.refreshTtl = properties.refreshTtl();
    }

    /** Gün 15: access (JWT, 15 dk, yanıt gövdesinde) + refresh (opak, 7 gün, HttpOnly cookie'de). */
    public record LoginResult(String accessToken, Duration expiresIn, User user, String refreshToken) {
        /** Token'lar log'a düşmesin (record'un otomatik toString'i alanların hepsini yazar). */
        @Override
        public String toString() {
            return "LoginResult[user=" + user.getUsername() + ", accessToken=***, refreshToken=***]";
        }
    }

    /**
     * Kayıt: kullanıcı adı küçük harfe normalize edilir ("Aras" ile "aras" iki ayrı hesap olmasın), şifre politikası,
     * BCrypt. Rol her zaman CUSTOMER: istemci rol seçemez (ADMIN kaydı yok).
     */
    public User register(String username, String rawPassword) {
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        List<String> violations = policy.violations(normalized, rawPassword);
        if (!violations.isEmpty()) {
            throw new WeakPasswordException(violations);
        }
        if (users.findByUsername(normalized).isPresent()) {
            throw new UsernameTakenException();
        }
        User user = User.create(normalized, encoder.encode(rawPassword), Role.CUSTOMER);
        try {
            users.save(user);
        } catch (DataIntegrityViolationException raceOnUniqueUsername) {
            throw new UsernameTakenException(); // aynı adla eşzamanlı iki kayıt: uq_users_username
        }
        audit.record("REGISTER", normalized, "Yeni müşteri kaydı");
        return user;
    }

    /**
     * Giriş: (1) deneme hakkı ATOMİK ayrılır (Redis, BCrypt'ten önce); sınır aşıldıysa 423, şifreye hiç bakılmaz;
     * (2) AuthenticationManager (UserDetailsService + BCrypt); (3) hata → audit, 401 (hep AYNI mesaj); başarı → sayaç
     * sıfır, audit, token.
     */
    public LoginResult login(String username, String rawPassword, String clientIp) {
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        long attempt;
        try {
            attempt = attempts.reserve(normalized);
        } catch (DataAccessException redisDown) {
            // Gün 14 fix: Redis yoksa brute-force koruması da yok; girişi açık bırakmak (fail-open) yerine 503
            throw new AuthUnavailableException(redisDown);
        }
        if (attempts.isOverLimit(attempt)) {
            // Gün 15 fix (Gün 14 denetimi): kilit kararı Redis'ten geldi; DB kapalıyken audit 423'ü 500'e çevirmesin
            auditQuietly("LOGIN_LOCKED", normalized, "ip=" + clientIp);
            throw new LoginLockedException(attempts.lockRemaining(normalized));
        }
        SecureBankUserDetails details;
        try {
            var authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(normalized, rawPassword));
            details = (SecureBankUserDetails) authentication.getPrincipal();
        } catch (InternalAuthenticationServiceException infrastructure) {
            // Önce bu: altyapı hatası "şifre hatalı" değil. Ayrılan hak geri verilir, kullanıcı kesinti yüzünden kilitlenmez
            releaseQuietly(normalized);
            auditQuietly("LOGIN_ERROR", normalized, "ip=" + clientIp + ", " + infrastructure.getClass().getSimpleName());
            throw new AuthUnavailableException(infrastructure);
        } catch (AuthenticationException e) {
            attempts.failed(normalized, attempt);
            audit.record("LOGIN_FAILURE", normalized, "ip=" + clientIp + ", deneme=" + attempt);
            throw new InvalidCredentialsException();
        }
        attempts.reset(normalized);
        audit.record("LOGIN_SUCCESS", normalized, "ip=" + clientIp);
        return tokensFor(details.user(), UUID.randomUUID().toString()); // yeni oturum (sid)
    }

    /**
     * Gün 15: refresh token'ı TÜKETİR (tek kullanımlık) ve yeni bir çift verir (rotasyon). Geçersiz, süresi dolmuş ya da
     * daha önce kullanılmışsa 401 {@code REFRESH_INVALID}: önyüz "oturumun sona erdi" deyip girişe yönlendirir.
     */
    public LoginResult refresh(String refreshToken) {
        RefreshTokenService.Consumed consumed;
        try {
            consumed = refreshTokens.consume(refreshToken).orElseThrow(RefreshInvalidException::new);
        } catch (DataAccessException redisDown) {
            throw new AuthUnavailableException(redisDown);
        }
        // Gün 15 fix: token tüketildi. Buradan sonraki bir ALTYAPI hatasında token geri konur (oturum kesinti yüzünden
        // yanmasın, tekrar deneme çalışsın); yanıt 503. Kullanıcı yoksa (silinmiş) token geri konmaz: 401.
        try {
            // Gün 15 fix-3 (denetim): çıkış yapılmış oturumun refresh token'ı yeni token ÜRETEMEZ. Çıkış yalnızca
            // cookie'deki token'ı siler; çalınmış (saldırganın önce kullandığı) ya da yarışta yazılmış bir token aynı
            // sid'le yaşıyorsa, iptal kontrolü olmadan 15 dk sonra oturumu geri getirirdi. Token tüketildi, geri KONMAZ.
            if (consumed.sid() != null && blacklist.isSessionRevoked(consumed.sid())) {
                throw new RefreshInvalidException();
            }
            User user = users.findById(consumed.userId()).orElseThrow(RefreshInvalidException::new);
            // Oturum kimliği rotasyonda korunur; eski biçimli (sid'siz) refresh token'a yeni sid verilir
            String sid = consumed.sid() != null ? consumed.sid() : UUID.randomUUID().toString();
            LoginResult result = tokensFor(user, sid);
            auditQuietly("TOKEN_REFRESH", user.getUsername(), "");
            return result;
        } catch (DataAccessException | TransactionException infrastructure) {
            // TransactionException: DB kapalıyken transaction hiç açılamazsa (CannotCreateTransactionException);
            // DataAccessException'ın alt sınıfı DEĞİL, ayrıca yakalanmalı
            restoreQuietly(consumed);
            throw new AuthUnavailableException(infrastructure);
        }
    }

    /**
     * Gün 15: çıkış. Gün 15 fix-2 (gece denetimi):
     * <ul>
     *   <li><b>Oturumun tamamı</b> iptal edilir ({@code sid}): aynı tarayıcının diğer sekmelerindeki access token'lar da
     *       anında geçersiz. Önceden yalnızca çıkışı yapan sekmenin {@code jti}'si iptal ediliyordu; B sekmesi 15 dk'ya
     *       kadar transfer dahil her isteği atabiliyordu.</li>
     *   <li>{@code sid} access token'dan; o yoksa/süresi dolmuşsa refresh token'dan okunur (tüketmeden).</li>
     *   <li>İptaller birbirinden bağımsız denenir; sonuç çağırana döner. Cookie'yi silip silmemek controller'ın kararı:
     *       refresh iptal EDİLEMEDİYSE cookie tarayıcıda kalmalı, yoksa "tekrar dene" hiçbir şeyi iptal etmeden 204
     *       dönerdi.</li>
     * </ul>
     *
     * @param bearerToken {@code Authorization} başlığındaki access token (yoksa/geçersizse null olabilir)
     */
    public LogoutOutcome logout(String bearerToken, String refreshToken) {
        boolean accessRevoked = true;
        try {
            Optional<JwtService.Claims> access = jwt.verify(bearerToken);
            access.ifPresent(claims -> blacklist.revoke(claims.jti(), claims.expiresAt()));
            // Gün 16: access token süresi dolmuşsa da (imzası doğruysa) sid ondan okunur; refresh tüketilmiş olabilir
            Optional<String> sid = access.map(JwtService.Claims::sid).filter(s -> s != null)
                    .or(() -> jwt.sessionIdForLogout(bearerToken))
                    .or(() -> refreshTokens.sessionOf(refreshToken));
            // Gün 15 fix-3: refresh ömrü kadar (accessTtl değil): refresh de bu iptale bakıyor
            sid.ifPresent(s -> blacklist.revokeSession(s, refreshTtl));
        } catch (RuntimeException e) {
            log.error("Çıkış: access token/oturum kara listeye yazılamadı", e);
            accessRevoked = false;
        }
        boolean refreshRevoked = true;
        try {
            refreshTokens.revoke(refreshToken);
        } catch (RuntimeException e) {
            log.error("Çıkış: refresh token silinemedi", e);
            refreshRevoked = false;
        }
        return new LogoutOutcome(accessRevoked, refreshRevoked);
    }

    /** @param refreshRevoked false ise refresh cookie'si SİLİNMEMELİ (tekrar deneme onu iptal edebilsin) */
    public record LogoutOutcome(boolean accessRevoked, boolean refreshRevoked) {
        public boolean complete() {
            return accessRevoked && refreshRevoked;
        }
    }

    private void restoreQuietly(RefreshTokenService.Consumed consumed) {
        try {
            refreshTokens.restore(consumed);
        } catch (RuntimeException e) {
            log.error("Refresh token geri konamadı (kullanıcı yeniden giriş yapmalı)", e);
        }
    }

    /**
     * Gün 14 fix: altyapı hatası dalında audit de aynı DB'ye ({@code REQUIRES_NEW}) yazıyor; DB kapalıysa o da hata
     * verir ve asıl istisnanın (503) önüne geçip 500 üretirdi. Bu dalda audit "olursa yazılsın": hata log'a düşer.
     */
    private void auditQuietly(String action, String username, String detail) {
        try {
            audit.record(action, username, detail);
        } catch (RuntimeException auditFailure) {
            log.warn("{} audit kaydı yazılamadı: {}", action, auditFailure.toString());
        }
    }

    /** Hak iadesi de Redis'e gider; Redis de kapalıysa iade yapılamaz ama yanıt yine 503 olmalı. */
    private void releaseQuietly(String username) {
        try {
            attempts.release(username);
        } catch (RuntimeException redisFailure) {
            log.warn("Deneme hakkı geri verilemedi: {}", redisFailure.toString());
        }
    }

    private LoginResult tokensFor(User user, String sid) {
        JwtService.AccessToken access = jwt.issue(user, sid);
        return new LoginResult(access.token(), accessTtl, user, refreshTokens.issue(user.getId(), sid));
    }
}
