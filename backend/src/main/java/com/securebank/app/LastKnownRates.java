package com.securebank.app;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Gün 19: her çifte ait SON BAŞARILI kur (devre kesicinin fallback'i). Redis'te {@code fx:last:USD-TRY}, ömür
 * {@code securebank.fx.fallback-max-age} (varsayılan 1 saat).
 *
 * <p><b>Neden ayrı, neden süreli?</b> 5 dakikalık önbellek ({@code fxRates}) sık sorulan kuru hızlandırır; bu kayıt ise
 * servis çökünce "son bilinen" kuru verir. Süresiz olsaydı günler önceki bir kurla para çevrilebilirdi; 1 saatten eski
 * kur yerine 503 dönmek daha doğru. Redis de erişilemezse fallback yok: 503.
 */
@Component
class LastKnownRates {

    private static final Logger log = LoggerFactory.getLogger(LastKnownRates.class);

    private final StringRedisTemplate redis;
    private final Duration maxAge;

    LastKnownRates(StringRedisTemplate redis, @Value("${securebank.fx.fallback-max-age:1h}") Duration maxAge) {
        this.redis = redis;
        this.maxAge = maxAge;
    }

    void remember(FxQuote quote) {
        try {
            redis.opsForValue().set(key(quote.from(), quote.to()),
                    quote.rate().toPlainString() + "|" + quote.rateDate() + "|" + quote.source(), maxAge);
        } catch (RuntimeException e) {
            log.warn("Son kur Redis'e yazılamadı: {}-{}", quote.from(), quote.to(), e);
        }
    }

    Optional<FxQuote> find(String from, String to) {
        try {
            String value = redis.opsForValue().get(key(from, to));
            if (value == null) {
                return Optional.empty();
            }
            String[] parts = value.split("\\|", 3);
            return Optional.of(new FxQuote(from, to, new BigDecimal(parts[0]), LocalDate.parse(parts[1]), parts[2],
                    true));
        } catch (RuntimeException e) {
            log.warn("Son kur okunamadı: {}-{}", from, to, e);
            return Optional.empty();
        }
    }

    static String key(String from, String to) {
        return "fx:last:" + from + "-" + to;
    }
}
