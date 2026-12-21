package com.securebank.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.api.ApiTestSupport;
import com.securebank.app.BankCalendar;
import com.securebank.core.model.Account;
import com.securebank.support.TestcontainersConfiguration;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * Gün 16: uçtan uca, Testcontainers'taki PostgreSQL + Redis ile; gerçek HTTP (RANDOM_PORT), gerçek güvenlik zinciri,
 * gerçek Flyway şeması. Hiçbir şey sahte değil: bu testin geçmesi "uygulama boş bir makinede kalkıp müşterinin ana
 * yolculuğunu yürütüyor" demek.
 *
 * <p>Diğer API testlerinden ({@code AccountApiTest} vb.) farkı: onlar CI'daki servis konteynerlerine ({@code DB_URL})
 * bağlanır, bu test kendi konteynerlerini açar; geliştiricinin makinesinde Docker dışında hiçbir şey gerekmez.
 * {@code @Import} farklı olduğu için Spring bu sınıfa ayrı bir uygulama bağlamı kurar.
 */
@Import(TestcontainersConfiguration.class)
class BankingEndToEndIT extends ApiTestSupport {

    private static final String STRONG = "Guclu.Sifre.2026";

    @Autowired
    BankCalendar calendar;

    @Test
    void kayitGirisHesapTransferEkstreVeCikis() throws Exception {
        // 1. Yeni müşteri kayıt olur, giriş yapar, TRY hesabı açar (bakiye 0)
        String username = "e2e-" + UUID.randomUUID().toString().substring(0, 8);
        assertThat(postAnonymous("/api/auth/register", credentials(username, STRONG)).statusCode()).isEqualTo(201);
        var login = postAnonymous("/api/auth/login", credentials(username, STRONG));
        assertThat(login.statusCode()).isEqualTo(200);
        String newcomer = json(login, "$.accessToken");

        var opened = as(newcomer, "POST", "/api/accounts", "{\"currency\":\"TRY\"}");
        assertThat(opened.statusCode()).isEqualTo(201);
        String newIban = json(opened, "$.iban");
        assertThat((String) json(opened, "$.balance.amount")).isEqualTo("0.00");

        // 2. Mevcut müşteri (ApiTestSupport'un girişli kullanıcısı) ona para gönderir; aynı anahtarla tekrar = aynı işlem
        Account sender = myAccount(TRY, "500.00");
        String key = UUID.randomUUID().toString();
        String body = """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"125.50","currency":"TRY"},"description":"kira"}"""
                .formatted(sender.getIban(), newIban);
        var transfer = post("/api/transfers", body, "Idempotency-Key", key);
        assertThat(transfer.statusCode()).isEqualTo(201);
        assertThat((String) json(transfer, "$.status")).isEqualTo("COMPLETED");
        var replay = post("/api/transfers", body, "Idempotency-Key", key);
        assertThat((String) json(replay, "$.id")).isEqualTo(json(transfer, "$.id"));
        assertThat((String) json(get("/api/accounts/" + sender.getIban()), "$.balance.amount")).isEqualTo("374.50");

        // 3. Alıcı bakiyeyi ve bugünün ekstresini görür (tek transfer: tekrar çift kayıt üretmedi)
        assertThat((String) json(as(newcomer, "GET", "/api/accounts/" + newIban, null), "$.balance.amount"))
                .isEqualTo("125.50");
        String today = calendar.today().toString();
        var statement = as(newcomer, "GET",
                "/api/accounts/" + newIban + "/statement?from=" + today + "&to=" + today, null);
        assertThat(statement.statusCode()).isEqualTo(200);
        assertThat((String) json(statement, "$.totalIncoming.amount")).isEqualTo("125.50");

        // 4. IDOR: başkasının hesabını göremez, ondan para çekemez (404: hesabın varlığı da sızmaz)
        assertThat(as(newcomer, "GET", "/api/accounts/" + sender.getIban(), null).statusCode()).isEqualTo(404);
        var theft = as(newcomer, "POST", "/api/transfers", """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"1.00","currency":"TRY"}}"""
                .formatted(sender.getIban(), newIban), "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(theft.statusCode()).isEqualTo(404);

        // 5. Çıkış: token süresi dolmadan geçersiz (Redis kara listesi)
        assertThat(as(newcomer, "POST", "/api/auth/logout", null).statusCode()).isEqualTo(204);
        assertThat(as(newcomer, "GET", "/api/accounts", null).statusCode()).isEqualTo(401);
    }

    @Test
    void tokensiz401MusteriAdminUcuna403() throws Exception {
        assertThat(getAnonymous("/api/accounts").statusCode()).isEqualTo(401);
        Account account = myAccount(TRY, "0");
        var response = post("/api/admin/accounts/" + account.getIban() + "/freeze", "{\"reason\":\"deneme gerekçe\"}");
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat((String) json(response, "$.code")).isEqualTo("FORBIDDEN");
    }

    @Test
    void kabaKuvvetAltinciDenemeDogruSifreyleBile423() throws Exception {
        String username = "bf-" + UUID.randomUUID().toString().substring(0, 8);
        assertThat(postAnonymous("/api/auth/register", credentials(username, STRONG)).statusCode()).isEqualTo(201);
        for (int i = 1; i <= 5; i++) {
            assertThat(postAnonymous("/api/auth/login", credentials(username, "Yanlis.Sifre.2026")).statusCode())
                    .as("%d. hatalı deneme", i).isEqualTo(401);
        }

        var sixth = postAnonymous("/api/auth/login", credentials(username, STRONG));

        assertThat(sixth.statusCode()).isEqualTo(423);
        assertThat((String) json(sixth, "$.code")).isEqualTo("LOGIN_LOCKED");
        assertThat(sixth.headers().firstValue("Retry-After")).isPresent();
    }

    private static String credentials(String username, String password) {
        return "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
    }

    /** Verilen token'la istek (ApiTestSupport'un yardımcıları kendi kullanıcısının token'ını kullanır). */
    private HttpResponse<String> as(String accessToken, String method, String path, String json, String... headers)
            throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + accessToken)
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json));
        if (json != null) {
            builder.header("Content-Type", "application/json");
        }
        if (headers.length > 0) {
            builder.headers(headers);
        }
        return send(builder.build());
    }
}
