package com.securebank.config;

import com.securebank.app.FxRateService;
import java.time.Duration;
import java.util.Map;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;

/**
 * Gün 17: önbellek Redis'te. {@code @EnableCaching}, {@code @Cacheable} metotları için proxy'leri açar.
 *
 * <p>Neden Redis, neden bellek (ör. Caffeine) değil? Birden çok uygulama örneği aynı kuru görsün ve önbellek yeniden
 * başlatmada boşalmasın. Bedeli: her okuma bir ağ turu (yine de SOAP çağrısından çok ucuz).
 *
 * <p>Anahtar biçimi {@code fxRates::USD-TRY}, ömür 5 dk. {@code disableCachingNullValues}: null asla saklanmaz.
 * Değerler JDK serileştirmesiyle saklanıyor ({@link com.securebank.app.FxQuote} Serializable).
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig {

    static final Duration FX_TTL = Duration.ofMinutes(5);

    @Bean
    CacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig().disableCachingNullValues();
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaults.entryTtl(Duration.ofMinutes(1)))
                .withInitialCacheConfigurations(Map.of(FxRateService.CACHE, defaults.entryTtl(FX_TTL)))
                .build();
    }
}
