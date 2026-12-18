package com.securebank.api.transfer;

import com.securebank.api.common.MoneyRequest;
import com.securebank.app.TransferCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Transfer isteği (önyüz: {@code CreateTransferRequestSchema}). {@code @Valid} iç içe {@link MoneyRequest}'i de
 * doğrular; alan hatası yolu {@code amount.amount} olur.
 */
public record TransferRequest(
        @NotBlank @Pattern(regexp = IBAN, message = "Geçersiz IBAN") String fromIban,
        @NotBlank @Pattern(regexp = IBAN, message = "Geçersiz IBAN") String toIban,
        @Valid @NotNull MoneyRequest amount,
        @Size(max = 140) String description,
        @Pattern(regexp = "^\\d{1,12}(\\.\\d{1,8})?$", message = "Geçersiz kur") String expectedFxRate) {

    /** Gün 17 fix: eski istemciler (kur alanı olmadan) için */
    public TransferRequest(String fromIban, String toIban, MoneyRequest amount, String description) {
        this(fromIban, toIban, amount, description, null);
    }

    /** Boşluklu yazım da kabul ("TR33 0006 …"); kanonik biçime servis çevirir. */
    static final String IBAN = "^\\s*[A-Za-z]{2}\\d{2}(\\s*[A-Za-z0-9]){11,30}\\s*$";

    TransferCommand toCommand() {
        return new TransferCommand(fromIban, toIban, amount.toMoney(), description);
    }

    java.math.BigDecimal expectedRate() {
        return expectedFxRate == null || expectedFxRate.isBlank() ? null : new java.math.BigDecimal(expectedFxRate);
    }
}
