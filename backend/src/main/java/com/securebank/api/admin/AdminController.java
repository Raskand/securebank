package com.securebank.api.admin;

import com.securebank.api.account.AccountResponse;
import com.securebank.app.AdminAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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

    @PostMapping("/accounts/{iban}/freeze")
    @Operation(summary = "Hesabı dondur (ADMIN)", description = "Dondurulan hesaptan ve hesaba transfer yapılamaz (423).")
    public AccountResponse freeze(@PathVariable String iban) {
        return AccountResponse.from(accounts.freeze(iban));
    }

    @PostMapping("/accounts/{iban}/unfreeze")
    @Operation(summary = "Hesabın dondurmasını kaldır (ADMIN)")
    public AccountResponse unfreeze(@PathVariable String iban) {
        return AccountResponse.from(accounts.unfreeze(iban));
    }
}
