package com.securebank.core.model;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Banka hesabı.
 *
 * <p>Neden {@link BigDecimal}? {@code double} ikili (binary) kayan nokta sayısıdır;
 * 0.1 gibi ondalık değerleri tam tutamaz ({@code 0.1 + 0.2 = 0.30000000000000004}).
 * Para için her kuruş önemli olduğundan ondalık tabanlı ve tam hassasiyetli {@code BigDecimal} kullanılır.
 *
 * <p>Kapsülleme: {@code balance} dışarıdan doğrudan değiştirilemez; sadece {@link #deposit} ve
 * {@link #withdraw} üzerinden, kurallar kontrol edilerek değişir. Negatif bakiye mümkün değildir.
 *
 * <p>{@code final}: alt sınıf {@code withdraw}'ı override edip bakiye kontrolünü atlayamaz ("negatif bakiye olmaz"
 * değişmezini kimse kıramaz). Effective Java: ya kalıtım için tasarla ve belgele, ya da yasakla.
 */
public final class Account {

    /** Bakiye ve tutarlar kuruş hassasiyetinde: en fazla 2 ondalık hane. */
    public static final int SCALE = 2;

    private final UUID id;
    private final String iban;
    private final User owner;
    private final Currency currency;
    private BigDecimal balance;

    public Account(UUID id, String iban, User owner, Currency currency) {
        this.id = Objects.requireNonNull(id, "id");
        this.iban = normalizeIban(iban);
        this.owner = Objects.requireNonNull(owner, "owner");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.balance = BigDecimal.ZERO.setScale(SCALE);
    }

    public static Account open(String iban, User owner, Currency currency) {
        return new Account(UUID.randomUUID(), iban, owner, currency);
    }

    /** Hesaba para yatırır. Tutar pozitif ve en fazla 2 ondalıklı olmalı. */
    public void deposit(BigDecimal amount) {
        BigDecimal valid = requireValidAmount(amount);
        balance = balance.add(valid); // BigDecimal immutable: sonuç geri atanmalı
    }

    /**
     * Hesaptan para çeker. Bakiye yetersizse {@link IllegalStateException} fırlatır ve
     * bakiye DEĞİŞMEZ (önce kontrol, sonra değişiklik).
     */
    public void withdraw(BigDecimal amount) {
        BigDecimal valid = requireValidAmount(amount);
        // equals değil compareTo: new BigDecimal("2.0").equals(new BigDecimal("2.00")) == false (scale farklı)
        if (balance.compareTo(valid) < 0) {
            throw new IllegalStateException("Yetersiz bakiye: " + IbanMask.mask(iban));
        }
        balance = balance.subtract(valid);
    }

    /** Çekilebilir mi? Transfer öncesi her iki tarafı değiştirmeden kontrol etmek için. */
    public boolean canWithdraw(BigDecimal amount) {
        return balance.compareTo(requireValidAmount(amount)) >= 0;
    }

    static BigDecimal requireValidAmount(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Tutar pozitif olmalı: " + amount);
        }
        // 10.50 ve 10.5 aynı tutar; 10.505 ise kuruştan küçük olduğu için reddedilir
        if (amount.stripTrailingZeros().scale() > SCALE) {
            throw new IllegalArgumentException("Tutar en fazla " + SCALE + " ondalık olabilir: " + amount);
        }
        return amount.setScale(SCALE);
    }

    /** Boşlukları siler, büyük harfe çevirir (Locale.ROOT: Türkçe 'i' → 'İ' tuzağına düşmemek için). */
    static String normalizeIban(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("IBAN boş olamaz");
        }
        String iban = raw.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (!iban.matches("TR\\d{24}")) {
            throw new IllegalArgumentException("Geçersiz TR IBAN biçimi");
        }
        return iban;
    }

    public UUID getId() {
        return id;
    }

    public String getIban() {
        return iban;
    }

    public User getOwner() {
        return owner;
    }

    public Currency getCurrency() {
        return currency;
    }

    /** BigDecimal immutable olduğu için referansı dışarı vermek güvenli: kimse içini değiştiremez. */
    public BigDecimal getBalance() {
        return balance;
    }

    @Override
    public String toString() {
        return "Account{iban=" + IbanMask.mask(iban) + ", currency=" + currency + ", balance=" + balance + "}";
    }
}
