package com.securebank.config;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Gün 12: günlük transfer limitleri, para birimi bazında ({@code application.yml}: {@code securebank.limits}).
 * Limit kodda sabit değil: ortam değişkeniyle değişir ({@code SECUREBANK_LIMITS_DAILYTRANSFER_TRY=100000}).
 * İleride müşteri bazında limit (DB'de) gelirse bu varsayılan olur.
 */
@ConfigurationProperties(prefix = "securebank.limits")
public record TransferLimitsProperties(Map<String, BigDecimal> dailyTransfer) {

    public TransferLimitsProperties {
        dailyTransfer = dailyTransfer == null ? Map.of()
                : dailyTransfer.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                        e -> e.getKey().toUpperCase(Locale.ROOT), Map.Entry::getValue));
    }

    public Optional<BigDecimal> dailyFor(String currencyCode) {
        return Optional.ofNullable(dailyTransfer.get(currencyCode.toUpperCase(Locale.ROOT)));
    }
}
