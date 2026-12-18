package com.securebank.api.error;

import com.securebank.api.common.ApiException;
import com.securebank.app.FxRateChangedException;
import com.securebank.app.FxRateUnavailableException;
import com.securebank.app.IdempotencyInProgressException;
import com.securebank.app.OtpExpiredException;
import com.securebank.app.OtpInvalidException;
import com.securebank.app.OtpResendLimitException;
import com.securebank.app.OtpUnavailableException;
import com.securebank.app.TransferCancelledException;
import com.securebank.app.TransferNotPendingException;
import com.securebank.app.IdempotencyKeyReusedException;
import com.securebank.app.TooManyTransfersException;
import com.securebank.app.InvalidDateRangeException;
import com.securebank.app.TransferNotFoundException;
import com.securebank.core.exception.AccountClosedException;
import com.securebank.core.exception.AccountFrozenException;
import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.api.common.MoneyResponse;
import com.securebank.core.exception.BankingException;
import com.securebank.core.exception.DailyLimitExceededException;
import com.securebank.core.exception.DuplicateAccountException;
import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.exception.TransferRejectedException;
import com.securebank.core.transfer.FailureReason;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.securebank.security.AuthExceptions.InvalidCredentialsException;
import com.securebank.security.AuthExceptions.AuthUnavailableException;
import com.securebank.security.AuthExceptions.LoginLockedException;
import com.securebank.security.AuthExceptions.RefreshInvalidException;
import com.securebank.security.AuthExceptions.UsernameTakenException;
import com.securebank.security.AuthExceptions.WeakPasswordException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Gün 9: tüm hatalar TEK yerde RFC 9457 ProblemDetail'e ({@code application/problem+json}) çevrilir.
 *
 * <p>Gövde: {@code type, title, status, detail, instance} + bizim alanlarımız: {@code code} (makinenin okuduğu
 * sabit; önyüzde FailureReason) ve 400 doğrulama hatalarında {@code errors} ({@code {"amount.amount": ["..."]}}).
 *
 * <p>{@link ResponseEntityExceptionHandler}'dan türüyor: Spring MVC'nin kendi hataları (405, 415, tip uyuşmazlığı,
 * okunamayan JSON...) da ProblemDetail olur; biz sadece ihtiyacımız olanları eziyoruz.
 *
 * <p>Güvenlik: 5xx'te iç mesaj (SQL, sınıf adı, stack trace) gövdeye YAZILMAZ, sadece log'a. Domain mesajlarında IBAN
 * zaten maskeli (Gün 1).
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, List<String>> errors = new TreeMap<>(); // alan adına göre sıralı: yanıt deterministik
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.computeIfAbsent(error.getField(), k -> new ArrayList<>()).add(error.getDefaultMessage());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "İstekte geçersiz alanlar var.");
        problem.setTitle("Doğrulama hatası");
        problem.setProperty("code", "VALIDATION_FAILED");
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().headers(headers).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // Jackson'ın mesajı sınıf ve paket adları içerir: dışarıya genel mesaj
        log.debug("Okunamayan istek gövdesi", ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "İstek gövdesi okunamadı: JSON biçimini ve alan değerlerini kontrol et.");
        problem.setTitle("Geçersiz istek");
        problem.setProperty("code", "MALFORMED_REQUEST");
        return ResponseEntity.badRequest().headers(headers).body(problem);
    }

    /**
     * Spring MVC'nin kendi ürettiği ProblemDetail'lerde (405, 415, 406, tip uyuşmazlığı...) {@code code} yok. Önyüz
     * {@code code}'a göre dallandığı için sözleşme tutarlı olsun: {@code HTTP_<durum>} (Gün 9 denetimi önerisi).
     */
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode statusCode,
            WebRequest request) {
        if (body instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
            problem.setProperty("code", "HTTP_" + statusCode.value());
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    @ExceptionHandler(BankingException.class)
    ResponseEntity<ProblemDetail> banking(BankingException e) {
        HttpStatus status = statusOf(e);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setTitle(titleOf(status));
        problem.setProperty("code", codeOf(e));
        if (!codeOf(e).equals(e.code())) {
            problem.setProperty("reason", e.code()); // ör. ACCOUNT_NOT_ACTIVE'in alt nedeni: ACCOUNT_FROZEN
        }
        if (e instanceof WeakPasswordException weak) {
            // Gün 13: politika ihlalleri form alanının altında (önyüz applyFieldErrors)
            problem.setProperty("errors", Map.of("password", weak.violations()));
        }
        if (e instanceof LoginLockedException locked) {
            long seconds = Math.max(1, locked.retryAfter().toSeconds());
            problem.setProperty("retryAfterSeconds", seconds);
            return ResponseEntity.status(status).header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds)).body(problem);
        }
        if (e instanceof TooManyTransfersException tooMany) {
            // Gün 17: istemci ne kadar beklemesi gerektiğini bilsin (başlık + gövde)
            long seconds = Math.max(1, tooMany.retryAfter().toSeconds());
            problem.setProperty("retryAfterSeconds", seconds);
            return ResponseEntity.status(status).header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds)).body(problem);
        }
        if (e instanceof TransferCancelledException cancelled) {
            problem.setProperty("cancelReason", cancelled.reason().name()); // Gün 17 fix: önyüz doğru metni seçsin
        }
        if (e instanceof FxRateChangedException changed) {
            problem.setProperty("currentRate", changed.currentRate().toPlainString());
        }
        if (e instanceof OtpInvalidException invalid) {
            problem.setProperty("remainingAttempts", invalid.remainingAttempts()); // Gün 17: önyüz "2 hakkın kaldı"
        }
        if (e instanceof DailyLimitExceededException limit) {
            // Gün 12: önyüz kalan limiti gösterebilsin (tutar string, Gün 9 sözleşmesi)
            problem.setProperty("dailyLimit", MoneyResponse.from(limit.limit()));
            problem.setProperty("remainingToday", MoneyResponse.from(limit.remaining()));
        }
        if (status.is5xxServerError()) {
            // Gün 15 fix (Gün 14 denetimi): altyapı hatası iş kuralı reddi değil; asıl neden (cause) log'da, alarm ERROR'a
            log.error("Altyapı hatası: {} {}", status.value(), e.code(), e);
        } else {
            log.info("İş kuralı reddi: {} {}", status.value(), e.code());
        }
        return ResponseEntity.status(status).body(problem);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> api(ApiException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
        problem.setTitle(titleOf(e.status()));
        problem.setProperty("code", e.code());
        return ResponseEntity.status(e.status()).body(problem);
    }

    /**
     * Gün 11: eşzamanlılık çatışması. {@code OptimisticLockingFailureException} (@Version: satır okunduktan sonra başkası
     * değiştirdi) ve {@code PessimisticLockingFailureException} (kilit alınamadı / DB deadlock'u kırdı) burada. Hiçbir şey
     * yazılmadı (rollback); istemci güncel veriyle tekrar deneyebilir. İş hatası olmadığı için idempotency deposunda
     * saklanmaz: aynı anahtarla tekrar deneme de işler.
     */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<ProblemDetail> concurrency(ConcurrencyFailureException e) {
        log.warn("Eşzamanlılık çatışması: {}", e.getClass().getSimpleName());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Hesap aynı anda başka bir işlemle güncellendi. Güncel bilgilerle tekrar dene.");
        problem.setTitle(titleOf(HttpStatus.CONFLICT));
        problem.setProperty("code", "CONCURRENT_MODIFICATION");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    /**
     * Gün 11 (Gün 10 denetimi): DB kısıtı ihlali. Uygulama kontrollerini atlatan bir yarışta "son savunma" kısıtları
     * (UNIQUE iban, UNIQUE idempotency_key) tetiklenirse 500 değil 409. Kısıt adı ve SQL gövdeye yazılmaz.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> dataIntegrity(DataIntegrityViolationException e) {
        log.warn("DB kısıt ihlali", e);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "İstek mevcut bir kayıtla çakıştı. Güncel bilgilerle tekrar dene.");
        problem.setTitle(titleOf(HttpStatus.CONFLICT));
        problem.setProperty("code", "DATA_CONFLICT");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    /**
     * Gün 13: controller/servis içinden gelen güvenlik istisnaları (ör. kimliksiz {@code currentUser()}, ileride
     * {@code @PreAuthorize}). Bu handler olmasa aşağıdaki genel {@code Exception} handler'ı onları 500 yapardı. Filtre
     * seviyesindekiler (token yok) {@code SecurityConfig}'teki entry point'te.
     */
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> unauthenticated(AuthenticationException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Bu işlem için giriş yapmalısın.");
        problem.setTitle("Kimlik doğrulama gerekli");
        problem.setProperty("code", "UNAUTHORIZED");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header("WWW-Authenticate", "Bearer").body(problem);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> forbidden(AccessDeniedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Bu işlem için yetkin yok.");
        problem.setTitle("Yetki yok");
        problem.setProperty("code", "FORBIDDEN");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    /** Son savunma hattı: beklenmeyen hata. İç ayrıntı sadece log'da. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        log.error("Beklenmeyen hata", e);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Beklenmeyen bir hata oluştu. Lütfen tekrar dene.");
        problem.setTitle("Sunucu hatası");
        problem.setProperty("code", "INTERNAL_ERROR");
        return ResponseEntity.internalServerError().body(problem);
    }

    static HttpStatus statusOf(BankingException e) {
        return switch (e) {
            case AccountNotFoundException x -> HttpStatus.NOT_FOUND;
            case TransferNotFoundException x -> HttpStatus.NOT_FOUND;
            case InvalidDateRangeException x -> HttpStatus.BAD_REQUEST;
            // Gün 13
            case WeakPasswordException x -> HttpStatus.BAD_REQUEST;
            case UsernameTakenException x -> HttpStatus.CONFLICT;
            case InvalidCredentialsException x -> HttpStatus.UNAUTHORIZED;
            case RefreshInvalidException x -> HttpStatus.UNAUTHORIZED; // Gün 15
            case LoginLockedException x -> HttpStatus.LOCKED;
            case AuthUnavailableException x -> HttpStatus.SERVICE_UNAVAILABLE; // Gün 14
            case IdempotencyKeyReusedException x -> HttpStatus.UNPROCESSABLE_CONTENT;
            case IdempotencyInProgressException x -> HttpStatus.CONFLICT; // Gün 17
            case TooManyTransfersException x -> HttpStatus.TOO_MANY_REQUESTS; // Gün 17
            case FxRateUnavailableException x -> HttpStatus.SERVICE_UNAVAILABLE; // Gün 17
            case OtpInvalidException x -> HttpStatus.UNPROCESSABLE_CONTENT; // Gün 17: OTP
            case OtpExpiredException x -> HttpStatus.GONE;
            case OtpResendLimitException x -> HttpStatus.TOO_MANY_REQUESTS;
            case OtpUnavailableException x -> HttpStatus.SERVICE_UNAVAILABLE;
            case TransferCancelledException x -> HttpStatus.CONFLICT;
            case FxRateChangedException x -> HttpStatus.CONFLICT; // Gün 17 fix
            case TransferNotPendingException x -> HttpStatus.CONFLICT;
            case InsufficientBalanceException x -> HttpStatus.CONFLICT;
            case DuplicateAccountException x -> HttpStatus.CONFLICT;
            case AccountFrozenException x -> HttpStatus.LOCKED;
            case AccountClosedException x -> HttpStatus.LOCKED;
            case TransferRejectedException x when x.reason() == FailureReason.INVALID_AMOUNT -> HttpStatus.BAD_REQUEST;
            case TransferRejectedException x -> HttpStatus.UNPROCESSABLE_CONTENT;
            default -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
    }

    /** Bloke ve kapalı hesap önyüz için aynı neden: ACCOUNT_NOT_ACTIVE (FailureReason). Alt neden {@code reason}'da. */
    static String codeOf(BankingException e) {
        return switch (e) {
            case AccountFrozenException x -> FailureReason.ACCOUNT_NOT_ACTIVE.name();
            case AccountClosedException x -> FailureReason.ACCOUNT_NOT_ACTIVE.name();
            default -> e.code();
        };
    }

    private static String titleOf(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Geçersiz istek";
            case 404 -> "Bulunamadı";
            case 409 -> "Çakışma";
            case 410 -> "Süresi doldu"; // Gün 17
            case 422 -> "İşlenemeyen istek";
            case 401 -> "Kimlik doğrulama gerekli";
            case 423 -> "Kilitli";
            case 429 -> "Çok fazla istek"; // Gün 17
            case 503 -> "Hizmet kullanılamıyor";
            default -> "Hata";
        };
    }
}
