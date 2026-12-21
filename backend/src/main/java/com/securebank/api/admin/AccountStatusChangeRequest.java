package com.securebank.api.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Gün 18: dondurma / dondurmayı kaldırma gerekçesi. Yönetici işlemi geri izlenebilir olmalı: "kim, hangi hesap" Gün
 * 15'ten beri denetimde, artık "neden" de. Önyüz karşılığı: {@code AccountStatusChangeSchema}.
 */
public record AccountStatusChangeRequest(
        @NotBlank(message = "Gerekçe zorunlu")
        @Size(min = 5, max = 200, message = "Gerekçe 5–200 karakter olmalı") String reason) {
}
