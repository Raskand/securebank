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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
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
            audit.record("LOGIN_LOCKED", normalized, "ip=" + clientIp);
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
        return tokensFor(details.user());
    }

    /**
     * Gün 15: refresh token'ı TÜKETİR (tek kullanımlık) ve yeni bir çift verir (rotasyon). Geçersiz, süresi dolmuş ya da
     * daha önce kullanılmışsa 401 {@code REFRESH_INVALID}: önyüz "oturumun sona erdi" deyip girişe yönlendirir.
     */
    public LoginResult refresh(String refreshToken) {
        User user = refreshTokens.consume(refreshToken)
                .flatMap(users::findById)
                .orElseThrow(RefreshInvalidException::new);
        audit.record("TOKEN_REFRESH", user.getUsername(), "");
        return tokensFor(user);
    }

    /**
     * Gün 15: çıkış. Erişim token'ının {@code jti}'si kalan ömrü kadar kara listeye (anında geçersiz), refresh token
     * Redis'ten silinir. İkisi de verilmeyebilir (süresi dolmuş oturumdan çıkış): eldekiler iptal edilir.
     */
    public void logout(JwtService.Claims access, String refreshToken) {
        if (access != null) {
            blacklist.revoke(access.jti(), access.expiresAt());
        }
        refreshTokens.revoke(refreshToken);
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

    private LoginResult tokensFor(User user) {
        JwtService.AccessToken access = jwt.issue(user);
        return new LoginResult(access.token(), accessTtl, user, refreshTokens.issue(user.getId()));
    }
}
