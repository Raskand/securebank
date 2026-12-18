package com.securebank.market;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Piyasa verisinin DB tarafı (V4 tabloları). JPA yerine {@link JdbcTemplate}: tablolar salt "yaz-oku" tabloları, entity
 * yaşam döngüsü (dirty checking, lazy ilişki) gereksiz; asıl ihtiyaç PostgreSQL'in {@code INSERT ... ON CONFLICT}
 * upsert'ü. Upsert sayesinde aynı veriyi tekrar yazmak zararsız (idempotent): saatlik görev iki kez çalışsa ya da iki
 * uygulama kopyası aynı anda toplasa bile tablo tutarlı kalır.
 *
 * <p>Okuma tarafı sabit sayıda sorgu atar (sembol başına değil): 100 hisse için 2 sorgu, N+1 yok (Gün 11).
 */
@Repository
public class MarketDataStore {

    public static final String SOURCE_FX = "FX";
    public static final String SOURCE_STOCKS = "STOCKS";

    private final JdbcTemplate jdbc;

    public MarketDataStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---- yazma ----

    @Transactional
    public void upsertFxRates(List<FxRow> rows, String source, Instant fetchedAt) {
        jdbc.batchUpdate("""
                INSERT INTO fx_rates (base, quote, rate_date, rate, source, fetched_at) VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (base, quote, rate_date) DO UPDATE
                   SET rate = EXCLUDED.rate, source = EXCLUDED.source, fetched_at = EXCLUDED.fetched_at""",
                rows, 200, (ps, row) -> {
                    ps.setString(1, row.pair().base());
                    ps.setString(2, row.pair().quote());
                    ps.setObject(3, row.date());
                    ps.setBigDecimal(4, row.rate());
                    ps.setString(5, source);
                    ps.setTimestamp(6, Timestamp.from(fetchedAt));
                });
    }

    /** Bir hissenin son fiyatı + günlük kapanışları, tek transaction'da (yarım yazılmış hisse olmasın). */
    @Transactional
    public void upsertStock(StockPriceSource.StockSeries series, BigDecimal previousClose, Instant fetchedAt) {
        jdbc.update("""
                INSERT INTO stock_quotes (symbol, currency, price, previous_close, volume, market_time, fetched_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (symbol) DO UPDATE
                   SET currency = EXCLUDED.currency, price = EXCLUDED.price,
                       previous_close = EXCLUDED.previous_close, volume = EXCLUDED.volume,
                       market_time = EXCLUDED.market_time, fetched_at = EXCLUDED.fetched_at""",
                series.symbol(), series.currency(), price(series.price()), previousClose == null ? null
                        : price(previousClose), series.volume(), Timestamp.from(series.marketTime()),
                Timestamp.from(fetchedAt));
        jdbc.batchUpdate("""
                INSERT INTO stock_daily_closes (symbol, trade_date, close, volume) VALUES (?, ?, ?, ?)
                ON CONFLICT (symbol, trade_date) DO UPDATE SET close = EXCLUDED.close, volume = EXCLUDED.volume""",
                series.closes(), 100, (ps, c) -> {
                    ps.setString(1, series.symbol());
                    ps.setObject(2, c.date());
                    ps.setBigDecimal(3, price(c.close()));
                    if (c.volume() == null) {
                        ps.setNull(4, Types.BIGINT);
                    } else {
                        ps.setLong(4, c.volume());
                    }
                });
    }

    public void recordAttempt(String source, Instant at, boolean success, String error) {
        jdbc.update("""
                INSERT INTO market_sync_status (source, last_attempt_at, last_success_at, last_error)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (source) DO UPDATE
                   SET last_attempt_at = EXCLUDED.last_attempt_at,
                       last_success_at = COALESCE(EXCLUDED.last_success_at, market_sync_status.last_success_at),
                       last_error = EXCLUDED.last_error""",
                source, Timestamp.from(at), success ? Timestamp.from(at) : null,
                error == null ? null : error.substring(0, Math.min(error.length(), 500)));
    }

