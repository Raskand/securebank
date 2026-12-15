package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.securebank.app.IbanGenerator;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.UserRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Gün 9: API testleri gerçek HTTP ile (RANDOM_PORT + JDK HttpClient): JSON'un tel üzerindeki hâli (string tutarlar,
 * application/problem+json, Location header) önyüzün gördüğü gibi sınanır. Her test kendi hesaplarını açar: veritabanı
 * (Gün 10'dan beri PostgreSQL) tüm testlerde paylaşılıyor, testler birbirine bağımlı olmasın.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class ApiTestSupport {

    protected static final Currency TRY = Currency.getInstance("TRY");
    protected static final Currency USD = Currency.getInstance("USD");

    @Value("${local.server.port}")
    int port;

    @Autowired
    protected AccountRepository accounts;
    @Autowired
    protected IbanGenerator ibans;
    @Autowired
    protected UserRepository users;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    private final HttpClient client = HttpClient.newHttpClient();

    /** Gün 13: her test kendi kullanıcısıyla giriş yapar; istekler onun token'ıyla gider. */
    protected User me;
    protected String token;
    protected static final String PASSWORD = "Test.Sifre.2026";

    @BeforeEach
    void login() throws Exception {
        String username = "t-" + UUID.randomUUID().toString().substring(0, 12);
        me = users.save(User.create(username, passwordEncoder.encode(PASSWORD), Role.CUSTOMER));
        var response = send(HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
                .build());
        assertThat(response.statusCode()).as("test kullanıcısı giriş yapamadı: %s", response.body()).isEqualTo(200);
        token = JsonPath.read(response.body(), "$.accessToken");
    }

    protected HttpResponse<String> get(String path) throws Exception {
        return send(HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token).GET().build());
    }

    /** Token'sız (kimliksiz) istek. */
    protected HttpResponse<String> getAnonymous(String path) throws Exception {
        return send(HttpRequest.newBuilder(uri(path)).GET().build());
    }

    protected HttpResponse<String> post(String path, String json, String... headers) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (headers.length > 0) {
            builder.headers(headers);
        }
        return send(builder.build());
    }

    /** Token'sız POST (kayıt, giriş). */
    protected HttpResponse<String> postAnonymous(String path, String json) throws Exception {
        return send(HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build());
    }

    protected HttpResponse<String> send(HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    protected URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    protected static <T> T json(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    /** Giriş yapmış test kullanıcısına ait, bakiyeli hesap. */
    protected Account myAccount(Currency currency, String balance) {
        return save(Account.open(ibans.next(), me, currency), balance);
    }

    /** Gün 10: sahip DB'de olmalı (FK). Kullanıcı adı UNIQUE: her çağrıda yeni ad. */
    protected Account someoneElsesAccount(Currency currency, String balance) {
        User other = users.save(User.create("baska-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x",
                Role.CUSTOMER));
        return save(Account.open(ibans.next(), other, currency), balance);
    }

    private Account save(Account account, String balance) {
        Money amount = Money.of(balance, account.getCurrency());
        if (amount.isPositive()) {
            account.deposit(amount);
        }
        return accounts.save(account);
    }
}
