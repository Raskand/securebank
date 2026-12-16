package com.securebank.security;

import com.securebank.core.exception.BankingException;
import java.time.Duration;
import java.util.List;

/** Gün 13: kimlik doğrulama hataları. HTTP durum kodları {@code ApiExceptionHandler}'da. */
public final class AuthExceptions {

    private AuthExceptions() {}

    /** 400: şifre politikaya uymuyor; {@code violations} → ProblemDetail {@code errors.password}. */
    public static final class WeakPasswordException extends BankingException {
        private static final long serialVersionUID = 1L;
        private final transient List<String> violations;

        public WeakPasswordException(List<String> violations) {
            super("WEAK_PASSWORD", "Şifre politikaya uymuyor.");
            this.violations = List.copyOf(violations);
        }

        public List<String> violations() {
            return violations;
        }
    }

    /** 409. Kayıtta kullanıcı adının alınmış olduğunu söylemek kaçınılmaz (e-postalı akışta doğrulama e-postası ile). */
    public static final class UsernameTakenException extends BankingException {
        private static final long serialVersionUID = 1L;

        public UsernameTakenException() {
            super("USERNAME_TAKEN", "Bu kullanıcı adı kullanılamıyor.");
        }
    }

    /** 401: kullanıcı yok ya da şifre yanlış. AYNI mesaj: hangisi olduğu sızmaz. */
    public static final class InvalidCredentialsException extends BankingException {
        private static final long serialVersionUID = 1L;

        public InvalidCredentialsException() {
            super("INVALID_CREDENTIALS", "Kullanıcı adı veya şifre hatalı.");
        }
    }

    /** 423: çok fazla hatalı deneme; {@code Retry-After} kadar beklenmeli. */
    public static final class LoginLockedException extends BankingException {
        private static final long serialVersionUID = 1L;
        private final transient Duration retryAfter;

        public LoginLockedException(Duration retryAfter) {
            super("LOGIN_LOCKED", "Çok fazla hatalı deneme. Bir süre sonra tekrar dene.");
            this.retryAfter = retryAfter;
        }

        public Duration retryAfter() {
            return retryAfter;
        }
    }

    /**
     * 503: giriş altyapısı (DB, Redis) şu an çalışmıyor. Gün 14 (Gün 13 denetimi): Spring, {@code UserDetailsService}
     * içindeki bir DB hatasını {@code InternalAuthenticationServiceException} olarak sarar; o da bir
     * {@code AuthenticationException} olduğu için önce "şifre hatalı" sayılıyor, kullanıcı hak kaybediyordu. Redis
     * (deneme sayacı) kapalıyken de 503: brute-force koruması olmadan giriş açık bırakılmaz (fail-closed).
     */
    public static final class AuthUnavailableException extends BankingException {
        private static final long serialVersionUID = 1L;

        public AuthUnavailableException(Throwable cause) {
            super("AUTH_UNAVAILABLE", "Giriş şu an yapılamıyor. Lütfen biraz sonra tekrar dene.");
            if (cause != null) {
                initCause(cause);
            }
        }
    }

    /** 401: refresh token geçersiz, süresi dolmuş ya da zaten kullanılmış (Gün 15). */
    public static final class RefreshInvalidException extends BankingException {
        private static final long serialVersionUID = 1L;

        public RefreshInvalidException() {
            super("REFRESH_INVALID", "Oturumun sona erdi. Lütfen tekrar giriş yap.");
        }
    }
}
