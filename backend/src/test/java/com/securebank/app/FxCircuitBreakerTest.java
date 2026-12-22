package com.securebank.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import com.securebank.api.ApiTestSupport;
import com.securebank.ws.fx.ExchangeRateClient;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.ws.client.WebServiceIOException;

/**
 * Gün 19: kur servisi devre kesicisi ve "son bilinen kur" fallback'i. Kur istemcisi taklit (mock): servis istenince
 * çalışıyor, istenince çöküyor. Devre kesici bean'i gerçek; her testten önce CLOSED'a sıfırlanır.
 */
class FxCircuitBreakerTest extends ApiTestSupport {

    @MockitoBean
    ExchangeRateClient client;
    @Autowired
    FxRateService rates;
    @Autowired
    CircuitBreaker fxCircuitBreaker;
    @Autowired
    CacheManager caches;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    LastKnownRates lastKnown;

    private final FxQuote usdTry = new FxQuote("USD", "TRY", new BigDecimal("34.5"), LocalDate.of(2026, 12, 18), "TCMB");

    @BeforeEach
    void clean() {
        fxCircuitBreaker.reset();
        reset(client);
        clearCache();
        redis.delete(List.of(LastKnownRates.key("USD", "TRY"), LastKnownRates.key("EUR", "TRY")));
    }

    private void clearCache() {
        var cache = caches.getCache(FxRateService.CACHE);
        if (cache != null) {
            // invalidate: hemen ve kesin (Spring 6.1+). clear() ertelenmiş/asenkron temizleyebilir; sonraki çağrı
            // hâlâ önbellekten okuyabiliyordu (CI'da görüldü)
            cache.invalidate();
        }
    }

    private static FxRateUnavailableException down(String from, String to) {
        return new FxRateUnavailableException(from, to, new WebServiceIOException("bağlantı reddedildi"), true);
    }

    @Test
    void servisDusunceSonBilinenKurStaleOlarakDoner() throws Exception {
        when(client.getRate("EUR", "TRY"))
                .thenReturn(new FxQuote("EUR", "TRY", new BigDecimal("37.25"), LocalDate.of(2026, 12, 18), "TCMB"));
        lastKnown.remember(usdTry); // USD-TRY için daha önce başarılı bir çağrı olmuş, şimdi servis çöktü
        when(client.getRate("USD", "TRY")).thenThrow(down("USD", "TRY"));

        var fresh = get("/api/fx/quote?from=EUR&to=TRY&amount=100.00");
        var stale = get("/api/fx/quote?from=USD&to=TRY&amount=100.00");

        assertThat(fresh.statusCode()).isEqualTo(200);
        assertThat(fresh.body()).doesNotContain("stale");
        assertThat(stale.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Boolean>read(stale.body(), "$.stale")).isTrue();
        assertThat(JsonPath.<String>read(stale.body(), "$.rate")).isEqualTo("34.5");
        assertThat(JsonPath.<String>read(stale.body(), "$.converted.amount")).isEqualTo("3450.00");
    }

    @Test
    void fallbackOnbellegeYazilmazServisDuzelinceTazeKur() {
        lastKnown.remember(usdTry); // daha önce başarılı bir çağrı olmuş
        when(client.getRate("USD", "TRY")).thenThrow(down("USD", "TRY"))
                .thenReturn(new FxQuote("USD", "TRY", new BigDecimal("35.0"), LocalDate.of(2026, 12, 19), "TCMB"));

        assertThat(rates.rate("USD", "TRY").fallback()).isTrue();
        FxQuote recovered = rates.rate("USD", "TRY"); // önbellekte fallback YOK: servis tekrar soruldu

        assertThat(recovered.fallback()).isFalse();
        assertThat(recovered.rate()).isEqualByComparingTo("35.0");
    }

    /** Gün 20 (Gün 19 denetimi, Sorun 1): eski kur yalnız gösterim için; onunla para çevrilmez. */
    @Test
    void fallbackKurlaDovizliTransferYapilmaz() throws Exception {
        lastKnown.remember(usdTry);
        when(client.getRate("USD", "TRY")).thenThrow(down("USD", "TRY"));
        var usd = myAccount(USD, "100.00");
        var tl = myAccount(TRY, "0.00");

        var response = post("/api/transfers", "{\"fromIban\":\"" + usd.getIban() + "\",\"toIban\":\"" + tl.getIban()
                + "\",\"amount\":{\"amount\":\"10.00\",\"currency\":\"USD\"}}",
                "Idempotency-Key", java.util.UUID.randomUUID().toString());

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo("FX_RATE_UNAVAILABLE");
        assertThat(accounts.findById(usd.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("100.00");
        // Önizleme ise son bilinen kuru gösteriyor
        assertThat(JsonPath.<Boolean>read(get("/api/fx/quote?from=USD&to=TRY").body(), "$.stale")).isTrue();
    }

    @Test
    void sonBilinenKurYoksa503() throws Exception {
        when(client.getRate("EUR", "TRY")).thenThrow(down("EUR", "TRY"));

        var response = get("/api/fx/quote?from=EUR&to=TRY");

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo("FX_RATE_UNAVAILABLE");
    }

    @Test
    void hataOraniEsigiAsilincaAcilirVeServisArtikCagrilmaz() {
        when(client.getRate(anyString(), anyString())).thenThrow(down("EUR", "TRY"));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> rates.rate("EUR", "TRY")).isInstanceOf(FxRateUnavailableException.class);
        }
        assertThat(fxCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        // OPEN: çökmüş servise istek gitmez, kullanıcı zaman aşımı beklemez
        assertThatThrownBy(() -> rates.rate("EUR", "TRY")).isInstanceOf(FxRateUnavailableException.class);
        verify(client, times(5)).getRate("EUR", "TRY");
    }

    @Test
    void kurYokCevabiDevreyiAcmaz() {
        when(client.getRate(anyString(), anyString()))
                .thenThrow(new FxRateUnavailableException("TRY", "XAU", new RuntimeException("SOAP Fault"), false));

        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> rates.rate("TRY", "XAU")).isInstanceOf(FxRateUnavailableException.class);
        }

        assertThat(fxCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void yariAcikDenemelerBasariliysaKapanir() {
        when(client.getRate("USD", "TRY")).thenReturn(usdTry);
        when(client.getRate("EUR", "TRY"))
                .thenReturn(new FxQuote("EUR", "TRY", new BigDecimal("37.25"), LocalDate.of(2026, 12, 18), "TCMB"));
        fxCircuitBreaker.transitionToOpenState();
        fxCircuitBreaker.transitionToHalfOpenState(); // bekleme süresi (30 sn) doldu

        // İki farklı çift: ikinci çağrı önbellekten dönüp devre kesiciyi atlamasın
        rates.rate("USD", "TRY");
        rates.rate("EUR", "TRY");
        verify(client).getRate("EUR", "TRY");

        assertThat(fxCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }
}
