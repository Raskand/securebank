package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.core.model.Account;
import com.securebank.support.FxTestRates;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;

/** Gün 17: kendi hesaplarım arasında döviz transferi, kur SOAP servisinden. */
class FxTransferApiTest extends ApiTestSupport {

    private static final Currency EUR = Currency.getInstance("EUR");

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    CacheManager caches;

    @BeforeEach
    void rates() {
        FxTestRates.seed(jdbc, caches);
    }

    private String transfer(Account from, Account to, String amount, String currency) throws Exception {
        return """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"%s","currency":"%s"}}"""
                .formatted(from.getIban(), to.getIban(), amount, currency);
    }

    private String balance(Account account) throws Exception {
        return json(get("/api/accounts/" + account.getIban()), "$.balance.amount");
    }

    @AfterEach
    void clearRates() {
        FxTestRates.clear(jdbc, caches);
    }

    @Test
    void usdHesaptanTryHesabaKurlaGecer() throws Exception {
        Account usd = myAccount(USD, "100.00");
        Account tl = myAccount(TRY, "0.00");

        var response = post("/api/transfers", transfer(usd, tl, "100.00", "USD"),
                "Idempotency-Key", UUID.randomUUID().toString());

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat((String) json(response, "$.amount.amount")).isEqualTo("100.00");
        assertThat((String) json(response, "$.creditedAmount.amount")).isEqualTo("3450.00");
        assertThat((String) json(response, "$.creditedAmount.currency")).isEqualTo("TRY");
        assertThat((String) json(response, "$.fxRate")).isEqualTo("34.50000000");
        assertThat(balance(usd)).isEqualTo("0.00");
        assertThat(balance(tl)).isEqualTo("3450.00");
    }

    /**
     * Gün 17 fix: karşı tutar AŞAĞI yuvarlanır (müşteriye kesirli kuruş ödenmez; HALF_EVEN gidiş-dönüşte arbitraj
     * açıyordu): 10,01 × 0,92 = 9,2092 → 9,20
     */
    @Test
    void karsiTutarKurusaAsagiYuvarlanir() throws Exception {
        Account usd = myAccount(USD, "10.01");
        Account eur = myAccount(EUR, "0.00");

        var response = post("/api/transfers", transfer(usd, eur, "10.01", "USD"),
                "Idempotency-Key", UUID.randomUUID().toString());

        assertThat((String) json(response, "$.creditedAmount.amount")).isEqualTo("9.20");
        assertThat(balance(eur)).isEqualTo("9.20");
    }

    @Test
    void baskasininFarkliParaBirimliHesabina422() throws Exception {
        Account usd = myAccount(USD, "100.00");
        Account theirs = someoneElsesAccount(TRY, "0.00");

        var response = post("/api/transfers", transfer(usd, theirs, "10.00", "USD"),
                "Idempotency-Key", UUID.randomUUID().toString());

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat((String) json(response, "$.code")).isEqualTo("CURRENCY_MISMATCH");
        assertThat(balance(usd)).isEqualTo("100.00");
    }

    @Test
    void kurOnizlemesi() throws Exception {
        var quote = get("/api/fx/quote?from=USD&to=TRY&amount=250.50");

        assertThat(quote.statusCode()).isEqualTo(200);
        assertThat((String) json(quote, "$.rate")).isEqualTo("34.50000000");
        assertThat((String) json(quote, "$.converted.amount")).isEqualTo("8642.25");
        assertThat((String) json(quote, "$.rateDate")).isEqualTo("2099-01-01");
    }

    @Test
    void desteklenmeyenParaBirimi400TutarGecersizse400() throws Exception {
        assertThat(get("/api/fx/quote?from=USD&to=JPY").statusCode()).isEqualTo(400);
        assertThat(get("/api/fx/quote?from=USD&to=TRY&amount=-5").statusCode()).isEqualTo(400);
    }

    @Test
    void kurYoksaTransfer503VeParaHareketEtmez() throws Exception {
        jdbc.update("DELETE FROM fx_rates WHERE (base, quote) IN (('USD','EUR'), ('EUR','USD'))");
        caches.getCache("fxRates").clear();
        Account usd = myAccount(USD, "50.00");
        Account eur = myAccount(EUR, "0.00");

        var response = post("/api/transfers", transfer(usd, eur, "10.00", "USD"),
                "Idempotency-Key", UUID.randomUUID().toString());

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat((String) json(response, "$.code")).isEqualTo("FX_RATE_UNAVAILABLE");
        assertThat(balance(usd)).isEqualTo("50.00");
    }

    /** Gün 17 fix: önizlemedeki kur işlem anındakiyle aynı değilse 409, para hareket etmez; aynıysa geçer. */
    @Test
    void onizlemedekiKurDegistiyse409() throws Exception {
        Account usd = myAccount(USD, "100.00");
        Account tl = myAccount(TRY, "0.00");
        String body = """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"10.00","currency":"USD"},"expectedFxRate":"%s"}""";

        var changed = post("/api/transfers", body.formatted(usd.getIban(), tl.getIban(), "34.40000000"),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(changed.statusCode()).isEqualTo(409);
        assertThat((String) json(changed, "$.code")).isEqualTo("FX_RATE_CHANGED");
        assertThat((String) json(changed, "$.currentRate")).isEqualTo("34.50000000");
        assertThat(balance(usd)).isEqualTo("100.00");

        var same = post("/api/transfers", body.formatted(usd.getIban(), tl.getIban(), "34.5"),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(same.statusCode()).isEqualTo(201);
        assertThat(balance(tl)).isEqualTo("345.00");
    }
}
