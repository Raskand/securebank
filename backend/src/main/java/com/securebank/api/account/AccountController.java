package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;
import com.securebank.app.AccountApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Gün 9: hesap uç noktaları. Controller "ince": HTTP ↔ DTO çevirisi; iş kuralı servis ve alan modelinde.
 * Hatalar burada yakalanmaz: {@code ApiExceptionHandler} tek yerde ProblemDetail'e çevirir.
 */
@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Hesaplar")
public class AccountController {

    private final AccountApplicationService accounts;

    public AccountController(AccountApplicationService accounts) {
        this.accounts = accounts;
    }

    @PostMapping
    @Operation(summary = "Hesap aç", description = "201 + Location: /api/accounts/{iban}. Bakiye 0, IBAN'ı banka üretir.")
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        var account = AccountResponse.from(accounts.open(request.currency().toCurrency()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{iban}").buildAndExpand(account.iban()).toUri();
        return ResponseEntity.created(location).body(account);
    }

    @GetMapping
    @Operation(summary = "Hesaplarım")
    public List<AccountResponse> list() {
        return accounts.myAccounts().stream().map(AccountResponse::from).toList();
    }

    @GetMapping("/summary")
    @Operation(summary = "Para birimi bazında toplam bakiye")
    public List<AccountSummaryResponse> summary() {
        return accounts.summary().entrySet().stream()
                .map(e -> new AccountSummaryResponse(e.getKey().getCurrencyCode(),
                        MoneyResponse.from(e.getValue().total()), e.getValue().accountCount()))
                .toList();
    }

    @GetMapping("/{iban}")
    @Operation(summary = "Hesap detayı", description = "Hesap yoksa ya da kullanıcının değilse 404.")
    public AccountResponse get(@PathVariable String iban) {
        return AccountResponse.from(accounts.get(iban));
    }

    @GetMapping("/{iban}/transactions")
    @Operation(summary = "Hesap hareketleri", description = "En yeniden eskiye. from/to (YYYY-MM-DD, iki uç dahil) isteğe bağlı.")
    public List<TransactionResponse> transactions(
            @PathVariable String iban,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return accounts.transactions(iban, from, to).stream().map(TransactionResponse::from).toList();
    }

    @GetMapping("/{iban}/statement")
    @Operation(summary = "Ekstre", description = "Toplamlar ve en yüksek 5 işlem sadece COMPLETED işlemlerden.")
    public StatementResponse statement(
            @PathVariable String iban,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return StatementResponse.from(accounts.statement(iban, from, to));
    }
}
