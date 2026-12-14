package com.securebank.persistence;

import com.securebank.core.model.Account;
import com.securebank.core.model.AccountStatus;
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
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

/**
 * Gün 10: {@code accounts}. Bakiye {@link BigDecimal} + {@code NUMERIC(19,2)}.
 *
 * <p>{@code @ManyToOne(fetch = LAZY)}: JPA'da {@code @ManyToOne}'ın varsayılanı EAGER'dır; her hesap okunurken sahibi
 * de (join ya da ayrı sorguyla) yüklenir, ihtiyaç olmasa bile. LAZY'de sahibi ancak erişilince yüklenir; gerektiği
 * yerde sorguda açıkça istenir ({@code JOIN FETCH} / {@code @EntityGraph}, Gün 11).
 */
@Entity
@Table(name = "accounts")
class AccountEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 34, unique = true)
    private String iban;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private UserEntity owner;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AccountStatus status;

    /**
     * Gün 12 (Gün 10–11 denetimi): kayıt zamanını veritabanı yazar ({@code DEFAULT now()}), uygulama değil
     * ({@code insertable = false}): tek saat kaynağı, uygulama sunucularının saat farkı sıralamayı bozmaz.
     */
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    /**
     * Gün 11: optimistic locking. Her UPDATE {@code ... WHERE id = ? AND version = ?} olur ve sayacı artırır. Bu satırı
     * okuduktan sonra başka bir transaction değiştirdiyse 0 satır güncellenir → {@code OptimisticLockException} → 409.
     * Transferde zaten satır kilidi (PESSIMISTIC_WRITE) var; {@code @Version} kilitsiz yazan diğer yolları (ör. hesap
     * dondurma) "son yazan kazanır" kaybından korur.
     *
     * <p>Neden {@code long} değil {@code Long}? Kimliği uygulama atıyor (UUID). Spring Data {@code save()} entity'nin
     * yeni olup olmadığına önce sürüm alanına bakar: sarmalayıcı tipte {@code null} → yeni → {@code persist} (tek
     * INSERT). İlkel {@code long}'da (0) bu ayrım yapılamaz, kimliğe bakılır; kimlik dolu → "var olan" sanılır →
     * {@code merge} → INSERT'ten önce gereksiz bir SELECT (Gün 10 denetimi).
     */
    @Version
    private Long version; // Long (null = yeni): Spring Data save() yeni entity'de merge değil persist çağırır (aşağıda)

    protected AccountEntity() {}

    static AccountEntity create(Account account, UserEntity owner) {
        var entity = new AccountEntity();
        entity.id = account.getId();
        entity.iban = account.getIban();
        entity.owner = owner;
        entity.currency = account.getCurrency().getCurrencyCode();
        entity.copyStateFrom(account);
        return entity;
    }

    /** Değişebilen tek şeyler bakiye ve durum; IBAN, sahip ve para birimi hesap açıldıktan sonra değişmez. */
    void copyStateFrom(Account account) {
        balance = account.getBalance().amount();
        status = account.getStatus();
    }

    Account toDomain() {
        Currency c = Currency.getInstance(currency);
        return Account.restore(id, iban, owner.toDomain(), c, Money.of(balance.toPlainString(), c), status);
    }

    UUID getId() {
        return id;
    }

    String getIban() {
        return iban;
    }
}
