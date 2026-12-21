package com.securebank.gateway;

import java.net.InetSocketAddress;
import java.util.Optional;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/**
 * Gün 19: hız sınırının anahtarı. Doğrulanmış kullanıcı ({@code sub}, JWT filtresi koydu): her kullanıcının kendi
 * kovası; aynı NAT arkasındaki kullanıcılar birbirini kısıtlamaz, IP değiştiren saldırgan sınırı aşamaz. Kimlik yoksa
 * (olmamalı: transfer ucu açık değil) istemci IP'si.
 */
@Configuration(proxyBeanMethods = false)
class RateLimitConfig {

    @Bean
    KeyResolver userKeyResolver() {
        return exchange -> {
            String user = exchange.getAttribute(JwtAuthenticationFilter.USER_ID);
            if (user != null) {
                return Mono.just("user:" + user);
            }
            String ip = Optional.ofNullable(exchange.getRequest().getRemoteAddress())
                    .map(InetSocketAddress::getHostString).orElse("unknown");
            return Mono.just("ip:" + ip);
        };
    }
}
