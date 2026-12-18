package com.securebank.api.transfer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Gün 17: SMS kodu, tam 6 rakam. Biçim hatası 400 (deneme hakkından düşmez); yanlış kod 422. */
public record ConfirmTransferRequest(
        @NotBlank @Pattern(regexp = "\\d{6}", message = "Kod 6 haneli olmalı") String code) {
}
