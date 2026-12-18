package com.securebank.app;

import com.securebank.ws.fx.ExchangeRateClient;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Gün 17: dövizli işlemlerin kuru. Kaynak SOAP kur servisi ({@link ExchangeRateClient}); sonuç Redis'te 5 dakika
 * önbellekte ({@code CacheConfig}).
 *
 * <p><b>{@code @Cacheable} nasıl çalışır?</b> Spring bu bean'in yerine bir proxy koyar. Proxy önce önbelleğe bakar
 * ({@code fxRates::USD-TRY}); varsa metodu HİÇ çağırmadan değeri döner, yoksa metodu çağırıp sonucu yazar. Aynı
 * sınıfın içinden {@code this.rate(...)} çağrısı proxy'den geçmez, önbellek devreye girmez ({@code @Transactional}'daki
 * self-invocation ile aynı tuzak). Bu yüzden dönüşüm ({@link FxQuote#convert}) çağıranda.
 *
 * <p>İstisna önbelleğe yazılmaz: kur alınamadıysa sonraki istek tekrar dener.
 *
 * <p><b>Neden 5 dk?</b> Kaynak kurlar saatlik güncelleniyor; 5 dk, SOAP çağrısını dakikada bir çifte indirir ve
 * kullanıcının önizlemede gördüğü kurla transferdeki kurun farklı olma ihtimalini küçük tutar.
 */
@Service
public class FxRateService {

    public static final String CACHE = "fxRates";

    private final ExchangeRateClient client;

    public FxRateService(ExchangeRateClient client) {
        this.client = client;
    }

    @Cacheable(cacheNames = CACHE, key = "#from + '-' + #to")
    public FxQuote rate(String from, String to) {
        if (from.equals(to)) {
            return new FxQuote(from, to, BigDecimal.ONE, LocalDate.now(), "IDENTITY");
        }
        return client.getRate(from, to);
    }
}
