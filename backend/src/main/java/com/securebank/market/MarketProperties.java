package com.securebank.market;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ui-refactors-2 (JOB-107): piyasa verisi toplama ayarları ({@code securebank.market.*}, application.yml).
 *
 * <p>Record + {@code @ConfigurationProperties}: değerler constructor'dan bağlanır, nesne değişmez (immutable). Testlerde
 * {@code src/test/resources/config/application.yml} {@code enabled: false} yapar: testler internete çıkmaz.
 *
 * @param enabled     toplayıcı çalışsın mı (kapalıysa API yine DB'deki son veriyi verir)
 * @param fxUrl       Frankfurter (ECB referans kurları) taban adresi
 * @param stocksUrl   Yahoo Finance chart API taban adresi
 * @param historyDays grafik için geriye kaç gün
 * @param requestPause hisse istekleri arası bekleme (kaynağa nazik ol, 429 yeme)
 * @param timeout     tek isteğin bağlantı + okuma zaman aşımı
 * @param staleAfter  son başarılı toplamadan bu kadar süre geçtiyse ekranda "veri güncel değil" uyarısı
 */
@ConfigurationProperties("securebank.market")
public record MarketProperties(
        boolean enabled,
        URI fxUrl,
        URI stocksUrl,
        int historyDays,
        Duration requestPause,
        Duration timeout,
        Duration staleAfter) {
}
