package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Gün 13: kayıt, giriş, brute-force kilidi, audit, kullanıcı varlığı sızmaması. Gerçek HTTP + PostgreSQL + Redis.
 * (Üst sınıf her test için ayrıca bir kullanıcıyla giriş yapıyor; buradaki testler kendi kullanıcılarını açar.)
 */
class AuthApiTest extends ApiTestSupport {

    private static final String STRONG = "Guclu.Sifre.2026";

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    com.securebank.security.RefreshTokenService refreshTokens;
    @Autowired
    com.securebank.security.JwtService jwtService;

    private static String newName() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private HttpResponse<String> register(String username, String password) throws Exception {
        return postAnonymous("/api/auth/register",
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
    }

    private HttpResponse<String> login(String username, String password) throws Exception {
        return postAnonymous("/api/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
    }

    @Test
    void kayit201BcryptVeSifreOzetiYanittaYok() throws Exception {
        String username = newName();

        var response = register(username, STRONG);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat((String) json(response, "$.role")).isEqualTo("CUSTOMER");
        assertThat(response.body()).doesNotContain("password", "$2");
        String hash = jdbc.queryForObject("select password_hash from users where username = ?", String.class,
                username);
        assertThat(hash).startsWith("{bcrypt}$2").doesNotContain(STRONG);
    }

    @Test
    void zayifSifre400IhlallerAlanda() throws Exception {
        var response = register(newName(), "kisa");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat((String) json(response, "$.code")).isEqualTo("WEAK_PASSWORD");
        List<String> violations = json(response, "$.errors.password");
        assertThat(violations).contains("En az 10 karakter", "En az bir büyük harf", "En az bir rakam");
    }

    @Test
    void sifreKullaniciAdiniIceremez() throws Exception {
        String username = newName();
        List<String> violations = json(register(username, "X." + username + ".9Aa"), "$.errors.password");
        assertThat(violations).containsExactly("Kullanıcı adını içermemeli");
    }

    @Test
    void ayniKullaniciAdi409VeBuyukKucukHarfDuyarsiz() throws Exception {
        String username = newName();
        register(username, STRONG);

        var again = register(username.toUpperCase(), STRONG);

        assertThat(again.statusCode()).isEqualTo(409);
        assertThat((String) json(again, "$.code")).isEqualTo("USERNAME_TAKEN");
    }

    @Test
    void girisTokenVerirMeVeLogout() throws Exception {
        String username = newName();
        register(username, STRONG);

        var response = login(username, STRONG);

        assertThat(response.statusCode()).isEqualTo(200);
        String accessToken = json(response, "$.accessToken");
        assertThat((Integer) json(response, "$.expiresIn")).isEqualTo(900); // Gün 15: JWT, 15 dk
        var me = send(HttpRequest.newBuilder(uri("/api/auth/me"))
                .header("Authorization", "Bearer " + accessToken).GET().build());
        assertThat((String) json(me, "$.username")).isEqualTo(username);

        var logout = send(HttpRequest.newBuilder(uri("/api/auth/logout"))
                .header("Authorization", "Bearer " + accessToken)
                .POST(HttpRequest.BodyPublishers.noBody()).build());
        assertThat(logout.statusCode()).isEqualTo(204);
        // Gün 15: JWT'nin jti'si kara listede: süresi dolmadan ANINDA geçersiz
        var after = send(HttpRequest.newBuilder(uri("/api/auth/me"))
                .header("Authorization", "Bearer " + accessToken).GET().build());
        assertThat(after.statusCode()).isEqualTo(401);
    }

    /** Kullanıcı yok ile şifre yanlış AYNI yanıtı alır (durum, kod, mesaj): kullanıcı adları taranamaz. */
    @Test
    void hataMesajiKullaniciVarliginiSizdirmaz() throws Exception {
        String username = newName();
        register(username, STRONG);

        var wrongPassword = login(username, "Yanlis.Sifre.2026");
        var noSuchUser = login(newName(), "Yanlis.Sifre.2026");

        assertThat(wrongPassword.statusCode()).isEqualTo(401);
        assertThat(noSuchUser.statusCode()).isEqualTo(401);
        assertThat(wrongPassword.body()).isEqualTo(noSuchUser.body());
    }

    /** 5 hatalı deneme → 6. deneme (doğru şifreyle bile) 423 + Retry-After; kilit Redis'te. */
    @Test
    void besHatadanSonra423DogruSifreyleBile() throws Exception {
        String username = newName();
        register(username, STRONG);
        for (int i = 1; i <= 5; i++) {
            assertThat(login(username, "Yanlis.Sifre." + i).statusCode()).as("deneme %d", i).isEqualTo(401);
        }

        var locked = login(username, STRONG);

        assertThat(locked.statusCode()).isEqualTo(423);
        assertThat((String) json(locked, "$.code")).isEqualTo("LOGIN_LOCKED");
        Integer retryAfter = json(locked, "$.retryAfterSeconds");
        assertThat(retryAfter).isBetween(1, 900);
        assertThat(locked.headers().firstValue("Retry-After")).hasValue(String.valueOf(retryAfter));
    }

    @Test
    void basariliGirisSayaciSifirlar() throws Exception {
        String username = newName();
        register(username, STRONG);
        for (int i = 1; i <= 4; i++) {
            login(username, "Yanlis.Sifre." + i);
        }
        assertThat(login(username, STRONG).statusCode()).isEqualTo(200); // 5. deneme doğru: sayaç sıfır

        for (int i = 1; i <= 4; i++) {
            assertThat(login(username, "Yanlis.Sifre." + i).statusCode()).isEqualTo(401);
        }
        assertThat(login(username, STRONG).statusCode()).isEqualTo(200); // hâlâ kilitli değil
    }

    /** Olmayan kullanıcı adı da kilitlenir: kilit davranışı da varlığı sızdırmaz. */
    @Test
    void olmayanKullaniciDaKilitlenir() throws Exception {
        String ghost = newName();
        for (int i = 0; i < 5; i++) {
            login(ghost, "Yanlis.Sifre.2026");
        }
        assertThat(login(ghost, "Yanlis.Sifre.2026").statusCode()).isEqualTo(423);
    }

    @Test
    void herGirisDenemesiAuditteSifreYok() throws Exception {
        String username = newName();
        register(username, STRONG);
        login(username, "Yanlis.Sifre.2026");
        login(username, STRONG);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "select action, detail from audit_logs where principal = ? order by id", username);
        assertThat(rows).extracting(r -> r.get("action"))
                .containsExactly("REGISTER", "LOGIN_FAILURE", "LOGIN_SUCCESS");
        assertThat(rows.toString()).doesNotContain(STRONG, "Yanlis.Sifre.2026");
    }

    /**
     * Gün 20 (Gün 19 denetimi, Sorun 2): gateway arkasında denetime yazılan IP istemcinin IP'si (X-Forwarded-For), iç
     * ağdaki proxy'nin değil. Test isteği 127.0.0.1'den geliyor: Tomcat bunu güvenilen proxy sayıyor.
     */
    @Test
    void gatewayArkasindaDenetimeIstemciIpsiYazilir() throws Exception {
        String username = newName();
        register(username, STRONG);

        var response = send(HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", "203.0.113.7")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"username\":\"%s\",\"password\":\"Yanlis.Sifre.2026\"}".formatted(username)))
                .build());

