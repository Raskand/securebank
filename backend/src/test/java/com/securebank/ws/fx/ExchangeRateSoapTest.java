package com.securebank.ws.fx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.securebank.api.ApiTestSupport;
import com.securebank.app.FxQuote;
import com.securebank.app.FxRateService;
import com.securebank.app.FxRateUnavailableException;
import com.securebank.support.FxTestRates;
import java.math.BigDecimal;
import java.net.http.HttpRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Gün 17: SOAP kur servisi uçtan uca: WSDL, ham SOAP zarfı, JAXB istemcisi (WebServiceTemplate), SOAP Fault ve
 * {@code @Cacheable} (Redis, 5 dk). Sunucu ve istemci aynı uygulamada; istemci gerçek HTTP ile kendi /ws'ine gider.
 */
class ExchangeRateSoapTest extends ApiTestSupport {

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    CacheManager caches;
    @Autowired
    ExchangeRateClient client;
    @Autowired
    FxRateService rates;
    @Autowired
    StringRedisTemplate redis;

    @BeforeEach
    void seed() {
        FxTestRates.seed(jdbc, caches);
    }

    @AfterEach
    void clearRates() {
        FxTestRates.clear(jdbc, caches);
    }

    @Test
    void wsdlSozlesmedenUretilirVeErisilebilir() throws Exception {
        var wsdl = getAnonymous("/ws/exchangeRates.wsdl");

        assertThat(wsdl.statusCode()).isEqualTo(200);
        assertThat(wsdl.body()).contains("GetExchangeRateRequest", "GetExchangeRateResponse", "ExchangeRatesPort",
                "http://securebank.com/ws/fx");
    }

    @Test
    void hamSoapZarfiIleKurAlinir() throws Exception {
        String envelope = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                  xmlns:fx="http://securebank.com/ws/fx">
                  <soapenv:Header/>
                  <soapenv:Body>
                    <fx:GetExchangeRateRequest><fx:from>USD</fx:from><fx:to>TRY</fx:to></fx:GetExchangeRateRequest>
                  </soapenv:Body>
                </soapenv:Envelope>""";
        var response = send(HttpRequest.newBuilder(uri("/ws"))
                .header("Content-Type", "text/xml; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(envelope)).build());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("GetExchangeRateResponse", "34.50000000", "2099-01-01");
    }

    @Test
    void istemciDogruVeTersYondeKurAlir() {
        FxQuote direct = client.getRate("USD", "TRY");
        FxQuote inverse = client.getRate("TRY", "USD");

        assertThat(direct.rate()).isEqualByComparingTo("34.5");
        assertThat(direct.rateDate()).isEqualTo(FxTestRates.DATE);
        assertThat(inverse.rate()).isEqualByComparingTo("0.02898551"); // 1 ÷ 34,5, 8 hane, HALF_EVEN
    }

    @Test
    void kurYoksaSoapFaultVeAnlamliHata() {
        assertThatThrownBy(() -> client.getRate("TRY", "XAU"))
                .isInstanceOf(FxRateUnavailableException.class)
                .hasMessageContaining("TRY/XAU");
    }

    /** {@code @Cacheable}: ikinci okuma DB'deki değişikliği görmez (önbellekten), anahtar 5 dk yaşar. */
    @Test
    void kurRedisteBesDakikaOnbellekte() {
        assertThat(rates.rate("EUR", "TRY").rate()).isEqualByComparingTo("37.25");

        FxTestRates.upsert(jdbc, "EUR", "TRY", new BigDecimal("40.00000000")); // kaynak değişti
        assertThat(rates.rate("EUR", "TRY").rate()).isEqualByComparingTo("37.25"); // önbellekten

        Long ttl = redis.getExpire("fxRates::EUR-TRY");
        assertThat(ttl).isNotNull().isBetween(1L, 300L);

        FxTestRates.seed(jdbc, caches);
    }

    /** Gün 17 fix: kurun yaşı sınırlı (5 gün). Toplayıcı durduysa eski kurla işlem yapılmaz. */
    @Test
    void eskiKurKullanilmaz() {
        try {
            jdbc.update("""
                    INSERT INTO fx_rates (base, quote, rate_date, rate, source, fetched_at)
                    VALUES ('XAU', 'TRY', CURRENT_DATE - 10, 2500, 'TEST', now()),
                           ('XAG', 'TRY', CURRENT_DATE, 30, 'TEST', now())""");

            assertThatThrownBy(() -> client.getRate("XAU", "TRY")).isInstanceOf(FxRateUnavailableException.class);
            assertThat(client.getRate("XAG", "TRY").rate()).isEqualByComparingTo("30");
        } finally {
            jdbc.update("DELETE FROM fx_rates WHERE base IN ('XAU', 'XAG')");
        }
    }

    /** Gün 17 fix: istek XSD'ye göre doğrulanır; geçersiz istek iç hata ayrıntısı (NPE) sızdırmaz. */
    @Test
    void sozlesmeyeUymayanIstekDogrulamaHatasiAlir() throws Exception {
        String missingTo = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                  xmlns:fx="http://securebank.com/ws/fx">
                  <soapenv:Body>
                    <fx:GetExchangeRateRequest><fx:from>usd</fx:from></fx:GetExchangeRateRequest>
                  </soapenv:Body>
                </soapenv:Envelope>""";
        var response = send(HttpRequest.newBuilder(uri("/ws"))
                .header("Content-Type", "text/xml; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(missingTo)).build());

        assertThat(response.body()).contains("Fault").doesNotContain("NullPointerException")
                .doesNotContain("at com.securebank");
        // Gün 18 (Gün 17 fix denetimi): hata İSTEMCİNİN (Client fault), sunucu hatası değil
        assertThat(response.body()).containsPattern(":Client</faultcode>");
    }
}
