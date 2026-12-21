package com.securebank.config;

import com.securebank.app.FxRateUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Gün 19: kur servisi çağrısının devre kesicisi (Resilience4j). Durumlar:
 * <ul>
 *   <li><b>CLOSED</b>: çağrılar geçer; son {@code window} çağrının hata oranı izlenir.</li>
 *   <li><b>OPEN</b>: hata oranı eşiği aştı; {@code openFor} boyunca servis HİÇ çağrılmaz (çökmüş servise yük
 *       bindirilmez, kullanıcı 5 sn zaman aşımı beklemez), doğrudan fallback.</li>
 *   <li><b>HALF_OPEN</b>: süre doldu; birkaç deneme çağrısı geçer. Başarılıysa CLOSED, değilse yine OPEN.</li>
 * </ul>
 * Hata sayılan: bağlantı hatası, zaman aşımı, 5xx ({@link FxRateUnavailableException#isTechnical()}). "Bu çiftin kuru
 * yok" (SOAP Fault) iş sonucudur, sayılmaz: yoksa geçersiz çift isteyen biri devreyi herkes için açabilirdi.
 *
 * <p>Spring Boot otomatik yapılandırması yerine çekirdek kütüphane: ayarlar ve durum geçişleri burada açıkça görünür.
 */
@Configuration(proxyBeanMethods = false)
public class FxCircuitBreakerConfig {

    private static final Logger log = LoggerFactory.getLogger(FxCircuitBreakerConfig.class);

    @Bean
    CircuitBreaker fxCircuitBreaker(
            @Value("${securebank.fx.circuit-breaker.window:10}") int window,
            @Value("${securebank.fx.circuit-breaker.minimum-calls:5}") int minimumCalls,
            @Value("${securebank.fx.circuit-breaker.failure-rate:50}") float failureRate,
            @Value("${securebank.fx.circuit-breaker.open-for:30s}") Duration openFor,
            @Value("${securebank.fx.circuit-breaker.half-open-calls:2}") int halfOpenCalls) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(window)
                .minimumNumberOfCalls(minimumCalls)
                .failureRateThreshold(failureRate)
                .waitDurationInOpenState(openFor)
                .permittedNumberOfCallsInHalfOpenState(halfOpenCalls)
                .slowCallDurationThreshold(Duration.ofSeconds(3))
                .slowCallRateThreshold(100)
                .recordException(e -> !(e instanceof FxRateUnavailableException fx) || fx.isTechnical())
                .build();
        CircuitBreaker breaker = CircuitBreaker.of("fxRates", config);
        breaker.getEventPublisher().onStateTransition(event ->
                log.warn("Kur servisi devre kesicisi: {}", event.getStateTransition()));
        return breaker;
    }
}
