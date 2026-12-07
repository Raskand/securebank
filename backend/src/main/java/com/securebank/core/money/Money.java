package com.securebank.core.money;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

/**
 * Para: tutar + para birimi. {@code record}: alanlar {@code private final}, constructor, accessor'lar
 * ({@code amount()}, {@code currency()}), {@code equals}/{@code hashCode}/{@code toString} derleyici tarafından üretilir.
 *
 * <p>Neden ayrı bir tip? {@code BigDecimal} tek başına "100" der ama "100 ne?" demez. TRY ile USD'yi yanlışlıkla
 * toplamak bir tip hatası olmalı, çalışma zamanı sürprizi değil.
 *
 * <p>Değişmez (immutable): {@link #add} ve {@link #subtract} yeni nesne döndürür.
 */
public record Money(BigDecimal amount, Currency currency) {

    /**
     * Compact constructor: parametre listesi yok, alan ataması derleyici tarafından en sonda yapılır.
     * Burada doğrular ve {@code amount} parametresini normalize ederiz.
     */
    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("Tutar negatif olamaz: " + amount);
        }
        int scale = scaleOf(currency);
        if (amount.stripTrailingZeros().scale() > scale) {
            throw new IllegalArgumentException(
                    currency.getCurrencyCode() + " en fazla " + scale + " ondalık olabilir: " + amount);
        }
        // Normalize: record equals() BigDecimal.equals() kullanır ve o scale'e duyarlıdır (2.0 ≠ 2.00).
        // Para biriminin hanesine çekince Money.of("2.0") ile Money.of("2.00") eşit olur.
        amount = amount.setScale(scale);
    }

    /**
     * Para biriminin kuruş hanesi (ISO 4217): TRY/USD/EUR 2, JPY 0, KWD 3. Sabit 2 yazmak JPY'de "0.50 yen"e
     * izin verirdi (Gün 1 denetimi). Tanımsız (-1, ör. XAU altın) ise 2 varsayılır.
     */
    public static int scaleOf(Currency currency) {
        int digits = currency.getDefaultFractionDigits();
        return digits < 0 ? 2 : digits;
    }

    public static Money of(String amount, String currencyCode) {
        return new Money(new BigDecimal(amount), Currency.getInstance(currencyCode));
    }

    public static Money of(String amount, Currency currency) {
        return new Money(new BigDecimal(amount), currency);
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    /** Sonuç negatif olacaksa {@link IllegalArgumentException}: Money tipi negatif değeri hiç kabul etmez. */
    public Money subtract(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isGreaterThanOrEqual(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) >= 0;
    }

    public boolean hasSameCurrency(Money other) {
        return currency.equals(other.currency);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!hasSameCurrency(other)) {
            throw new IllegalArgumentException("Para birimleri farklı: " + currency + " / " + other.currency);
        }
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + currency.getCurrencyCode();
    }
}
