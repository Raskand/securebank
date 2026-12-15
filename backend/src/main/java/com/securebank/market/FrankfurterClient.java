package com.securebank.market;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.web.client.RestClient;

/**
 * Kur kaynağı: <a href="https://frankfurter.dev">Frankfurter</a>, Avrupa Merkez Bankası (ECB) referans kurlarını
 * anahtarsız sunan açık kaynak bir API.
 *
 * <p><b>Bilinen sınır:</b> ECB kurları iş günlerinde günde BİR kez (~16:00 CET) yayınlar. Saatlik çekim gün içinde aynı
 * değeri getirir; upsert satırı aynen yazar. Grafik bu yüzden günlük noktalardan oluşur. Gün içi (dakikalık) kur bir
 * piyasa veri sağlayıcısı (ücretli) gerektirir; {@link FxRateSource} portu sayesinde sadece bu sınıf değişir.
 *
 * <p>Tek istekte tarih aralığı çekilir ({@code /2026-11-15..2026-12-15}): her çalışmada son 30 gün yeniden yazılır, bir
 * saat kaçırılsa ya da uygulama günlerce kapalı kalsa bile boşluk kendiliğinden kapanır.
 */
public class FrankfurterClient implements FxRateSource {

    private final RestClient http;

    public FrankfurterClient(RestClient http) {
        this.http = http;
    }

    @Override
    public List<EurRates> fetch(LocalDate from, LocalDate to) {
        TimeSeries body = http.get()
                .uri("/{from}..{to}?base=EUR&symbols=" + FxPair.SOURCE_SYMBOLS, from, to)
                .retrieve()
                .body(TimeSeries.class);
        if (body == null || body.rates() == null) {
            throw new IllegalStateException("Frankfurter boş yanıt döndü");
        }
        return body.rates().entrySet().stream()
                .map(e -> new EurRates(LocalDate.parse(e.getKey()), Map.copyOf(e.getValue())))
                .sorted(Comparator.comparing(EurRates::date))
                .toList();
    }

    /** {@code {"base":"EUR","rates":{"2026-12-14":{"USD":1.0754,...}}}}. Sayılar doğrudan BigDecimal'e okunur. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TimeSeries(String base, Map<String, Map<String, BigDecimal>> rates) {
    }
}
