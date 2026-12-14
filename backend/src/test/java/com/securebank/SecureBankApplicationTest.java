package com.securebank;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.core.service.AccountTransferService;
import com.securebank.app.TransferExecutor;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * Gün 8: uygulama gerçek PostgreSQL ve Redis ile ayağa kalkıyor mu?
 *
 * <p>CI'da PostgreSQL ve Redis GitHub Actions "service container" olarak çalışır (ci.yml); yerelde
 * {@code docker compose up -d}. RANDOM_PORT: gerçek Tomcat rastgele boş bir portta açılır, istek gerçek HTTP ile gider.
 *
 * <p>Port, {@code local.server.port} özelliğinden okunuyor: Boot sürümleri arasında paketi değişen test
 * yardımcılarına ({@code TestRestTemplate}, {@code @LocalServerPort}) bağımlılık yok, JDK'nın {@link HttpClient}'ı yeter.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecureBankApplicationTest {

    @Value("${local.server.port}")
    int port;

    @Autowired
    ApplicationContext context;

    private HttpResponse<String> get(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    @Test
    void healthUp() throws Exception {
        var response = get("/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void healthDetaylariDisariyaKapali() throws Exception {
        // show-details: never → DB/Redis bileşenleri (sürüm, host) yanıtta görünmez
        assertThat(get("/actuator/health").body()).doesNotContain("components");
    }

    @Test
    void hassasActuatorUcNoktalariAcikDegil() throws Exception {
        // Sadece health ve info dışarıda; env (ortam değişkenleri, şifreler) açık olmamalı.
        // Gün 13'ten beri kimliksiz istek güvenlik zincirinde 401 alır (404'e kadar gelmez); ikisi de "erişilemez".
        assertThat(get("/actuator/env").statusCode()).isIn(401, 404);
    }

    /** Gün 13: geçici permitAll kalktı. Token'sız istek 401 ProblemDetail (WWW-Authenticate: Bearer). */
    @Test
    void korumaliUcNoktaTokensiz401() throws Exception {
        var response = get("/api/accounts");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                ct -> assertThat(ct).startsWith("application/problem+json"));
        assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
        assertThat(response.body()).contains("\"code\":\"UNAUTHORIZED\"");
    }

    @Test
    void sahteTokenda401() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/accounts"))
                .header("Authorization", "Bearer uydurma-token").GET().build();
        try (var client = HttpClient.newHttpClient()) {
            assertThat(client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        }
    }

    @Test
    void cekirdekServislerBeanOlarakBagli() {
        // 1. haftanın framework'süz sınıfları CoreConfig ile container'da
        assertThat(context.getBean(AccountTransferService.class)).isNotNull();
        assertThat(context.getBean(TransferExecutor.class)).isNotNull();
    }
}