        assertThat(response.statusCode()).isEqualTo(401);
        String detail = jdbc.queryForObject(
                "select detail from audit_logs where principal = ? and action = 'LOGIN_FAILURE'", String.class, username);
        assertThat(detail).startsWith("ip=203.0.113.7");
    }

    @Test
    void baskaKullanicininHesabiGorulmez() throws Exception {
        // Gün 13: sahiplik kontrolü artık gerçek kullanıcıyla (Gün 9'dan beri kural yerindeydi)
        var other = someoneElsesAccount(TRY, "10.00");
        assertThat(get("/api/accounts/" + other.getIban()).statusCode()).isEqualTo(404);
    }

    /**
     * Gün 13 fix: hak BCrypt'ten ÖNCE atomik ayrılıyor. Aynı kullanıcıya 20 PARALEL hatalı giriş: en fazla 5 tanesi
     * şifre kontrolüne ulaşır (401), gerisi 423. İlk sürümde (önce oku, sonra BCrypt, sonra artır) hepsi 401 alabilirdi.
     */
    @Test
    void paralelDenemelerSinirAsamaz() throws Exception {
        String username = newName();
        register(username, STRONG);
        Callable<Integer> wrong = () -> login(username, "Yanlis.Sifre.2026").statusCode();

        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (var f : pool.invokeAll(Collections.nCopies(20, wrong))) {
                statuses.add(f.get());
            }
        }

        // Gün 14 (Gün 13 fix denetimi): sayaç atomik, sonuç TAM 5. "≤ 5" hakkın fazla harcanmasını (ör. 3) yakalamazdı
        assertThat(statuses.stream().filter(s -> s == 401).count()).isEqualTo(5);
        assertThat(statuses).containsOnly(401, 423);
    }

    /**
     * Gün 14 (Gün 13 fix denetimi): 5. hatada kilit TAM 15 dk'ya yenilenir. Sayacın TTL'ini 4. hatadan sonra 60 sn'ye
     * çekip 5. hatanın onu yeniden ~900'e taşıdığını doğrularız; yenileme silinse TTL 60 civarında kalırdı.
     */
    @Test
    void besinciHatadaKilitSuresiYenilenir() throws Exception {
        String username = newName();
        register(username, STRONG);
        for (int i = 0; i < 4; i++) {
            login(username, "Yanlis.Sifre.2026");
        }
        String key = "login:fail:" + username;
        redis.expire(key, Duration.ofSeconds(60));

        login(username, "Yanlis.Sifre.2026"); // 5. hata

        assertThat(redis.getExpire(key)).isBetween(890L, 900L);
        var locked = login(username, STRONG);
        assertThat(locked.statusCode()).isEqualTo(423);
        assertThat(Long.parseLong(locked.headers().firstValue("Retry-After").orElseThrow())).isGreaterThan(800);
    }

    /** Gün 14 (Gün 13 denetimi): aynı adla EŞZAMANLI iki kayıt: biri 201, diğeri 409 (DB UNIQUE kısıtı son savunma). */
    @Test
    void ayniAdlaEszamanliKayitBiriKazanir() throws Exception {
        String username = newName();
        Callable<Integer> attempt = () -> register(username, STRONG).statusCode();

        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var f : pool.invokeAll(Collections.nCopies(8, attempt))) {
                statuses.add(f.get());
            }
        }

        assertThat(statuses).containsOnly(201, 409);
        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(1);
        Integer rows = jdbc.queryForObject("select count(*) from users where username = ?", Integer.class, username);
        assertThat(rows).isEqualTo(1);
    }

    // ---- Gün 15: JWT + refresh cookie ----

    private static String refreshCookie(HttpResponse<String> response) {
        String header = response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("sb_refresh=")).findFirst().orElseThrow();
        return header.substring("sb_refresh=".length(), header.indexOf(';'));
    }

    private HttpResponse<String> refresh(String cookieValue, boolean withHeader) throws Exception {
        var builder = HttpRequest.newBuilder(uri("/api/auth/refresh")).POST(HttpRequest.BodyPublishers.noBody());
        if (cookieValue != null) {
            builder.header("Cookie", "sb_refresh=" + cookieValue);
        }
        if (withHeader) {
            builder.header("X-SecureBank-Refresh", "1");
        }
        return send(builder.build());
    }

    @Test
    void girisJwtVeHttpOnlyRefreshCookieVerir() throws Exception {
        String username = newName();
        register(username, STRONG);

        var response = login(username, STRONG);

        String accessToken = json(response, "$.accessToken");
        assertThat(accessToken.split("\\.")).hasSize(3); // header.payload.signature
        String cookie = response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("sb_refresh=")).findFirst().orElseThrow();
        assertThat(cookie).contains("HttpOnly", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800");
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(v -> assertThat(v)
                .contains("no-store"));
        assertThat(response.body()).doesNotContain(refreshCookie(response)); // refresh gövdede yok
    }

    @Test
    void refreshYeniCiftVerirEskiRefreshTekKullanimlik() throws Exception {
        String username = newName();
        register(username, STRONG);
        String first = refreshCookie(login(username, STRONG));

        var refreshed = refresh(first, true);

        assertThat(refreshed.statusCode()).isEqualTo(200);
        String newAccess = json(refreshed, "$.accessToken");
        var me = send(HttpRequest.newBuilder(uri("/api/auth/me"))
                .header("Authorization", "Bearer " + newAccess).GET().build());
        assertThat((String) json(me, "$.username")).isEqualTo(username);
        String second = refreshCookie(refreshed);
        assertThat(second).isNotEqualTo(first);
        // Rotasyon: eski refresh token tekrar kullanılamaz (çalınmış token'ın tekrarı da böyle reddedilir)
        var reused = refresh(first, true);
        assertThat(reused.statusCode()).isEqualTo(401);
        assertThat((String) json(reused, "$.code")).isEqualTo("REFRESH_INVALID");
        assertThat(reused.headers().allValues("Set-Cookie")).anyMatch(c -> c.startsWith("sb_refresh=;")
                && c.contains("Max-Age=0"));
        assertThat(refresh(second, true).statusCode()).isEqualTo(200);
    }

    @Test
    void refreshOzelBasliksizReddedilir() throws Exception {
        String username = newName();
        register(username, STRONG);
        String cookie = refreshCookie(login(username, STRONG));

        // CSRF savunması: başka bir sitenin formu cookie'yi gönderse bile özel başlığı ekleyemez
        assertThat(refresh(cookie, false).statusCode()).isEqualTo(400);
        assertThat(refresh(null, true).statusCode()).isEqualTo(401);
    }

    @Test
    void logoutAccessVeRefreshIkisiniDeIptalEder() throws Exception {
        String username = newName();
        register(username, STRONG);
        var login = login(username, STRONG);
        String access = json(login, "$.accessToken");
        String cookie = refreshCookie(login);

        var logout = send(HttpRequest.newBuilder(uri("/api/auth/logout"))
                .header("Authorization", "Bearer " + access)
                .header("Cookie", "sb_refresh=" + cookie)
                .POST(HttpRequest.BodyPublishers.noBody()).build());

        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(logout.headers().allValues("Set-Cookie")).anyMatch(c -> c.contains("Max-Age=0"));
        // Gün 15 fix: kara liste anahtarı token'ın KALAN ömrü kadar yaşar (≤ 15 dk), sonsuza dek değil
        String jti = com.jayway.jsonpath.JsonPath.read(new String(java.util.Base64.getUrlDecoder()
                .decode(access.split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8), "$.jti");
        assertThat(redis.getExpire("auth:revoked:" + jti)).isBetween(800L, 900L);
        assertThat(send(HttpRequest.newBuilder(uri("/api/auth/me"))
                .header("Authorization", "Bearer " + access).GET().build()).statusCode()).isEqualTo(401);
        assertThat(refresh(cookie, true).statusCode()).isEqualTo(401);
    }

    /**
     * Gün 15 fix-2: aynı tarayıcının iki sekmesi aynı refresh cookie'sini (aynı oturumu, sid) paylaşır. A sekmesinde
     * çıkış B sekmesinin access token'ını da ANINDA geçersiz kılar; önceden B 15 dk'ya kadar açık kalıyordu.
     */
    @Test
    void cikisAyniOturumunDigerSekmesiniDeKapatir() throws Exception {
        String username = newName();
        register(username, STRONG);
        var tabA = login(username, STRONG);
        String accessA = json(tabA, "$.accessToken");
        // B sekmesi açılınca kendi access token'ını refresh ile alır (cookie ortak; rotasyon)
        var tabB = refresh(refreshCookie(tabA), true);
        String accessB = json(tabB, "$.accessToken");
        String cookieNow = refreshCookie(tabB);

        var logout = send(HttpRequest.newBuilder(uri("/api/auth/logout"))
                .header("Authorization", "Bearer " + accessA)
                .header("Cookie", "sb_refresh=" + cookieNow)
                .POST(HttpRequest.BodyPublishers.noBody()).build());

        assertThat(logout.statusCode()).isEqualTo(204);
        var meB = send(HttpRequest.newBuilder(uri("/api/auth/me"))
                .header("Authorization", "Bearer " + accessB).GET().build());
        assertThat(meB.statusCode()).isEqualTo(401);
    }

    /**
     * Gün 15 fix-3 (denetim, Sorun 1): çıkış, aynı oturumdan (sid) kalan BAŞKA bir refresh token'ı da bitirir. Senaryo:
     * saldırgan kurbanın refresh token'ını önce kullandı (zincir onda); kurban eski cookie ve geçerli access token'la
     * çıkış yapıyor. Önceden: sid iptali 15 dk yaşıyor ve refresh ona bakmıyordu, saldırganın token'ı 200 alırdı.
     */
    @Test
    void cikisSonrasiAyniOturumunCalinmisRefreshTokeniDa401() throws Exception {
        String username = newName();
        register(username, STRONG);
        var victim = login(username, STRONG);
        String victimAccess = json(victim, "$.accessToken");
        String victimCookie = refreshCookie(victim);
        var attacker = refresh(victimCookie, true); // çalınan token önce kullanıldı; kurbanın cookie'si artık tüketilmiş
        assertThat(attacker.statusCode()).isEqualTo(200);
        String attackerCookie = refreshCookie(attacker);

        var logout = send(HttpRequest.newBuilder(uri("/api/auth/logout"))
                .header("Authorization", "Bearer " + victimAccess)
                .header("Cookie", "sb_refresh=" + victimCookie)
                .POST(HttpRequest.BodyPublishers.noBody()).build());
        assertThat(logout.statusCode()).isEqualTo(204);

        // Gün 16 (fix-3 denetimi, Sorun 3): iptal REFRESH ömrü kadar yaşar; accessTtl'e geri dönülürse bu kırılır
        String sid = jwtService.verify(victimAccess).orElseThrow().sid();
        Long ttlSeconds = redis.getExpire("auth:revoked-sid:" + sid);
        assertThat(ttlSeconds).isNotNull().isGreaterThan(Duration.ofDays(6).toSeconds())
                .isLessThanOrEqualTo(Duration.ofDays(7).toSeconds());

        var reuse = refresh(attackerCookie, true);
        assertThat(reuse.statusCode()).isEqualTo(401);
        assertThat((String) json(reuse, "$.code")).isEqualTo("REFRESH_INVALID");
        // Tüketilen token geri konmadı: ikinci deneme de 401
        assertThat(refresh(attackerCookie, true).statusCode()).isEqualTo(401);
    }

    /** Gün 15 fix-2: access token'ı süresi dolmuş/olmayan çıkış da oturumu (refresh'teki sid) iptal eder. */
    @Test
    void accessTokensizCikisDaOturumuKapatir() throws Exception {
        String username = newName();
        register(username, STRONG);
        var login = login(username, STRONG);
        String access = json(login, "$.accessToken");

        var logout = send(HttpRequest.newBuilder(uri("/api/auth/logout"))
                .header("Cookie", "sb_refresh=" + refreshCookie(login))
                .POST(HttpRequest.BodyPublishers.noBody()).build());

        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(send(HttpRequest.newBuilder(uri("/api/auth/me"))
                .header("Authorization", "Bearer " + access).GET().build()).statusCode()).isEqualTo(401);
    }

    /** Gün 15 fix-2: gerçek Redis'te tüket → geri koy; kalan ömür korunur (7 gün değil, ne kaldıysa). */
    @Test
    void refreshGeriKonunceKalanOmurKorunur() {
        String token = refreshTokens.issue(java.util.UUID.randomUUID(), "sid-test");
        redis.expire(refreshKey(token), Duration.ofHours(2));

        var consumed = refreshTokens.consume(token).orElseThrow();
        assertThat(refreshTokens.consume(token)).isEmpty(); // tek kullanımlık
        refreshTokens.restore(consumed);

        assertThat(consumed.sid()).isEqualTo("sid-test");
        assertThat(redis.getExpire(refreshKey(token))).isBetween(7100L, 7200L);
        assertThat(refreshTokens.consume(token)).isPresent();
    }

    private static String refreshKey(String token) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "auth:refresh:" + java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void bozukTokenZinciriBozmazAcikUcCalisir() throws Exception {
        // Geçersiz Bearer ile açık uç (login) yine çalışır; korumalı uç 401 ProblemDetail
        String username = newName();
        register(username, STRONG);
        var login = send(HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer bozuk.token.degeri")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, STRONG)))
                .build());
        assertThat(login.statusCode()).isEqualTo(200);
        var me = send(HttpRequest.newBuilder(uri("/api/auth/me"))
                .header("Authorization", "Bearer bozuk.token.degeri").GET().build());
        assertThat(me.statusCode()).isEqualTo(401);
        assertThat((String) json(me, "$.code")).isEqualTo("UNAUTHORIZED");
    }

    /** Gün 13 fix: 64 karakterden kısa ama 72 bayttan uzun şifre (Türkçe harfler 2 bayt) 500 değil 400. */
    @Test
    void yetmisIkiBaytiAsanSifre400() throws Exception {
        String longTurkish = "Ş" + "ş".repeat(40) + ".1a"; // 44 karakter, 85 bayt
        var response = register(newName(), longTurkish);

        assertThat(response.statusCode()).isEqualTo(400);
        List<String> violations = json(response, "$.errors.password");
        assertThat(violations).containsExactly("En fazla 72 bayt (Türkçe harfler 2 bayt sayılır)");
    }

    @Test
    void kilitliDenemeAuditte() throws Exception {
        String username = newName();
        for (int i = 0; i < 6; i++) {
            login(username, "Yanlis.Sifre.2026");
        }
        List<String> actions = jdbc.queryForList("select action from audit_logs where principal = ? order by id",
                String.class, username);
        assertThat(actions).endsWith("LOGIN_LOCKED");
        assertThat(actions).filteredOn("LOGIN_FAILURE"::equals).hasSize(5);
    }
}
