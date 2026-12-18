package com.securebank.app;

import com.securebank.core.money.Money;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Currency;

/**
 * Gün 17: bir kur: 1 {@code from} = {@code rate} {@code to}. Redis önbelleğine yazıldığı için {@link Serializable}
 * (önbellek değeri JDK serileştirmesiyle saklanıyor); alanlar String/BigDecimal/LocalDate, hepsi serileştirilebilir.
 */
public record FxQuote(String from, String to, BigDecimal rate, LocalDate rateDate, String source)
        implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Gönderilen tutarın karşılığı, alıcı para biriminin kuruş hanesine yuvarlanmış. HALF_EVEN ("banker's rounding"):
     * çok sayıda işlemde yuvarlama farkları tek yöne birikmez. Kur 8 hane, sonuç 2 hane: yuvarlama tek ve en sonda.
     */
    public Money convert(Money debited) {
        if (!debited.currency().getCurrencyCode().equals(from)) {
            throw new IllegalArgumentException("Kur " + from + " için, tutar " + debited.currency());
        }
        Currency target = Currency.getInstance(to);
        return new Money(debited.amount().multiply(rate).setScale(Money.scaleOf(target), RoundingMode.HALF_EVEN),
                target);
    }
}
