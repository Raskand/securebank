package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.securebank.core.model.Account;
import com.securebank.market.MarketDataCollector;
import com.securebank.market.MarketDataStore;
import com.securebank.market.MarketProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Gün 9: sözleşme testi (backend tarafı). {@code contract/examples/*.json} önyüzün zod şemalarından da geçiyor
 * ({@code frontend/src/domain/contract.test.ts}). Burada gerçek API yanıtının örnekle AYNI ŞEKİLDE olduğu kontrol
 * edilir: aynı alan adları, aynı JSON tipleri (tutar string, tarih string, sayaç number). Değerler önemli değil.
 */
class ContractExamplesTest extends ApiTestSupport {

    @Autowired
    MarketDataStore marketStore;

    private static final Path EXAMPLES = Path.of("..", "contract", "examples");

    @Test
    void hesap() throws Exception {
        String iban = json(post("/api/accounts", "{\"currency\":\"TRY\"}"), "$.iban");
        assertSameShape("account.json", get("/api/accounts/" + iban).body(), false);
    }

    @Test
    void ozet() throws Exception {
        myAccount(TRY, "1.00");
        assertSameShape("account-summary.json", get("/api/accounts/summary").body(), false);
    }

    @Test
    void transferVeEkstre() throws Exception {
        Account from = myAccount(TRY, "500.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String body = """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"100.50","currency":"TRY"}}"""
                .formatted(from.getIban(), to.getIban());

        var transfer = post("/api/transfers", body, "Idempotency-Key", UUID.randomUUID().toString());
        assertSameShape("transfer.json", transfer.body(), false);

        var statement = get("/api/accounts/" + from.getIban() + "/statement?from=2000-01-01&to=2999-12-31");
        assertSameShape("statement.json", statement.body(), false);

        // Gün 12: limit ve aylık özet
        assertSameShape("limits.json", get("/api/accounts/" + from.getIban() + "/limits").body(), false);
        assertSameShape("monthly-summary.json",
                get("/api/accounts/" + from.getIban() + "/monthly-summary").body(), false);

        // Gün 11: sayfalı hareketler
        assertSameShape("transactions-page.json", get("/api/accounts/" + from.getIban() + "/transactions").body(),
                false);
    }

    /** ui-refactors-2: piyasa uçları (kaynaklar sahte, MarketApiTest ile aynı veri). */
    @Test
    void piyasalar() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Europe/Istanbul"));
        var props = new MarketProperties(false, null, null, 30, Duration.ZERO, Duration.ofSeconds(1),
                Duration.ofHours(3));
        new MarketDataCollector(MarketApiTest.ecb(today), MarketApiTest.twoStocks(today), marketStore, props,
                Clock.systemUTC()).collectAll();

        assertSameShape("markets-fx.json", get("/api/markets/fx").body(), false);
        assertSameShape("markets-stocks.json", get("/api/markets/stocks").body(), false);
    }

    @Test
    void problemDetail() throws Exception {
        Account from = myAccount(TRY, "1.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String tooMuch = """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"100.00","currency":"TRY"}}"""
                .formatted(from.getIban(), to.getIban());
        String zero = tooMuch.replace("100.00", "0");

        // ProblemDetail'e Spring ileride yeni standart alanlar ekleyebilir: fazlası serbest, örnektekiler zorunlu
        assertSameShape("problem-insufficient-balance.json",
                post("/api/transfers", tooMuch, "Idempotency-Key", UUID.randomUUID().toString()).body(), true);
        String overLimit = tooMuch.replace("100.00", "50000.01");
        Account rich = myAccount(TRY, "60000.00");
        assertSameShape("problem-daily-limit.json", post("/api/transfers",
                overLimit.replace(from.getIban(), rich.getIban()), "Idempotency-Key", UUID.randomUUID().toString())
                .body(), true);
        assertSameShape("problem-validation.json",
                post("/api/transfers", zero, "Idempotency-Key", UUID.randomUUID().toString()).body(), true);
    }

    private static void assertSameShape(String example, String actualJson, boolean allowExtraKeys) throws Exception {
        Object expected = JsonPath.parse(Files.readString(EXAMPLES.resolve(example))).json();
        Object actual = JsonPath.parse(actualJson).json();
        List<String> diffs = new ArrayList<>();
        compare("$", expected, actual, allowExtraKeys, diffs);
        assertThat(diffs).as("%s ile gerçek yanıt farklı:%n%s", example, actualJson).isEmpty();
    }

    private static void compare(String path, Object expected, Object actual, boolean allowExtra, List<String> diffs) {
        if (expected instanceof Map<?, ?> e && actual instanceof Map<?, ?> a) {
            for (Object key : e.keySet()) {
                if (!a.containsKey(key)) {
                    diffs.add(path + "." + key + ": yanıtta yok");
                } else {
                    compare(path + "." + key, e.get(key), a.get(key), allowExtra, diffs);
                }
            }
            if (!allowExtra) {
                a.keySet().stream().filter(k -> !e.containsKey(k))
                        .forEach(k -> diffs.add(path + "." + k + ": örnekte yok"));
            }
        } else if (expected instanceof List<?> e && actual instanceof List<?> a) {
            if (!e.isEmpty() && !a.isEmpty()) {
                compare(path + "[0]", e.getFirst(), a.getFirst(), allowExtra, diffs);
            }
        } else if (!typeOf(expected).equals(typeOf(actual))) {
            diffs.add(path + ": tip " + typeOf(expected) + " bekleniyordu, " + typeOf(actual) + " geldi");
        }
    }

    private static String typeOf(Object value) {
        return switch (value) {
            case null -> "null";
            case String s -> "string";
            case Number n -> "number";
            case Boolean b -> "boolean";
            case Map<?, ?> m -> "object";
            case List<?> l -> "array";
            default -> value.getClass().getSimpleName();
        };
    }
}
