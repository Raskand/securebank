package com.securebank.market;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Saatlik toplayıcı: kaynaklardan çeker, DB'ye yazar. API bu sınıfı hiç çağırmaz; sadece DB'yi okur. Böylece:
 * <ul>
 *   <li>kullanıcı isteği dış servise bağlı değil (Yahoo yavaş ya da kapalıysa sayfa yine açılır, son veri görünür),</li>
 *   <li>100 hisse × her kullanıcı isteği yerine saatte bir kez 100 istek (kaynak limitleri),</li>
 *   <li>geçmiş birikir (grafik).</li>
 * </ul>
 *
 * <p><b>Hata izolasyonu:</b> bir hissenin hatası diğerlerini durdurmaz (sembol bazında try/catch); kur hatası hisseleri
 * durdurmaz. Sonuç {@code market_sync_status}'a yazılır, ekrandaki "son güncelleme" oradan gelir.
 *
 * <p><b>Çakışma:</b> açılıştaki ilk toplama ile saatlik görev üst üste gelirse ikincisi beklemeden çıkar
 * ({@link AtomicBoolean#compareAndSet}). Birden çok uygulama kopyasında (yatay ölçek) iki kopya da toplar; upsert
 * sayesinde veri bozulmaz, sadece istek iki katı olur. Tek kopyada çalıştırmak için ShedLock gibi DB kilidi gerekir.
 *
 * <p>Spring'e {@link MarketConfig} bağlar ({@code @Scheduled} ve açılış tetikleyicisi orada); bu sınıf düz Java, testte
 * sahte kaynaklarla (lambda) kurulur.
 */
public class MarketDataCollector {

    private static final Logger log = LoggerFactory.getLogger(MarketDataCollector.class);
    static final ZoneId BANK_ZONE = ZoneId.of("Europe/Istanbul");

    private final FxRateSource fxSource;
    private final StockPriceSource stockSource;
    private final MarketDataStore store;
    private final MarketProperties properties;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public MarketDataCollector(FxRateSource fxSource, StockPriceSource stockSource, MarketDataStore store,
            MarketProperties properties, Clock clock) {
        this.fxSource = fxSource;
        this.stockSource = stockSource;
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    /** @return false: başka bir toplama sürüyordu, bu çağrı bir şey yapmadı. */
    public boolean collectAll() {
        if (!running.compareAndSet(false, true)) {
            log.info("Piyasa toplama zaten çalışıyor, atlandı");
            return false;
        }
        try {
            collectFx();
            collectStocks();
            return true;
        } finally {
            running.set(false);
        }
    }

    void collectFx() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, BANK_ZONE);
        try {
            List<MarketDataStore.FxRow> rows = new ArrayList<>();
            for (FxRateSource.EurRates day : fxSource.fetch(today.minusDays(properties.historyDays()), today)) {
                for (FxPair pair : FxPair.values()) {
                    pair.rateFrom(day.rates()).ifPresent(rate -> rows.add(new MarketDataStore.FxRow(pair, day.date(),
                            rate)));
                }
            }
            if (rows.isEmpty()) {
                throw new IllegalStateException("kaynak hiç kur döndürmedi");
            }
            store.upsertFxRates(rows, "ECB (Frankfurter)", now);
            store.recordAttempt(MarketDataStore.SOURCE_FX, now, true, null);
            log.info("Kurlar güncellendi: {} satır", rows.size());
        } catch (RuntimeException e) {
            // Kaynak hatası uygulamayı durdurmaz: son DB verisi gösterilmeye devam eder, durum tablosuna yazılır
            log.warn("Kurlar alınamadı: {}", e.toString());
            store.recordAttempt(MarketDataStore.SOURCE_FX, now, false, e.toString());
        }
    }

    void collectStocks() {
        Instant now = clock.instant();
        List<String> symbols = store.activeSymbols();
        List<String> failed = new ArrayList<>();
        for (String symbol : symbols) {
            try {
                StockPriceSource.StockSeries series = stockSource.fetch(symbol);
                store.upsertStock(series, previousClose(series), now);
            } catch (RuntimeException e) {
                failed.add(symbol);
                log.debug("{} alınamadı: {}", symbol, e.toString());
            }
            pause();
        }
        boolean anySuccess = failed.size() < symbols.size();
        String error = failed.isEmpty() ? null
                : failed.size() + "/" + symbols.size() + " sembol alınamadı: " + String.join(", ", failed);
        store.recordAttempt(MarketDataStore.SOURCE_STOCKS, now, anySuccess, error);
        if (failed.isEmpty()) {
            log.info("Hisseler güncellendi: {}", symbols.size());
        } else {
            log.warn("Hisseler kısmen güncellendi: {}", error);
        }
    }

    /**
     * Önceki kapanış: fiyatın günü olan {@code marketDate}'ten ÖNCEKİ son kapanış. Yahoo seride bugünü de verir (son
     * eleman = bugünkü fiyat); "son eleman bir önceki" varsaymak seans açıkken değişimi hep %0 gösterirdi.
     */
    static BigDecimal previousClose(StockPriceSource.StockSeries series) {
        BigDecimal previous = null;
        for (StockPriceSource.DailyClose close : series.closes()) {
            if (close.date().isBefore(series.marketDate())) {
                previous = close.close();
            }
        }
        return previous;
    }

    private void pause() {
        if (properties.requestPause() == null || properties.requestPause().isZero()) {
            return;
        }
        try {
            Thread.sleep(properties.requestPause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
