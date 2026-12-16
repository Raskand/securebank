package com.securebank.market;

import com.securebank.api.market.FxBoardResponse;
import com.securebank.api.market.StockBoardResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ekranın okuduğu piyasa verisi: SADECE DB'den. Değişim ve yüzde burada, BigDecimal ile hesaplanır; önyüz para/kur
 * aritmetiği yapmaz, sadece biçimlendirir.
 */
@Service
@Transactional(readOnly = true)
public class MarketQueryService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final MarketDataStore store;
    private final MarketProperties properties;
    private final Clock clock;

    public MarketQueryService(MarketDataStore store, MarketProperties properties, Clock clock) {
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    public FxBoardResponse fx() {
        Map<FxPair, List<MarketDataStore.FxPoint>> history = store.fxHistory(since());
        List<FxBoardResponse.Pair> pairs = history.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .map(e -> pair(e.getKey(), e.getValue()))
                .toList();
        Instant updatedAt = lastSuccess(MarketDataStore.SOURCE_FX);
        return new FxBoardResponse("ECB (Frankfurter)", updatedAt, isStale(updatedAt), pairs);
    }

    public StockBoardResponse stocks() {
        Map<String, List<BigDecimal>> history = store.stockHistory(since());
        List<StockBoardResponse.Stock> stocks = store.stocks().stream()
                .map(row -> {
                    BigDecimal change = row.previousClose() == null ? BigDecimal.ZERO
                            : row.price().subtract(row.previousClose());
                    return new StockBoardResponse.Stock(row.symbol(), row.name(), row.currency(), scale2(row.price()),
                            scale2(change), percent(change, row.previousClose()),
                            row.volume() == null ? null : row.volume().toString(), row.marketTime(),
                            history.getOrDefault(row.symbol(), List.of()).stream().map(MarketQueryService::scale2)
                                    .toList());
                })
                .toList();
        Instant updatedAt = lastSuccess(MarketDataStore.SOURCE_STOCKS);
        return new StockBoardResponse("BIST 100", "Yahoo Finance", updatedAt, isStale(updatedAt), stocks);
    }

    private static FxBoardResponse.Pair pair(FxPair pair, List<MarketDataStore.FxPoint> points) {
        MarketDataStore.FxPoint last = points.getLast();
        BigDecimal previous = points.size() > 1 ? points.get(points.size() - 2).rate() : null;
        BigDecimal change = previous == null ? BigDecimal.ZERO : last.rate().subtract(previous);
        return new FxBoardResponse.Pair(pair.base(), pair.quote(), scale4(last.rate()), scale4(change),
                percent(change, previous), last.date(),
                points.stream().map(p -> new FxBoardResponse.Point(p.date(), scale4(p.rate()))).toList());
    }

    /** Yüzde değişim, 2 hane. Önceki değer yoksa (ilk gün) "0.00". */
    static String percent(BigDecimal change, BigDecimal previous) {
        if (previous == null || previous.signum() == 0) {
            return "0.00";
        }
        return change.multiply(HUNDRED).divide(previous, 2, RoundingMode.HALF_UP).toPlainString();
    }

    /** Kur gösterim geleneği: 4 hane. HALF_EVEN: saklanan 8 haneden gösterime. */
    private static String scale4(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_EVEN).toPlainString();
    }

    private static String scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private LocalDate since() {
        return LocalDate.ofInstant(clock.instant(), MarketDataCollector.BANK_ZONE).minusDays(properties.historyDays());
    }

    private Instant lastSuccess(String source) {
        return store.status(source).map(MarketDataStore.SyncStatus::lastSuccessAt).orElse(null);
    }

    private boolean isStale(Instant updatedAt) {
        return updatedAt == null || updatedAt.plus(properties.staleAfter()).isBefore(clock.instant());
    }
}