    /** Kaynaktan gelen float gürültüsü (292.2499877) sabit ölçeğe: NUMERIC(20,4). */
    private static BigDecimal price(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    // ---- okuma ----

    public List<String> activeSymbols() {
        return jdbc.queryForList("SELECT symbol FROM stock_symbols WHERE active ORDER BY position", String.class);
    }

    /** Çift başına eskiden yeniye noktalar; {@link FxPair} sırasıyla. Tek sorgu. */
    public Map<FxPair, List<FxPoint>> fxHistory(LocalDate from) {
        Map<FxPair, List<FxPoint>> result = new LinkedHashMap<>();
        for (FxPair pair : FxPair.values()) {
            result.put(pair, new ArrayList<>());
        }
        jdbc.query("SELECT base, quote, rate_date, rate FROM fx_rates WHERE rate_date >= ? ORDER BY rate_date",
                rs -> {
                    for (FxPair pair : FxPair.values()) {
                        if (pair.base().equals(rs.getString("base")) && pair.quote().equals(rs.getString("quote"))) {
                            result.get(pair).add(new FxPoint(rs.getObject("rate_date", LocalDate.class),
                                    rs.getBigDecimal("rate")));
                        }
                    }
                }, from);
        return result;
    }

    /**
     * Gün 17: bir çiftin en güncel kuru (SOAP kur servisi buradan okur). Tablo çiftleri {@link FxPair} yönünde tutar;
     * ters yön (TRY→USD) çağıranın işi.
     */
    public Optional<StoredRate> latestRate(String base, String quote) {
        return jdbc.query("""
                SELECT rate, rate_date, source FROM fx_rates
                WHERE base = ? AND quote = ? ORDER BY rate_date DESC LIMIT 1""",
                (rs, n) -> new StoredRate(rs.getBigDecimal("rate"), rs.getObject("rate_date", LocalDate.class),
                        rs.getString("source")), base, quote).stream().findFirst();
    }

    public record StoredRate(BigDecimal rate, LocalDate date, String source) {
    }

    /** Aktif hisselerin son fiyatları, endeks sırasıyla (henüz hiç fiyatı olmayan sembol listede yok). */
    public List<StockRow> stocks() {
        return jdbc.query("""
                SELECT s.symbol, s.name, q.currency, q.price, q.previous_close, q.volume, q.market_time
                  FROM stock_symbols s JOIN stock_quotes q ON q.symbol = s.symbol
                 WHERE s.active
                 ORDER BY s.position""",
                (rs, i) -> new StockRow(rs.getString("symbol"), rs.getString("name"), rs.getString("currency"),
                        rs.getBigDecimal("price"), rs.getBigDecimal("previous_close"),
                        (Long) rs.getObject("volume"), rs.getTimestamp("market_time").toInstant()));
    }

    /** Sembol → kapanışlar (eskiden yeniye). Tek sorgu, (symbol, trade_date) birincil anahtarı index'i kullanır. */
    public Map<String, List<BigDecimal>> stockHistory(LocalDate from) {
        Map<String, List<BigDecimal>> result = new LinkedHashMap<>();
        jdbc.query("SELECT symbol, close FROM stock_daily_closes WHERE trade_date >= ? ORDER BY symbol, trade_date",
                rs -> {
                    result.computeIfAbsent(rs.getString("symbol"), k -> new ArrayList<>())
                            .add(rs.getBigDecimal("close"));
                }, from);
        return result;
    }

    public Optional<SyncStatus> status(String source) {
        return jdbc.query("SELECT last_attempt_at, last_success_at, last_error FROM market_sync_status WHERE source = ?",
                (rs, i) -> new SyncStatus(rs.getTimestamp("last_attempt_at").toInstant(),
                        Optional.ofNullable(rs.getTimestamp("last_success_at")).map(Timestamp::toInstant)
                                .orElse(null),
                        rs.getString("last_error")), source).stream().findFirst();
    }

    public record FxRow(FxPair pair, LocalDate date, BigDecimal rate) {
    }

    public record FxPoint(LocalDate date, BigDecimal rate) {
    }

    public record StockRow(String symbol, String name, String currency, BigDecimal price, BigDecimal previousClose,
            Long volume, Instant marketTime) {
    }

    public record SyncStatus(Instant lastAttemptAt, Instant lastSuccessAt, String lastError) {
    }
}
