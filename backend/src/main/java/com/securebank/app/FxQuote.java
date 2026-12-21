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
public record FxQuote(String from, String to, BigDecimal rate, LocalDate rateDate, String source, boolean fallback)
        implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Kaynaktan taze gelen kur (Gün 17 çağrıları). */
    public FxQuote(String from, String to, BigDecimal rate, LocalDate rateDate, String source) {
        this(from, to, rate, rateDate, source, false);
    }

    /**
     * Gün 19: devre kesici açıkken ya da kur servisi hata verirken kullanılan SON BAŞARILI kur. Önbelleğe yazılmaz
     * (servis düzelince hemen taze kura dönülsün), API yanıtında {@code stale: true}.
     */
    public FxQuote asFallback() {
        return new FxQuote(from, to, rate, rateDate, source, true);
    }

    /**
     * Gönderilen tutarın karşılığı, alıcı para biriminin kuruş hanesine AŞAĞI yuvarlanmış (Gün 17 fix, denetim).
     * HALF_EVEN müşteriye ödenen tutarda arbitraj açıyordu: 34,50 kurunda 0,18 TL → 0,01 USD (0,0052 yukarı) → 0,34 TL;
     * her gidiş-dönüşte 0,16 TL bedava. Banka müşteriye kesirli kuruş ödemez: DOWN. Kur 8 hane, sonuç 2 hane: yuvarlama
     * tek ve en sonda. Karşılığı 0'a inen tutar (ör. 0,01 TL → 0,00 USD) alan katmanında INVALID_AMOUNT ile reddedilir.
     */
    public Money convert(Money debited) {
        if (!debited.currency().getCurrencyCode().equals(from)) {
            throw new IllegalArgumentException("Kur " + from + " için, tutar " + debited.currency());
        }
        Currency target = Currency.getInstance(to);
        return new Money(debited.amount().multiply(rate).setScale(Money.scaleOf(target), RoundingMode.DOWN),
                target);
    }
}
