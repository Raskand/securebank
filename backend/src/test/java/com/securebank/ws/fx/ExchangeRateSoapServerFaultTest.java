package com.securebank.ws.fx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.securebank.api.ApiTestSupport;
import com.securebank.market.MarketDataStore;
import java.net.http.HttpRequest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Gün 18 (Gün 17 fix denetimi, Sorun 5): beklenmeyen bir hata (ör. DB kesintisi) SOAP istemcisine iç ayrıntı
 * sızdırmaz: genel metinli Server fault. Ayrı sınıf: {@code @MockitoBean} ayrı bir Spring context'i kurar, diğer SOAP
 * testleri gerçek {@link MarketDataStore}'u kullanmaya devam eder.
 */
class ExchangeRateSoapServerFaultTest extends ApiTestSupport {

    @MockitoBean
    MarketDataStore store;

    @Test
    void beklenmeyenHataGenelMetinliServerFault() throws Exception {
        when(store.latestRate(anyString(), anyString()))
                .thenThrow(new IllegalStateException("connection refused: db-internal-01:5432"));
        String envelope = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                                  xmlns:fx="http://securebank.com/ws/fx">
                  <soapenv:Body>
                    <fx:GetExchangeRateRequest><fx:from>USD</fx:from><fx:to>TRY</fx:to></fx:GetExchangeRateRequest>
                  </soapenv:Body>
                </soapenv:Envelope>""";

        var response = send(HttpRequest.newBuilder(uri("/ws"))
                .header("Content-Type", "text/xml; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(envelope)).build());

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).containsPattern(":Server</faultcode>")
                .contains("Sunucu hatası. Lütfen daha sonra tekrar deneyin.")
                .doesNotContain("db-internal-01").doesNotContain("IllegalStateException");
    }
}
