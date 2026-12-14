package com.securebank.api.error;

import com.securebank.api.common.ApiException;
import com.securebank.app.IdempotencyKeyReusedException;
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
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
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
        if (e instanceof DailyLimitExceededException limit) {
            // Gün 12: önyüz kalan limiti gösterebilsin (tutar string, Gün 9 sözleşmesi)
            problem.setProperty("dailyLimit", MoneyResponse.from(limit.limit()));
            problem.setProperty("remainingToday", MoneyResponse.from(limit.remaining()));
        }
        log.info("İş kuralı reddi: {} {}", status.value(), e.code());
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
            case IdempotencyKeyReusedException x -> HttpStatus.UNPROCESSABLE_CONTENT;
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
            case 422 -> "İşlenemeyen istek";
            case 423 -> "Hesap işleme kapalı";
            default -> "Hata";
        };
    }
}
