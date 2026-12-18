package com.securebank.api.transfer;

import com.securebank.api.common.ApiException;
import com.securebank.app.TransferApplicationService;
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
        var transfer = TransferResponse.from(transfers.transfer(idempotencyKey, request.toCommand()));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(transfer.id()).toUri();
        return ResponseEntity.created(location).body(transfer);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Transfer detayı")
    public TransferResponse get(@PathVariable UUID id) {
        return TransferResponse.from(transfers.get(id));
    }
}
