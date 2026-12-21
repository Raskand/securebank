package com.securebank.gateway;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Gün 19: {@code /api/**} için JWT doğrulaması, rota filtrelerinden (RequestRateLimiter dahil) ÖNCE. Açık uçlar
 * bank-service'teki {@code SecurityConfig} ile aynı: kayıt, giriş, yenileme, çıkış (POST). Token geçerliyse istek
 * DOKUNULMADAN (Authorization başlığı dahil) bank-service'e gider; o da kendi doğrulamasını yapar (derinlemesine
 * savunma: gateway atlatılıp servise doğrudan gelinse bile korunur; compose'da bank-service dışarıya açık değil).
 */
@Component
class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    /** Doğrulanmış kullanıcı kimliği (exchange attribute): hız sınırı anahtarı buradan okunur. */
    static final String USER_ID = "securebank.userId";

    private static final Set<String> PUBLIC_POST = Set.of(
            "/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout");

    private final JwtVerifier jwt;

    JwtAuthenticationFilter(JwtVerifier jwt) {
        this.jwt = jwt;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().pathWithinApplication().value();
        if (!path.startsWith("/api/") || isPublic(request.getMethod(), path)) {
            return chain.filter(exchange);
        }
        Optional<String> user = bearer(request).flatMap(jwt::verify);
        if (user.isEmpty()) {
            return unauthorized(exchange.getResponse());
        }
        exchange.getAttributes().put(USER_ID, user.get());
        return chain.filter(exchange);
    }

    private static boolean isPublic(HttpMethod method, String path) {
        // CORS ön kontrolü token taşımaz; bank-service'in CORS ayarı cevaplar
        return HttpMethod.OPTIONS.equals(method) || (HttpMethod.POST.equals(method) && PUBLIC_POST.contains(path));
    }

    private static Optional<String> bearer(ServerHttpRequest request) {
        String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return Optional.empty();
        }
        String token = header.substring(7).strip();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }

    /** bank-service'in 401 gövdesiyle aynı ProblemDetail: önyüz iki kaynağı ayırt etmeden 401 → refresh akışına girer. */
    private static Mono<Void> unauthorized(ServerHttpResponse response) {
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        response.getHeaders().set(HttpHeaders.CONTENT_TYPE, "application/problem+json");
        byte[] body = """
                {"title":"Kimlik doğrulama gerekli","status":401,"detail":"Bu işlem için giriş yapmalısın.",\
                "code":"UNAUTHORIZED"}""".getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }

    /** Rota filtrelerinden önce (RequestRateLimiter'ın anahtar çözücüsü kullanıcıyı görsün). */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
