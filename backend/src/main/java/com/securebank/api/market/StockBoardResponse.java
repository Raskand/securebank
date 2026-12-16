package com.securebank.api.market;

import java.time.Instant;
import java.util.List;

/** {@code GET /api/markets/stocks}: BIST 100, endeks sırasıyla (sıralama önyüzde, kullanıcı seçer). */
public record StockBoardResponse(String index, String source, Instant updatedAt, boolean stale, List<Stock> stocks) {

    /**
     * @param price     son fiyat, 2 hane
     * @param change    önceki kapanışa göre fark
     * @param changePct yüzde, 2 hane
     * @param volume    günlük işlem adedi (lot), tam sayı STRING: milyarlar JS {@code number}'ında güvenli ama tutarlı
     *                  olsun diye tüm sayılar string
     * @param history   son ~30 günün kapanışları, eskiden yeniye ("değer akışı" grafiği)
     */
    public record Stock(String symbol, String name, String currency, String price, String change, String changePct,
            String volume, Instant marketTime, List<String> history) {
    }
}
