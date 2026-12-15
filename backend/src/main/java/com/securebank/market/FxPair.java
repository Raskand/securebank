package com.securebank.market;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Optional;

/**
 * Ekranda gösterilen kur çiftleri. Kaynak (ECB) kurları EUR bazında yayınlar: 1 EUR = x USD / y TRY / z CNY. Diğer
 * çiftler çapraz kurdur: USD/TRY = (EUR→TRY) ÷ (EUR→USD).
 *
 * <p><b>Bölme ve yuvarlama:</b> {@code BigDecimal.divide} ölçek verilmezse sonsuz ondalıkta (1 ÷ 3)
 * {@code ArithmeticException} atar. {@link MathContext#DECIMAL64} (16 anlamlı hane, HALF_EVEN) ile böl, sonra
 * saklama ölçeğine (8 hane) yuvarla. HALF_EVEN ("banker's rounding"): çok sayıda yuvarlamada yukarı kayma birikmesin.
 */
public enum FxPair {
    USD_TRY("USD", "TRY"),
    EUR_TRY("EUR", "TRY"),
    USD_EUR("USD", "EUR"),
    CNY_TRY("CNY", "TRY"),
    CNY_EUR("CNY", "EUR");

    /** Kaynaktan istenen para birimleri (EUR bazında). */
    public static final String SOURCE_SYMBOLS = "USD,TRY,CNY";
    public static final int STORED_SCALE = 8;

    private final String base;
    private final String quote;

    FxPair(String base, String quote) {
        this.base = base;
        this.quote = quote;
    }

    public String base() {
        return base;
    }

    public String quote() {
        return quote;
    }

    /**
     * 1 base = ? quote. {@code eurRates}: 1 EUR'nun karşılıkları (EUR'nun kendisi 1). Eksik para birimi varsa boş.
     */
    public Optional<BigDecimal> rateFrom(Map<String, BigDecimal> eurRates) {
        BigDecimal eurToBase = "EUR".equals(base) ? BigDecimal.ONE : eurRates.get(base);
        BigDecimal eurToQuote = "EUR".equals(quote) ? BigDecimal.ONE : eurRates.get(quote);
        if (eurToBase == null || eurToQuote == null || eurToBase.signum() <= 0) {
            return Optional.empty();
        }
        return Optional.of(eurToQuote.divide(eurToBase, MathContext.DECIMAL64)
                .setScale(STORED_SCALE, RoundingMode.HALF_EVEN));
    }
}
