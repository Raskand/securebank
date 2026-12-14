package com.securebank.api;

import com.jayway.jsonpath.JsonPath;
import com.securebank.app.CurrentUserProvider;
import com.securebank.app.IbanGenerator;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Currency;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Gün 9: API testleri gerçek HTTP ile (RANDOM_PORT + JDK HttpClient): JSON'un tel üzerindeki hâli (string tutarlar,
 * application/problem+json, Location header) önyüzün gördüğü gibi sınanır. Her test kendi hesaplarını açar: bellek
 * içi depolar tüm testlerde paylaşılıyor, testler birbirine bağımlı olmasın.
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
    protected CurrentUserProvider currentUser;

    private final HttpClient client = HttpClient.newHttpClient();

    protected HttpResponse<String> get(String path) throws Exception {
        return send(HttpRequest.newBuilder(uri(path)).GET().build());
    }

    protected HttpResponse<String> post(String path, String json, String... headers) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (headers.length > 0) {
            builder.headers(headers);
        }
        return send(builder.build());
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    protected static <T> T json(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    /** Oturumdaki (demo) kullanıcıya ait, bakiyeli hesap. */
    protected Account myAccount(Currency currency, String balance) {
        return save(Account.open(ibans.next(), currentUser.currentUser(), currency), balance);
    }

    protected Account someoneElsesAccount(Currency currency, String balance) {
        return save(Account.open(ibans.next(), User.create("baska", "{noop}x", Role.CUSTOMER), currency), balance);
    }

    private Account save(Account account, String balance) {
        Money amount = Money.of(balance, account.getCurrency());
        if (amount.isPositive()) {
            account.deposit(amount);
        }
        return accounts.save(account);
    }
}
