package com.securebank.core.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Gerçekleşmiş bir para hareketi. Değişmez (immutable): muhasebe kaydı sonradan değiştirilemez,
 * düzeltme gerekirse ters kayıt atılır.
 *
 * <p>Zaman {@link Instant} (UTC) olarak tutulur; saat dilimi sadece gösterimde uygulanır.
 */
public final class Transaction {

    private final UUID id;
    private final String fromIban;
    private final String toIban;
    private final BigDecimal amount;
    private final Instant createdAt;

    public Transaction(UUID id, String fromIban, String toIban, BigDecimal amount, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.fromIban = Objects.requireNonNull(fromIban, "fromIban");
        this.toIban = Objects.requireNonNull(toIban, "toIban");
        this.amount = Account.requireValidAmount(amount);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public static Transaction of(String fromIban, String toIban, BigDecimal amount) {
        return new Transaction(UUID.randomUUID(), fromIban, toIban, amount, Instant.now());
    }

    public UUID getId() {
        return id;
    }

    public String getFromIban() {
        return fromIban;
    }

    public String getToIban() {
        return toIban;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "Transaction{id=" + id + ", " + IbanMask.mask(fromIban) + " -> " + IbanMask.mask(toIban) + ", amount=" + amount
                + ", createdAt=" + createdAt + "}";
    }
}
