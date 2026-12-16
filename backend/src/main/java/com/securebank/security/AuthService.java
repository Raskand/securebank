package com.securebank.security;

import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.repository.UserRepository;
import com.securebank.persistence.AuthAuditLog;
import com.securebank.security.AuthExceptions.AuthUnavailableException;
import com.securebank.security.AuthExceptions.InvalidCredentialsException;
import com.securebank.security.AuthExceptions.LoginLockedException;
import com.securebank.security.AuthExceptions.UsernameTakenException;
import com.securebank.security.AuthExceptions.WeakPasswordException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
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

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final PasswordPolicy policy;
    private final AuthenticationManager authenticationManager;
    private final LoginAttemptService attempts;
    private final AccessTokenService tokens;
    private final AuthAuditLog audit;

    public AuthService(UserRepository users, PasswordEncoder encoder, PasswordPolicy policy,
            AuthenticationManager authenticationManager, LoginAttemptService attempts, AccessTokenService tokens,
            AuthAuditLog audit) {
        this.users = users;
        this.encoder = encoder;
        this.policy = policy;
        this.authenticationManager = authenticationManager;
        this.attempts = attempts;
        this.tokens = tokens;
        this.audit = audit;
    }

    public record LoginResult(String accessToken, Duration expiresIn, User user) {
        /** Token log'a düşmesin (record'un otomatik toString'i alanların hepsini yazar). */
        @Override
        public String toString() {
            return "LoginResult[user=" + user.getUsername() + ", accessToken=***]";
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
        long attempt = attempts.reserve(normalized);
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
            attempts.release(normalized);
            audit.record("LOGIN_ERROR", normalized, "ip=" + clientIp + ", " + infrastructure.getClass().getSimpleName());
            throw new AuthUnavailableException(infrastructure);
        } catch (AuthenticationException e) {
            attempts.failed(normalized, attempt);
            audit.record("LOGIN_FAILURE", normalized, "ip=" + clientIp + ", deneme=" + attempt);
            throw new InvalidCredentialsException();
        }
        attempts.reset(normalized);
        audit.record("LOGIN_SUCCESS", normalized, "ip=" + clientIp);
        return new LoginResult(tokens.issue(details.user().getId()), AccessTokenService.TTL, details.user());
    }

    public void logout(String token) {
        tokens.revoke(token);
    }
}
