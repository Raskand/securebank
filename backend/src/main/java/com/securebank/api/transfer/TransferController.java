package com.securebank.api.transfer;

import com.securebank.api.common.ApiException;
import com.securebank.app.OtpService;
import com.securebank.app.TransferApplicationService;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Gün 9: para transferi. Başarı 201 + Transfer; iş hatası 4xx + ProblemDetail ({@code code} = FailureReason):
 * 400 INVALID_AMOUNT, 404 ACCOUNT_NOT_FOUND, 409 INSUFFICIENT_BALANCE, 422 SAME_ACCOUNT / CURRENCY_MISMATCH,
 * 423 ACCOUNT_NOT_ACTIVE, 429 TOO_MANY_REQUESTS (Gün 17). Önyüzdeki MSW sahte backend'i ile aynı sözleşme.
 */
@RestController
@RequestMapping("/api/transfers")
@Tag(name = "Transferler")
public class TransferController {

    /** Gün 13: kullanıcı kimliğiyle (36 + 1) birlikte DB sütununa (100) sığsın. UUID 36 karakter. */
    private static final int MAX_KEY_LENGTH = 60;

    private final TransferApplicationService transfers;

    public TransferController(TransferApplicationService transfers) {
        this.transfers = transfers;
    }

    @PostMapping
    @Operation(summary = "Para gönder",
            description = "Idempotency-Key zorunlu: aynı anahtarla tekrar gelen istek işlemi tekrarlamaz, ilk yanıtı döner. "
                    + "Aynı anahtar farklı gövdeyle → 422 IDEMPOTENCY_KEY_REUSED. Anahtar Redis'te 24 saat (SET NX EX); "
                    + "ilk istek sürerken gelen tekrar beklenir, uzarsa 409 IDEMPOTENCY_IN_PROGRESS. "
                    + "Kullanıcı başına dakikada en fazla 10 deneme, aşılırsa 429 + Retry-After.")
    public ResponseEntity<TransferResponse> create(
            @Parameter(description = "İstemcinin form açılışında ürettiği UUID")
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        // Header'ı Spring'in "required" kontrolüne bırakmak yerine burada: hata gövdesinde iş kodu olsun
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > MAX_KEY_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REQUIRED",
                    "Idempotency-Key header zorunlu (en fazla " + MAX_KEY_LENGTH + " karakter).");
        }
        Transaction tx = transfers.transfer(idempotencyKey, request.toCommand(), request.expectedRate());
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(tx.id()).toUri();
        // Gün 17: OTP bekleyen işlem henüz gerçekleşmedi: 202 Accepted (kabul edildi, sonuç onaya bağlı)
        if (tx.status() == TransactionStatus.PENDING_OTP) {
            var body = TransferResponse.from(tx, transfers.otpStatus(tx).orElse(null));
            return ResponseEntity.accepted().location(location).body(body);
        }
        return ResponseEntity.created(location).body(TransferResponse.from(tx));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Transfer detayı", description = "Onay bekleyen işlemde kodun kalan süresi ve deneme hakkı.")
    public TransferResponse get(@PathVariable UUID id) {
        Transaction tx = transfers.get(id);
        return TransferResponse.from(tx, transfers.otpStatus(tx).orElse(null));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Transferi SMS koduyla onayla (Gün 17)",
            description = "Doğru kod → 200 COMPLETED. Hatalı → 422 OTP_INVALID (remainingAttempts). Süre doldu → 410 "
                    + "OTP_EXPIRED. 3. hatalı deneme → 409 TRANSFER_CANCELLED (para hareket etmez).")
    public TransferResponse confirm(@PathVariable UUID id, @Valid @RequestBody ConfirmTransferRequest request) {
        return TransferResponse.from(transfers.confirm(id, request.code()));
    }

    @PostMapping("/{id}/otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Yeni onay kodu gönder (Gün 17)", description = "En çok 3 gönderim (429 OTP_RESEND_LIMIT); "
            + "hatalı deneme hakkı yeniden gönderimde sıfırlanmaz.")
    public TransferResponse resendOtp(@PathVariable UUID id) {
        OtpService.OtpStatus status = transfers.resendOtp(id);
        return TransferResponse.from(transfers.get(id), status);
    }
}
