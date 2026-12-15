package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.market.FxRateSource;
import com.securebank.market.MarketDataCollector;
import com.securebank.market.MarketDataStore;
import com.securebank.market.MarketProperties;
import com.securebank.market.StockPriceSource;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * ui-refactors-2: toplayıcı → DB → API zinciri, gerçek PostgreSQL'de. Kaynaklar sahte (lambda): testler internete
 * çıkmaz, sonuçlar sabit. API'nin dış kaynağı HİÇ çağırmadığını da gösterir: kaynak hata verince bile son veri döner.
 */
class MarketApiTest extends ApiTestSupport {

    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

    @Autowired
    MarketDataStore store;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    Clock clock;

    private final LocalDate today = LocalDate.now(ISTANBUL);
    private final MarketProperties props = new MarketProperties(false, null, null, 30, Duration.ZERO,
            Duration.ofSeconds(1), Duration.ofHours(3));

    /**
     * İki yayın günü: 3 gün önce ve bugün. USD/TRY/CNY ECB'nin 11.12 ve 14.12 değerleri; GBP/CHF/JPY/CAD temsili
     * (12 çiftin hepsi oluşsun).
     */
    static FxRateSource ecb(LocalDate today) {
        Map<String, BigDecimal> others = Map.of("GBP", new BigDecimal("0.8425"), "CHF", new BigDecimal("0.9380"),
                "JPY", new BigDecimal("167.42"), "CAD", new BigDecimal("1.4870"));
        return (from, to) -> List.of(
                new FxRateSource.EurRates(today.minusDays(3), merge(others, Map.of("USD", new BigDecimal("1.0820"),
                        "TRY", new BigDecimal("55.4064"), "CNY", new BigDecimal("7.2284")))),
                new FxRateSource.EurRates(today, merge(others, Map.of("USD", new BigDecimal("1.0754"),
                        "TRY", new BigDecimal("55.0944"), "CNY", new BigDecimal("7.1966")))));
    }

    private static Map<String, BigDecimal> merge(Map<String, BigDecimal> a, Map<String, BigDecimal> b) {
        var all = new HashMap<>(a);
        all.putAll(b);
        return all;
    }

    /** Sadece THYAO ve ASELS gelir, diğer 98 sembol hata verir (kısmi başarı). */
    static StockPriceSource twoStocks(LocalDate today) {
        return symbol -> switch (symbol) {
            case "THYAO" -> series(symbol, today, "288.50", "292.25");
            case "ASELS" -> series(symbol, today, "300.00", "297.00");
            default -> throw new IllegalStateException(symbol + ": kaynak hatası");
        };
    }

    static StockPriceSource.StockSeries series(String symbol, LocalDate today, String yesterday, String now) {
        Instant marketTime = today.atTime(15, 0).atZone(ISTANBUL).toInstant();
        return new StockPriceSource.StockSeries(symbol, "TRY", new BigDecimal(now), 31_250_000L, marketTime, today,
                List.of(new StockPriceSource.DailyClose(today.minusDays(1), new BigDecimal(yesterday), 25_000_000L),
                        new StockPriceSource.DailyClose(today, new BigDecimal(now), 31_250_000L)));
    }

    private MarketDataCollector collector(FxRateSource fx, StockPriceSource stocks) {
        return new MarketDataCollector(fx, stocks, store, props, clock);
    }

