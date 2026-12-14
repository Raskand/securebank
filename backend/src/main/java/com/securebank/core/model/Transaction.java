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
        UUID id, String fromIban, String toIban, Money amount, TransactionStatus status, Instant createdAt,
        String description) {

    /** Açıklamanın en fazla uzunluğu (DB: {@code VARCHAR(140)}, API: {@code @Size(max = 140)}). */
    public static final int MAX_DESCRIPTION = 140;

    /** Açıklamasız işlem (Gün 1–9 çağrıları). */
    public Transaction(UUID id, String fromIban, String toIban, Money amount, TransactionStatus status,
                       Instant createdAt) {
        this(id, fromIban, toIban, amount, status, createdAt, null);
    }

    /**
     * Gün 10 (Gün 9 denetimi): {@code description} artık işlemin parçası. Önceden API'de kabul ediliyor ama hiçbir yerde
     * saklanmıyordu; kullanıcının yazdığı açıklama sessizce kayboluyordu. Boş açıklama {@code null}'a indirgenir.
     */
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
        description = description == null || description.isBlank() ? null : description.strip();
        if (description != null && description.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("Açıklama en fazla " + MAX_DESCRIPTION + " karakter");
        }
    }

    /** Record'un otomatik toString'i tam IBAN yazardı; log'lara maskeli hâli gitsin. */
    @Override
    public String toString() {
        return "Transaction{id=" + id + ", " + IbanMask.mask(fromIban) + " -> " + IbanMask.mask(toIban)
                + ", amount=" + amount + ", status=" + status + ", createdAt=" + createdAt + "}";
    }

    public static Transaction completed(String fromIban, String toIban, Money amount) {
        return completed(fromIban, toIban, amount, null);
    }

    public static Transaction completed(String fromIban, String toIban, Money amount, String description) {
        return completed(fromIban, toIban, amount, description, Instant.now());
    }

    /** Gün 12: zaman dışarıdan (Clock). */
    public static Transaction completed(String fromIban, String toIban, Money amount, String description,
                                        Instant at) {
        return new Transaction(UUID.randomUUID(), fromIban, toIban, amount, TransactionStatus.COMPLETED, at,
                description);
    }
}
