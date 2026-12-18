package com.securebank.support;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Gün 17: testlerde kur tablosu. Piyasa verisi toplayıcısı testlerde kapalı (internete çıkılmaz), tablo boş.
 * Kurlar uzak bir tarihe yazılır: "en güncel kur" sorgusu her zaman bunları bulur. Önbellek temizlenir: başka bir
 * testin 5 dk'lık önbellek değeri bu testin kurunu gölgelemesin.
 */
public final class FxTestRates {

    public static final LocalDate DATE = LocalDate.of(2099, 1, 1);
    public static final BigDecimal USD_TRY = new BigDecimal("34.50000000");
    public static final BigDecimal EUR_TRY = new BigDecimal("37.25000000");
    public static final BigDecimal USD_EUR = new BigDecimal("0.92000000");

    private FxTestRates() {
    }

    public static void seed(JdbcTemplate jdbc, CacheManager caches) {
        upsert(jdbc, "USD", "TRY", USD_TRY);
        upsert(jdbc, "EUR", "TRY", EUR_TRY);
        upsert(jdbc, "USD", "EUR", USD_EUR);
        var cache = caches.getCache("fxRates");
        if (cache != null) {
            cache.clear();
        }
    }

    /**
     * Test kurlarını sil: tablo testler arasında paylaşılıyor. Uzak tarihli satırlar kalırsa piyasa ekranı testi
     * (MarketApiTest, "en güncel kur") onları görür ve kendi yazdığı kur yerine bunu okur (sıra bağımlı kırılma).
     */
    public static void clear(JdbcTemplate jdbc, CacheManager caches) {
        jdbc.update("DELETE FROM fx_rates WHERE rate_date = ?", DATE);
        var cache = caches.getCache("fxRates");
        if (cache != null) {
            cache.clear();
        }
    }

    public static void upsert(JdbcTemplate jdbc, String base, String quote, BigDecimal rate) {
        jdbc.update("""
                INSERT INTO fx_rates (base, quote, rate_date, rate, source, fetched_at)
                VALUES (?, ?, ?, ?, 'TEST', now())
                ON CONFLICT (base, quote, rate_date) DO UPDATE SET rate = EXCLUDED.rate""",
                base, quote, DATE, rate);
    }
}
