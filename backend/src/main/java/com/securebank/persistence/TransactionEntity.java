package com.securebank.persistence;

import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Gün 10: {@code transactions}. İki hesaba LAZY {@code @ManyToOne}. Alan nesnesi IBAN taşıyor, tablo hesap id'si
 * (FK): IBAN değişmese de FK'nin hedefi birincil anahtar olmalı (dar, sabit, index'li).
 */
@Entity
@Table(name = "transactions")
class TransactionEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_account_id", nullable = false)
    private AccountEntity fromAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_account_id", nullable = false)
    private AccountEntity toAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionStatus status;

    @Column(length = 140)
    private String description;

    @Column(name = "idempotency_key", length = 100, unique = true)
    private String idempotencyKey;

    @Column(name = "request_hash", length = 64)
    private String requestHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TransactionEntity() {}

    static TransactionEntity create(Transaction tx, AccountEntity from, AccountEntity to) {
        var entity = new TransactionEntity();
        entity.id = tx.id();
        entity.fromAccount = from;
        entity.toAccount = to;
        entity.amount = tx.amount().amount();
        entity.currency = tx.amount().currency().getCurrencyCode();
        entity.status = tx.status();
        entity.createdAt = tx.createdAt();
        return entity;
    }

    /** Lazy hesaplara erişir: transaction (persistence context) içinde çağrılmalı. */
    Transaction toDomain() {
        return new Transaction(id, fromAccount.getIban(), toAccount.getIban(), Money.of(amount.toPlainString(), currency),
                status, createdAt);
    }

    void markIdempotent(String key, String hash, String description) {
        this.idempotencyKey = key;
        this.requestHash = hash;
        this.description = description;
    }

    String getRequestHash() {
        return requestHash;
    }
}
