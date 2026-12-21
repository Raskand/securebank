package com.securebank.api.admin;

import com.securebank.api.account.AccountResponse;
import com.securebank.app.AdminAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gün 15: yönetici uçları. {@code @PreAuthorize("hasRole('ADMIN')")} sınıf seviyesinde: Spring bu bean'in etrafına bir
 * proxy koyar, metot çağrılmadan ÖNCE yetki kontrol edilir; CUSTOMER → {@code AccessDeniedException} → 403.
 * {@code hasRole('ADMIN')}, {@code ROLE_ADMIN} yetkisini arar ({@code SecureBankUserDetails} "ROLE_" önekiyle verir).
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Yönetici")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminAccountService accounts;

    public AdminController(AdminAccountService accounts) {
        this.accounts = accounts;
    }

    /** Gün 18: yönetici ekranındaki arama. Terim 3 karakterden kısaysa boş liste; en fazla 20 sonuç. */
    @GetMapping("/accounts")
    @Operation(summary = "Hesap ara (ADMIN)", description = "IBAN ya da kullanıcı adı parçası (en az 3 karakter).")
    public List<AdminAccountResponse> search(@RequestParam(defaultValue = "") String query) {
        return accounts.search(query).stream().map(AdminAccountResponse::from).toList();
    }

    @PostMapping("/accounts/{iban}/freeze")
    @Operation(summary = "Hesabı dondur (ADMIN)",
            description = "Dondurulan hesaptan ve hesaba transfer yapılamaz (423). Gerekçe zorunlu, denetim kaydına yazılır.")
    public AccountResponse freeze(@PathVariable String iban, @Valid @RequestBody AccountStatusChangeRequest request) {
        return AccountResponse.from(accounts.freeze(iban, request.reason()));
    }

    @PostMapping("/accounts/{iban}/unfreeze")
    @Operation(summary = "Hesabın dondurmasını kaldır (ADMIN)", description = "Gerekçe zorunlu, denetim kaydına yazılır.")
    public AccountResponse unfreeze(@PathVariable String iban, @Valid @RequestBody AccountStatusChangeRequest request) {
        return AccountResponse.from(accounts.unfreeze(iban, request.reason()));
    }
}
