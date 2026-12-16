package com.securebank.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Hisse fiyat kaynağı (port). Gerçeği {@link YahooChartClient}; testlerde lambda. */
@FunctionalInterface
public interface StockPriceSource {

    /** Bir hissenin son fiyatı ve son ~1 ayın günlük kapanışları. Hata durumunda exception (toplayıcı sembolü atlar). */
    StockSeries fetch(String symbol);

    record StockSeries(
            String symbol,
            String currency,
            BigDecimal price,
            Long volume,
            Instant marketTime,
            LocalDate marketDate,
            List<DailyClose> closes) {
    }

    /** Eskiden yeniye. */
    record DailyClose(LocalDate date, BigDecimal close, Long volume) {
    }
}
