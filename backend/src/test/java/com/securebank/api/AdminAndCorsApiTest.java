package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import java.net.http.HttpRequest;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Gün 15: roller (@PreAuthorize) ve CORS. Yönetici kullanıcı test içinde açılır (kayıt ucu her zaman CUSTOMER verir:
 * kimse kendini ADMIN kaydedemez).
 */
class AdminAndCorsApiTest extends ApiTestSupport {

    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    private String adminToken() throws Exception {
        String username = "admin-" + UUID.randomUUID().toString().substring(0, 8);
        users.save(User.create(username, passwordEncoder.encode(PASSWORD), Role.ADMIN));
        var response = postAnonymous("/api/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat((String) json(response, "$.user.role")).isEqualTo("ADMIN");
        return JsonPath.read(response.body(), "$.accessToken");
    }

    private static final String REASON = "{\"reason\":\"Şüpheli işlem incelemesi\"}";

    private java.net.http.HttpResponse<String> postAs(String bearer, String path) throws Exception {
        return postAs(bearer, path, REASON);
    }

    private java.net.http.HttpResponse<String> postAs(String bearer, String path, String body) throws Exception {
        return send(HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + bearer)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    private java.net.http.HttpResponse<String> getAs(String bearer, String path) throws Exception {
        return send(HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + bearer).GET().build());
    }

    @Test
    void musteriYoneticiUcunu403Alir() throws Exception {
        Account account = myAccount(TRY, "100.00");

        var response = post("/api/admin/accounts/" + account.getIban() + "/freeze", REASON);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat((String) json(response, "$.code")).isEqualTo("FORBIDDEN");
        assertThat(accounts.findById(account.getIban()).orElseThrow().getStatus().name()).isEqualTo("ACTIVE");
    }

    @Test
    void kimliksiz401() throws Exception {
        var response = send(HttpRequest.newBuilder(uri("/api/admin/accounts/TR00/freeze"))
                .POST(HttpRequest.BodyPublishers.noBody()).build());
        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void yoneticiDondururDondurulanHesaptanTransfer423() throws Exception {
        Account mine = myAccount(TRY, "100.00");
        Account other = someoneElsesAccount(TRY, "0.00");
        String admin = adminToken();

        var frozen = postAs(admin, "/api/admin/accounts/" + mine.getIban() + "/freeze");

        assertThat(frozen.statusCode()).isEqualTo(200);
        assertThat((String) json(frozen, "$.status")).isEqualTo("FROZEN");
        var transfer = post("/api/transfers", """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"10.00","currency":"TRY"}}"""
                .formatted(mine.getIban(), other.getIban()), "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(transfer.statusCode()).isEqualTo(423);
        assertThat((String) json(transfer, "$.code")).isEqualTo("ACCOUNT_NOT_ACTIVE");

        var active = postAs(admin, "/api/admin/accounts/" + mine.getIban() + "/unfreeze");
        assertThat((String) json(active, "$.status")).isEqualTo("ACTIVE");
        // Gün 15 fix: yönetici işlemleri audit'te (işlemle aynı transaction'da), IBAN maskeli
        // Gün 18: gerekçe de denetimde
        assertThat(jdbc.queryForList("select action from audit_logs where detail = ? order by id", String.class,
                "account=" + mine.getId() + ", iban=" + com.securebank.core.model.IbanMask.mask(mine.getIban())
                        + ", reason=Şüpheli işlem incelemesi"))
                .containsExactly("ACCOUNT_FREEZE", "ACCOUNT_UNFREEZE");
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where detail = ?", Integer.class,
                mine.getIban())).isZero();
    }

    @Test
    void gerekcesizDondurma400VeHesapDegismez() throws Exception {
        Account mine = myAccount(TRY, "100.00");

        var response = postAs(adminToken(), "/api/admin/accounts/" + mine.getIban() + "/freeze", "{\"reason\":\" \"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(accounts.findById(mine.getIban()).orElseThrow().getStatus().name()).isEqualTo("ACTIVE");
    }

    @Test
    void bosluklaUzatilmisGerekce400() throws Exception {
        Account mine = myAccount(TRY, "100.00");

        var response = postAs(adminToken(), "/api/admin/accounts/" + mine.getIban() + "/freeze",
                "{\"reason\":\"a    \"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(accounts.findById(mine.getIban()).orElseThrow().getStatus().name()).isEqualTo("ACTIVE");
    }

    @Test
    void aramaDenetimeTerimsizYazilir() throws Exception {
        Account mine = myAccount(TRY, "100.00");
        String term = mine.getIban().substring(8, 20);

        getAs(adminToken(), "/api/admin/accounts?query=" + term);

        String detail = jdbc.queryForObject("select detail from audit_logs where action = 'ADMIN_ACCOUNT_SEARCH' "
                + "and detail like ? order by id desc limit 1", String.class, "%" + mine.getId() + "%");
        assertThat(detail).contains("queryLength=12", "results=1").doesNotContain(term);
    }

    @Test
    void gerekcedekiSatirSonuDenetimeTekSatirYazilir() throws Exception {
        Account mine = myAccount(TRY, "100.00");

        var response = postAs(adminToken(), "/api/admin/accounts/" + mine.getIban() + "/freeze",
                "{\"reason\":\"İnceleme\\nACCOUNT_UNFREEZE sahte\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForObject("select detail from audit_logs where detail like ? order by id desc limit 1",
                String.class, "account=" + mine.getId() + "%")).endsWith("reason=İnceleme ACCOUNT_UNFREEZE sahte");
    }

    @Test
    void yoneticiIbanVeyaKullaniciAdiylaArar() throws Exception {
        Account mine = myAccount(TRY, "100.00");
        String admin = adminToken();
        String ibanPart = mine.getIban().substring(10, 20);
        String spaced = ibanPart.substring(0, 4) + " " + ibanPart.substring(4);

        var byIban = getAs(admin, "/api/admin/accounts?query=" + spaced.replace(" ", "%20"));
        var byUser = getAs(admin, "/api/admin/accounts?query=" + me.getUsername().toUpperCase());

        assertThat(byIban.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<java.util.List<String>>read(byIban.body(), "$[*].iban")).contains(mine.getIban());
        assertThat(JsonPath.<java.util.List<String>>read(byUser.body(), "$[*].ownerUsername")).containsOnly(me.getUsername());
        // Bakiye arama sonucunda yok (veri minimizasyonu)
        assertThat(byUser.body()).doesNotContain("balance");
    }

    @Test
    void kisaVeyaJokerAramaHesapListelemez() throws Exception {
        myAccount(TRY, "100.00");
        String admin = adminToken();

        assertThat(getAs(admin, "/api/admin/accounts?query=TR").body()).isEqualTo("[]");
        // "%" LIKE joker karakteri değil, düz metin aranır
        assertThat(getAs(admin, "/api/admin/accounts?query=%25%25%25").body()).isEqualTo("[]");
        assertThat(getAs(admin, "/api/admin/accounts?query=___").body()).isEqualTo("[]");
    }

    @Test
    void musteriAramaUcunu403Alir() throws Exception {
        assertThat(get("/api/admin/accounts?query=abc").statusCode()).isEqualTo(403);
    }

    @Test
    void yoneticiOlmayanHesapta404() throws Exception {
        var response = postAs(adminToken(), "/api/admin/accounts/TR000000000000000000000000/freeze");
        assertThat(response.statusCode()).isEqualTo(404);
    }

    @Test
    void corsIzinliOriginOnKontroluGecer() throws Exception {
        var response = send(HttpRequest.newBuilder(uri("/api/auth/refresh"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "x-securebank-refresh")
                .build());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains("http://localhost:3000");
        assertThat(response.headers().firstValue("Access-Control-Allow-Credentials")).contains("true");
    }

    @Test
    void corsBaskaOriginReddedilir() throws Exception {
        var response = send(HttpRequest.newBuilder(uri("/api/auth/refresh"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", "https://kotu-site.example")
                .header("Access-Control-Request-Method", "POST")
                .build());

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }
}
