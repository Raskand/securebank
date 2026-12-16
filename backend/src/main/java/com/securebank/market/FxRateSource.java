package com.securebank.market;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Kur kaynağı (port). Gerçeği {@link FrankfurterClient}; testlerde lambda. Toplayıcı kaynağın kim olduğunu bilmez.
 */
@FunctionalInterface
public interface FxRateSource {

    /** {@code from}..{@code to} arası yayınlanmış her gün için EUR bazlı kurlar (hafta sonu/tatil yok). */
    List<EurRates> fetch(LocalDate from, LocalDate to);

    /** Bir günün EUR bazlı kurları: "USD" → 1.0754 (1 EUR = 1.0754 USD). */
    record EurRates(LocalDate date, Map<String, BigDecimal> rates) {
    }
}