    @Test
    void kurlarDbdenOkunurCaprazKurVeDegisimDogru() throws Exception {
        assertThat(collector(ecb(today), twoStocks(today)).collectAll()).isTrue();

        var response = get("/api/markets/fx");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
                v -> assertThat(v).contains("max-age=60").contains("private"));
        List<String> bases = json(response, "$.pairs[*].base");
        List<String> quotes = json(response, "$.pairs[*].quote");
        assertThat(bases).hasSize(12);
        assertThat(bases.subList(0, 3)).containsExactly("USD", "EUR", "GBP");
        assertThat(quotes).contains("TRY", "USD", "EUR", "JPY");
        assertThat(json(response, "$.pairs[0].quote").toString()).isEqualTo("TRY");
        assertThat(json(response, "$.pairs[0].rate").toString()).isEqualTo("51.2315");
        assertThat(json(response, "$.pairs[0].change").toString()).isEqualTo("0.0241");
        assertThat(json(response, "$.pairs[0].changePct").toString()).isEqualTo("0.05");
        assertThat(json(response, "$.pairs[0].rateDate").toString()).isEqualTo(today.toString());
        List<String> history = json(response, "$.pairs[0].history[*].rate");
        assertThat(history).containsExactly("51.2074", "51.2315");
        assertThat((Boolean) json(response, "$.stale")).isFalse();
    }

    @Test
    void hisselerKismiBasarida() throws Exception {
        collector(ecb(today), twoStocks(today)).collectAll();

        var response = get("/api/markets/stocks");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response, "$.index").toString()).isEqualTo("BIST 100");
        assertThat(json(response, "$.stocks[?(@.symbol=='THYAO')].price").toString()).contains("292.25");
        assertThat(json(response, "$.stocks[?(@.symbol=='THYAO')].change").toString()).contains("3.75");
        // (292.25 − 288.50) ÷ 288.50 × 100 = 1.2998 → 1.30
        assertThat(json(response, "$.stocks[?(@.symbol=='THYAO')].changePct").toString()).contains("1.30");
        assertThat(json(response, "$.stocks[?(@.symbol=='ASELS')].changePct").toString()).contains("-1.00");
        assertThat(json(response, "$.stocks[?(@.symbol=='THYAO')].volume").toString()).contains("31250000");
        assertThat(json(response, "$.stocks[?(@.symbol=='THYAO')].history[*]").toString())
                .contains("288.50", "292.25");
        // Endeks sırası: ASELS (1.) THYAO'dan (4.) önce
        List<String> symbols = json(response, "$.stocks[*].symbol");
        assertThat(symbols.indexOf("ASELS")).isLessThan(symbols.indexOf("THYAO"));
        // Hata veren semboller durum tablosunda
        assertThat(store.status(MarketDataStore.SOURCE_STOCKS)).hasValueSatisfying(s -> {
            assertThat(s.lastSuccessAt()).isNotNull();
            assertThat(s.lastError()).startsWith("98/100 sembol alınamadı");
        });
    }

    @Test
    void kaynakCokerseSonVeriGosterilir() throws Exception {
        collector(ecb(today), twoStocks(today)).collectAll();
        Instant before = store.status(MarketDataStore.SOURCE_FX).orElseThrow().lastSuccessAt();

        FxRateSource down = (from, to) -> {
            throw new IllegalStateException("bağlantı reddedildi");
        };
        collector(down, symbol -> {
            throw new IllegalStateException("429");
        }).collectAll();

        var fx = get("/api/markets/fx");
        assertThat(fx.statusCode()).isEqualTo(200);
        assertThat(json(fx, "$.pairs[0].rate").toString()).isEqualTo("51.2315");
        var status = store.status(MarketDataStore.SOURCE_FX).orElseThrow();
        assertThat(status.lastSuccessAt()).isEqualTo(before);
        assertThat(status.lastError()).contains("bağlantı reddedildi");
        assertThat(get("/api/markets/stocks").statusCode()).isEqualTo(200);
    }

    @Test
    void tekrarToplamakSatirCogaltmaz() {
        collector(ecb(today), twoStocks(today)).collectAll();
        collector(ecb(today), twoStocks(today)).collectAll();

        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM fx_rates WHERE base = 'USD' AND quote = 'TRY' AND rate_date = ?",
                Integer.class, today);
        assertThat(rows).isEqualTo(1);
        Integer closes = jdbc.queryForObject(
                "SELECT count(*) FROM stock_daily_closes WHERE symbol = 'THYAO' AND trade_date = ?", Integer.class,
                today);
        assertThat(closes).isEqualTo(1);
    }

    @Test
    void girisGerekir() throws Exception {
        assertThat(getAnonymous("/api/markets/fx").statusCode()).isEqualTo(401);
        assertThat(getAnonymous("/api/markets/stocks").statusCode()).isEqualTo(401);
    }
}
