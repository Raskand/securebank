package com.securebank.api.market;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * {@code GET /api/markets/fx}. Kur ve değişimler string (BigDecimal'ın kesin hâli; JS {@code number}'a çevrilmez).
 *
 * @param updatedAt son BAŞARILI toplama zamanı (henüz hiç toplanmadıysa null)
 * @param stale     son başarılı toplama {@code staleAfter}'dan eski: ekranda "veri güncel değil" uyarısı
 */
public record FxBoardResponse(String source, Instant updatedAt, boolean stale, List<Pair> pairs) {

    /**
     * @param rate      1 base = rate quote, 4 hane ("51.2316")
     * @param change    bir önceki yayın gününe göre fark
     * @param changePct yüzde, 2 hane ("-0.61")
     * @param rateDate  kurun geçerli olduğu gün (ECB yayın günü)
     * @param history   eskiden yeniye, son eleman = rate
     */
    public record Pair(String base, String quote, String rate, String change, String changePct, LocalDate rateDate,
            List<Point> history) {
    }

    public record Point(LocalDate date, String rate) {
    }
}
