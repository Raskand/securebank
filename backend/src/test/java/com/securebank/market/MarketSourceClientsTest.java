package com.securebank.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Kaynak istemcileri, gerçek ağ olmadan: {@link MockRestServiceServer} RestClient'ın HTTP katmanını değiştirir, istek
 * adresini doğrular ve kayıtlı bir yanıt döner. Yanıt örnekleri kaynakların gerçek biçiminden kısaltıldı.
 */
class MarketSourceClientsTest {

    @Test
    void frankfurterZamanSerisi() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://fx.test/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://fx.test/v1/2026-12-10..2026-12-14?base=EUR&symbols=" + FxPair.SOURCE_SYMBOLS))
                .andRespond(withSuccess("""
                        {"amount":1.0,"base":"EUR","start_date":"2026-12-10","end_date":"2026-12-14",
                         "rates":{"2026-12-14":{"CNY":7.1966,"TRY":55.0944,"USD":1.0754},
                                  "2026-12-11":{"CNY":7.2284,"TRY":55.4064,"USD":1.0820}}}""",
                        MediaType.APPLICATION_JSON));

        var days = new FrankfurterClient(builder.build())
                .fetch(LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-14"));

        server.verify();
        assertThat(days).extracting(FxRateSource.EurRates::date)
                .containsExactly(LocalDate.parse("2026-12-11"), LocalDate.parse("2026-12-14")); // tarih sırası
        // JSON sayısı double'a değil doğrudan BigDecimal'e: 55.0944 aynen
        assertThat(days.getLast().rates().get("TRY")).isEqualByComparingTo("55.0944");
    }

    @Test
    void yahooChart() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://yahoo.test")
                .defaultHeader("User-Agent", "test-agent");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        // 3 gün: 12.12 hafta sonu yok; 11.12 kapanışı null (eksik veri, atlanmalı); fiyat 14.12 15:00 İstanbul
        server.expect(requestTo("https://yahoo.test/v8/finance/chart/THYAO.IS?range=1mo&interval=1d"))
                .andExpect(header("User-Agent", "test-agent"))
                .andRespond(withSuccess("""
                        {"chart":{"result":[{"meta":{"currency":"TRY","symbol":"THYAO.IS",
                           "regularMarketPrice":292.25,"regularMarketTime":1797249600,"regularMarketVolume":31250000},
                         "timestamp":[1796889600,1796976000,1797235200],
                         "indicators":{"quote":[{"close":[288.5,null,292.2499877929688],
                                                  "volume":[25000000,null,31250000]}]}}],"error":null}}""",
                        MediaType.APPLICATION_JSON));

        var series = new YahooChartClient(builder.build(), 30).fetch("THYAO");

        server.verify();
        assertThat(series.symbol()).isEqualTo("THYAO");
        assertThat(series.price()).isEqualByComparingTo("292.25");
        assertThat(series.marketDate()).isEqualTo(LocalDate.parse("2026-12-14"));
        assertThat(series.closes()).extracting(StockPriceSource.DailyClose::date)
                .containsExactly(LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-14"));
        // Önceki kapanış: fiyat gününden (14.12) önceki son kapanış
        assertThat(MarketDataCollector.previousClose(series)).isEqualByComparingTo(new BigDecimal("288.5"));
    }

    @Test
    void yahooBilinmeyenSembolHataVerir() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://yahoo.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://yahoo.test/v8/finance/chart/YOKBOYLE.IS?range=1mo&interval=1d"))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> new YahooChartClient(builder.build(), 30).fetch("YOKBOYLE"))
                .isInstanceOf(RuntimeException.class);
    }
}
