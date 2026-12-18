package com.securebank.core.model;

import com.securebank.core.money.Money;
import java.math.BigDecimal;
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
        String description, Money credited, BigDecimal fxRate) {

    /** Açıklamanın en fazla uzunluğu (DB: {@code VARCHAR(140)}, API: {@code @Size(max = 140)}). */
    public static final int MAX_DESCRIPTION = 140;

    /** Aynı para birimi: alıcıya geçen tutar gönderilenle aynı (Gün 1–16 çağrıları). */
    public Transaction(UUID id, String fromIban, String toIban, Money amount, TransactionStatus status,
                       Instant createdAt, String description) {
        this(id, fromIban, toIban, amount, status, createdAt, description, null, null);
    }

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
        // Gün 17: dövizli transfer. credited = alıcı hesaba geçen tutar (alıcının para biriminde), fxRate = 1 birim
        // gönderilen para = fxRate birim alınan. İkisi birlikte var ya da ikisi birlikte yok.
        if ((credited == null) != (fxRate == null)) {
            throw new IllegalArgumentException("Dövizli işlemde karşı tutar ve kur birlikte olmalı");
        }
        if (credited != null && (!credited.isPositive() || fxRate.signum() <= 0
                || credited.currency().equals(amount.currency()))) {
            throw new IllegalArgumentException("Geçersiz döviz bilgisi: " + credited + " @ " + fxRate);
        }
        description = description == null || description.isBlank() ? null : description.strip();
        if (description != null && description.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("Açıklama en fazla " + MAX_DESCRIPTION + " karakter");
        }
    }

    /** Gün 17: hesabın gördüğü tutar. Alıcı için dövizli işlemde karşı tutar, gönderen için gönderilen tutar. */
    public Money amountFor(String iban) {
        return credited != null && Account.canonicalIban(iban).equals(Account.canonicalIban(toIban)) ? credited : amount;
    }

    /** Gün 17: aynı işlemin yeni durumu (ör. OTP onayı sonrası COMPLETED); diğer alanlar aynı. */
    public Transaction withStatus(TransactionStatus newStatus) {
        return new Transaction(id, fromIban, toIban, amount, newStatus, createdAt, description, credited, fxRate);
    }

    /** Record'un otomatik toString'i tam IBAN yazardı; log'lara maskeli hâli gitsin. */
    @Override
    public String toString() {
        return "Transaction{id=" + id + ", " + IbanMask.mask(fromIban) + " -> " + IbanMask.mask(toIban)
                + ", amount=" + amount + (credited != null ? " → " + credited + " @" + fxRate : "")
                + ", status=" + status + ", createdAt=" + createdAt + "}";
    }

    public static Transaction completed(String fromIban, String toIban, Money amount) {
        return completed(fromIban, toIban, amount, null);
    }

    public static Transaction completed(String fromIban, String toIban, Money amount, String description) {
        return completed(fromIban, toIban, amount, description, Instant.now());
    }

    /** Gün 17: dövizli, tamamlanmış işlem. */
    public static Transaction completedConverted(String fromIban, String toIban, Money debited, Money credited,
                                                 BigDecimal fxRate, String description, Instant at) {
        return new Transaction(UUID.randomUUID(), fromIban, toIban, debited, TransactionStatus.COMPLETED, at,
                description, credited, fxRate);
    }

    /** Gün 12: zaman dışarıdan (Clock). */
    public static Transaction completed(String fromIban, String toIban, Money amount, String description,
                                        Instant at) {
        return new Transaction(UUID.randomUUID(), fromIban, toIban, amount, TransactionStatus.COMPLETED, at,
                description);
    }
}
