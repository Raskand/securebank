package com.securebank.app;

import com.securebank.ws.fx.ExchangeRateClient;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 *
 * <p><b>Gün 19: devre kesici + fallback.</b> Çağrı {@code fxCircuitBreaker}'dan geçer ({@code FxCircuitBreakerConfig}).
 * Teknik arızada ya da devre açıkken SON BAŞARILI kur ({@link LastKnownRates}, en fazla 1 saatlik) döner; o da yoksa
 * 503. Fallback kur önbelleğe yazılmaz ({@code unless}): servis düzelir düzelmez taze kura dönülür. Gün 20: fallback
 * yalnızca gösterim (önizleme, {@code stale: true}); dövizli TRANSFER onunla yapılmaz, 503 döner
 * ({@code TransferApplicationService}).
 */
@Service
public class FxRateService {

    public static final String CACHE = "fxRates";
    private static final Logger log = LoggerFactory.getLogger(FxRateService.class);

    private final ExchangeRateClient client;
    private final CircuitBreaker breaker;
    private final LastKnownRates lastKnown;

    public FxRateService(ExchangeRateClient client, CircuitBreaker fxCircuitBreaker, LastKnownRates lastKnown) {
        this.client = client;
        this.breaker = fxCircuitBreaker;
        this.lastKnown = lastKnown;
    }

    @Cacheable(cacheNames = CACHE, key = "#from + '-' + #to", unless = "#result.fallback()")
    public FxQuote rate(String from, String to) {
        if (from.equals(to)) {
            return new FxQuote(from, to, BigDecimal.ONE, LocalDate.now(), "IDENTITY");
        }
        try {
            FxQuote fresh = breaker.executeSupplier(() -> client.getRate(from, to));
            lastKnown.remember(fresh);
            return fresh;
        } catch (CallNotPermittedException e) {
            return fallback(from, to, e);
        } catch (FxRateUnavailableException e) {
            if (!e.isTechnical()) {
                throw e; // "bu kur yok": eski bir kur da doğru cevap olmaz
            }
            return fallback(from, to, e);
        }
    }

    private FxQuote fallback(String from, String to, RuntimeException cause) {
        FxQuote last = lastKnown.find(from, to)
                .orElseThrow(() -> cause instanceof FxRateUnavailableException fx ? fx
                        : new FxRateUnavailableException(from, to, cause));
        log.warn("Kur servisi kullanılamıyor ({}); {}-{} için son bilinen kur kullanılıyor", breaker.getState(), from,
                to);
        return last;
    }
}
