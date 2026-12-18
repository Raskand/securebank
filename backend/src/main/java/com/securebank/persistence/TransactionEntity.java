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
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Gün 10: {@code transactions}. İki hesaba LAZY {@code @ManyToOne}. Alan nesnesi IBAN taşıyor, tablo hesap id'si
 * (FK): IBAN değişmese de FK'nin hedefi birincil anahtar olmalı (dar, sabit, index'li).
 */
@Entity
@Table(name = "transactions")
class TransactionEntity implements Persistable<UUID> {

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
    @Column(nullable = false, length = 12) // Gün 17: PENDING_OTP
    private TransactionStatus status;

    @Column(length = 140)
    private String description;

    /** Gün 17: dövizli işlemde alıcıya geçen tutar ve kur; aynı para biriminde NULL. */
    @Column(name = "credited_amount", precision = 19, scale = 2)
    private BigDecimal creditedAmount;

    @Column(name = "credited_currency", length = 3)
    private String creditedCurrency;

    @Column(name = "fx_rate", precision = 20, scale = 8)
    private BigDecimal fxRate;

    /** Gün 17 fix (V7): tamamlanma anı. Doğrudan tamamlanan işlemde created_at ile aynı; OTP'lide onay anı. */
    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "idempotency_key", length = 100, unique = true)
    private String idempotencyKey;

    @Column(name = "request_hash", length = 64)
    private String requestHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Gün 11 (Gün 10 denetimi): kimliği uygulama atıyor; {@link Persistable#isNew()} olmadan Spring Data
     * {@code save()} kayıt var sanıp {@code merge} çağırır (INSERT'ten önce SELECT). Yeni oluşturulan nesne
     * {@code true}, DB'den yüklenen ya da kaydedilen {@code false}.
     */
    @Transient
    private boolean isNew = false;

    protected TransactionEntity() {}

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        isNew = false;
    }

    static TransactionEntity create(Transaction tx, AccountEntity from, AccountEntity to) {
        var entity = new TransactionEntity();
        entity.isNew = true;
        entity.id = tx.id();
        entity.fromAccount = from;
        entity.toAccount = to;
        entity.amount = tx.amount().amount();
        entity.currency = tx.amount().currency().getCurrencyCode();
        entity.status = tx.status();
        entity.description = tx.description();
        if (tx.credited() != null) {
            entity.creditedAmount = tx.credited().amount();
            entity.creditedCurrency = tx.credited().currency().getCurrencyCode();
            entity.fxRate = tx.fxRate();
        }
        entity.createdAt = tx.createdAt();
        entity.completedAt = tx.status() == TransactionStatus.COMPLETED ? tx.createdAt() : null;
        return entity;
    }

    /** Lazy hesaplara erişir: transaction (persistence context) içinde çağrılmalı. */
    Transaction toDomain() {
        Money credited = creditedAmount == null ? null : Money.of(creditedAmount.toPlainString(), creditedCurrency);
        return new Transaction(id, fromAccount.getIban(), toAccount.getIban(), Money.of(amount.toPlainString(), currency),
                status, createdAt, description, credited, fxRate);
    }

    void markIdempotent(String key, String hash) {
        this.idempotencyKey = key;
        this.requestHash = hash;
    }

    String getRequestHash() {
        return requestHash;
    }
}
