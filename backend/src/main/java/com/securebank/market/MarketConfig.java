package com.securebank.market;

import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;

/**
 * Piyasa verisi bağlantıları: kaynak istemcileri, toplayıcı, saatlik görev.
 *
 * <p><b>Neden {@code @Scheduled} burada, toplayıcıda değil?</b> Toplayıcı düz Java kalsın (testte Spring'siz kurulur);
 * zamanlama bir altyapı kararı. Cron {@code 0 5 * * * *}: her saatin 5. dakikası, İstanbul saatiyle (saat başına tam
 * denk gelmesin; birçok sistem :00'da istek atar).
 *
 * <p><b>{@code enabled=false}</b> (testler): bean'ler yine kurulur ama hiçbir şey dışarı istek atmaz. API DB'deki veriyi
 * okumaya devam eder.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(MarketProperties.class)
public class MarketConfig {

    private static final Logger log = LoggerFactory.getLogger(MarketConfig.class);

    /**
     * Tarayıcı benzeri User-Agent: Yahoo, varsayılan Java istemci kimliğine 429 döndürüyor. Kimliğimizi gizlemek değil,
     * engellenmemek için; asıl çözüm lisanslı bir sağlayıcı (bkz. {@link YahooChartClient}).
     */
    private static final String USER_AGENT = "Mozilla/5.0 (compatible; SecureBank/1.0; +https://github.com/Raskand)";

    @Bean
    FrankfurterClient frankfurterClient(MarketProperties properties) {
        return new FrankfurterClient(restClient(properties.fxUrl().toString(), properties.timeout()));
    }

    @Bean
    YahooChartClient yahooChartClient(MarketProperties properties) {
        return new YahooChartClient(restClient(properties.stocksUrl().toString(), properties.timeout()),
                properties.historyDays());
    }

    @Bean
    MarketDataCollector marketDataCollector(FrankfurterClient fx, YahooChartClient stocks, MarketDataStore store,
            MarketProperties properties, Clock clock) {
        return new MarketDataCollector(fx, stocks, store, properties, clock);
    }

    @Bean
    MarketSchedule marketSchedule(MarketDataCollector collector, MarketProperties properties) {
        return new MarketSchedule(collector, properties);
    }

    private static RestClient restClient(String baseUrl, Duration timeout) {
        var factory = new JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder()
                .connectTimeout(timeout).build());
        factory.setReadTimeout(timeout);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("User-Agent", USER_AGENT)
                .defaultHeader("Accept", "application/json")
                .build();
    }

    /** Saatlik görev ve açılıştaki ilk toplama. */
    static class MarketSchedule {

        private final MarketDataCollector collector;
        private final MarketProperties properties;

        MarketSchedule(MarketDataCollector collector, MarketProperties properties) {
            this.collector = collector;
            this.properties = properties;
        }

        @Scheduled(cron = "${securebank.market.cron:0 5 * * * *}", zone = "Europe/Istanbul")
        void hourly() {
            if (properties.enabled()) {
                collector.collectAll();
            }
        }

        /**
         * Açılışta bir kez, arka planda (sanal thread): ilk kurulumda tablo boş kalmasın, ama 100 hisse (~30 sn)
         * uygulamanın açılışını bekletmesin.
         */
        @EventListener(ApplicationReadyEvent.class)
        void onStartup() {
            if (!properties.enabled()) {
                log.info("Piyasa toplama kapalı (securebank.market.enabled=false)");
                return;
            }
            Thread.ofVirtual().name("market-initial-sync").start(collector::collectAll);
        }
    }
}
