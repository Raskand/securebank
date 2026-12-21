package com.securebank.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Gün 19: gateway uçtan uca: gerçek HTTP, gerçek Redis (CI'daki servis), bank-service yerine JDK'nın gömülü HTTP
 * sunucusu (gelen istekleri kaydeder).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"securebank.auth.jwt-secret=" + TestTokens.SECRET,
            // 10 istek hakkı aynı, ama dolum 10 dakikada bir istek: test ne kadar yavaş koşarsa koşsun 11. istek 429
            "TRANSFER_RATE_BURST=600", "TRANSFER_RATE_COST=60"})
class GatewayRoutingTest {

    private static final List<String> backendCalls = new CopyOnWriteArrayList<>();
    private static final List<String> forwardedAuth = new CopyOnWriteArrayList<>();
    private static final HttpServer backend = startBackend();

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private static HttpServer startBackend() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                backendCalls.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
                String auth = exchange.getRequestHeaders().getFirst("Authorization");
                forwardedAuth.add(auth == null ? "" : auth);
                exchange.getRequestBody().readAllBytes();
                byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void backendUrl(DynamicPropertyRegistry registry) {
        registry.add("BANK_SERVICE_URL", () -> "http://127.0.0.1:" + backend.getAddress().getPort());
    }

    @AfterAll
    static void stopBackend() {
        backend.stop(0);
    }

    @BeforeEach
    void clear() {
        backendCalls.clear();
        forwardedAuth.clear();
    }

    private HttpResponse<String> send(String method, String path, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, method.equals("GET") ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString("{}"))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void tokensizIstek401VeServiseUlasmaz() throws Exception {
        var response = send("GET", "/api/accounts", null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                v -> assertThat(v).startsWith("application/problem+json"));
        assertThat(response.headers().firstValue("WWW-Authenticate")).contains("Bearer");
        assertThat(response.body()).contains("\"code\":\"UNAUTHORIZED\"");
        assertThat(backendCalls).isEmpty();
    }

    @Test
    void sahteVeyaSuresiDolmusToken401() throws Exception {
        String expired = TestTokens.token("u", java.time.Instant.now().minusSeconds(5), "securebank",
                TestTokens.SECRET);

        assertThat(send("GET", "/api/accounts", "bozuk.token.degeri").statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/accounts", expired).statusCode()).isEqualTo(401);
        assertThat(backendCalls).isEmpty();
    }

    @Test
    void gecerliTokenlaIstekTokenIleBirlikteBankServiseGider() throws Exception {
        String token = TestTokens.valid("u-" + UUID.randomUUID());

        var response = send("GET", "/api/accounts", token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(backendCalls).containsExactly("GET /api/accounts");
        assertThat(forwardedAuth).containsExactly("Bearer " + token);
    }

    @Test
    void girisVeYenilemeTokenIstemez() throws Exception {
        assertThat(send("POST", "/api/auth/login", null).statusCode()).isEqualTo(200);
        assertThat(send("POST", "/api/auth/refresh", null).statusCode()).isEqualTo(200);
        assertThat(backendCalls).containsExactly("POST /api/auth/login", "POST /api/auth/refresh");
        // GET aynı yolda açık değil
        assertThat(send("GET", "/api/auth/me", null).statusCode()).isEqualTo(401);
    }

    @Test
    void kullaniciBasinaDakikadaOnTransferSonrasi429() throws Exception {
        String alice = TestTokens.valid("alice-" + UUID.randomUUID());
        String bob = TestTokens.valid("bob-" + UUID.randomUUID());

        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            statuses.add(send("POST", "/api/transfers", alice).statusCode());
        }

        assertThat(statuses.subList(0, 10)).containsOnly(200);
        assertThat(statuses.get(10)).isEqualTo(429);
        // Kova kullanıcıya özel: başka kullanıcı etkilenmez
        assertThat(send("POST", "/api/transfers", bob).statusCode()).isEqualTo(200);
        // Sınır sadece transfer oluşturmada: aynı kullanıcı okuma yapabilir
        assertThat(send("GET", "/api/transfers/123", alice).statusCode()).isEqualTo(200);
    }
}
