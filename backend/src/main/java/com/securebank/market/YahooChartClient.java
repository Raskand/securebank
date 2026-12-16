package com.securebank.market;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.client.RestClient;

/**
 * Hisse kaynağı: Yahoo Finance chart API ({@code /v8/finance/chart/THYAO.IS}). Anahtarsız ama <b>resmi değil</b>:
 * Yahoo biçimi değiştirir ya da isteği engellerse bu sınıf hata verir; toplayıcı o sembolü atlar, ekran DB'deki son
 * veriyi göstermeye devam eder. Kalıcı çözüm lisanslı bir sağlayıcı (aynı {@link StockPriceSource} portu).
 *
 * <p>Borsa İstanbul sembolleri Yahoo'da {@code .IS} ekiyle. Tarih ve gün sınırı borsanın saat diliminde (İstanbul):
 * UTC'ye göre gün hesaplamak gece yarısına yakın verilerde yanlış güne yazardı.
 */
public class YahooChartClient implements StockPriceSource {

    static final String SUFFIX = ".IS";
    private static final ZoneId EXCHANGE_ZONE = ZoneId.of("Europe/Istanbul");

    private final RestClient http;
    private final String range;

    public YahooChartClient(RestClient http, int historyDays) {
        this.http = http;
        this.range = historyDays <= 30 ? "1mo" : historyDays <= 90 ? "3mo" : "6mo";
    }

    @Override
    public StockSeries fetch(String symbol) {
        ChartResponse body = http.get()
                .uri("/v8/finance/chart/{symbol}?range=" + range + "&interval=1d", symbol + SUFFIX)
                .retrieve()
                .body(ChartResponse.class);
        if (body == null || body.chart() == null || body.chart().result() == null
                || body.chart().result().isEmpty()) {
            throw new IllegalStateException(symbol + ": Yahoo sonuç döndürmedi");
        }
        Result result = body.chart().result().getFirst();
        Meta meta = result.meta();
        if (meta == null || meta.regularMarketPrice() == null || meta.regularMarketTime() == null) {
            throw new IllegalStateException(symbol + ": fiyat bilgisi yok");
        }
        Instant marketTime = Instant.ofEpochSecond(meta.regularMarketTime());
        return new StockSeries(symbol, meta.currency() == null ? "TRY" : meta.currency(), meta.regularMarketPrice(),
                meta.regularMarketVolume(), marketTime, LocalDate.ofInstant(marketTime, EXCHANGE_ZONE),
                closes(result));
    }

    /** timestamp[] ile close[] aynı uzunlukta; tatil/eksik günlerde close null gelir, atlanır. */
    private static List<DailyClose> closes(Result result) {
        List<DailyClose> closes = new ArrayList<>();
        List<Long> times = result.timestamp();
        if (times == null || result.indicators() == null || result.indicators().quote() == null
                || result.indicators().quote().isEmpty()) {
            return closes;
        }
        Quote quote = result.indicators().quote().getFirst();
        for (int i = 0; i < times.size(); i++) {
            BigDecimal close = at(quote.close(), i);
            if (close != null) {
                closes.add(new DailyClose(LocalDate.ofInstant(Instant.ofEpochSecond(times.get(i)), EXCHANGE_ZONE),
                        close, at(quote.volume(), i)));
            }
        }
        return closes;
    }

    private static <T> T at(List<T> values, int i) {
        return values != null && i < values.size() ? values.get(i) : null;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChartResponse(Chart chart) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Chart(List<Result> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Result(Meta meta, List<Long> timestamp, Indicators indicators) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Meta(String currency, BigDecimal regularMarketPrice, Long regularMarketTime, Long regularMarketVolume) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Indicators(List<Quote> quote) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Quote(List<BigDecimal> close, List<Long> volume) {
    }
}
