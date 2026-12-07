package com.securebank.core.model;

import com.securebank.core.money.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Para hareketi. Gün 2: değişmez veri taşıyıcısı olduğu için {@code record}'a dönüştü
 * (Gün 1'deki final class + getter'ların yaptığı işin kısa ve hatasız hâli).
 * Accessor'lar {@code getAmount()} değil {@code amount()}.
 */
public record Transaction(
        UUID id, String fromIban, String toIban, Money amount, TransactionStatus status, Instant createdAt) {

    public Transaction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(fromIban, "fromIban");
        Objects.requireNonNull(toIban, "toIban");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("İşlem tutarı pozitif olmalı: " + amount);
        }
    }

    /** Record'un otomatik toString'i tam IBAN yazardı; log'lara maskeli hâli gitsin. */
    @Override
    public String toString() {
        return "Transaction{id=" + id + ", " + IbanMask.mask(fromIban) + " -> " + IbanMask.mask(toIban)
                + ", amount=" + amount + ", status=" + status + ", createdAt=" + createdAt + "}";
    }

    public static Transaction completed(String fromIban, String toIban, Money amount) {
        return new Transaction(UUID.randomUUID(), fromIban, toIban, amount, TransactionStatus.COMPLETED, Instant.now());
    }
}
