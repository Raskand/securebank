package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
import com.securebank.core.service.AccountTransferService;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Gün 9: POST /api/transfers sözleşmesi. Durum kodları ve {@code code} değerleri önyüzdeki MSW sahte backend'i ve
 * {@code FailureReasonSchema} ile aynı olmalı (önyüz {@code VITE_USE_MOCKS=false} ile bu API'ye bağlanıyor).
 */
class TransferApiTest extends ApiTestSupport {

    @Autowired
    AccountTransferService transferService;

    private HttpResponse<String> transfer(String key, String from, String to, String amount, String currency)
            throws Exception {
        String body = """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"%s","currency":"%s"},"description":"kira"}"""
                .formatted(from, to, amount, currency);
        return key == null ? post("/api/transfers", body) : post("/api/transfers", body, "Idempotency-Key", key);
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private String balanceOf(Account account) {
        return accounts.findById(account.getIban()).orElseThrow().getBalance().amount().toPlainString();
    }

    @Test
    void basarili201BakiyelerGuncellenirDetayOkunur() throws Exception {
        Account from = myAccount(TRY, "1000.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        var response = transfer(key(), from.getIban(), to.getIban(), "100.50", "TRY");

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).contains("\"amount\":{\"amount\":\"100.50\",\"currency\":\"TRY\"}");
        assertThat((String) json(response, "$.status")).isEqualTo("COMPLETED");
        assertThat(balanceOf(from)).isEqualTo("899.50");
        assertThat(balanceOf(to)).isEqualTo("100.50");

        String id = json(response, "$.id");
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(
                l -> assertThat(l).endsWith("/api/transfers/" + id));
        assertThat(get("/api/transfers/" + id).statusCode()).isEqualTo(200);
        // Liste ve ekstre aynı işlemi görüyor
        List<String> ids = json(get("/api/accounts/" + from.getIban() + "/transactions"), "$.content[*].id");
        assertThat(ids).contains(id);
    }

    @Test
    void ayniAnahtarAyniIstekTekrarlanmazIlkYanitDoner() throws Exception {
        Account from = myAccount(TRY, "500.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String key = key();

        var first = transfer(key, from.getIban(), to.getIban(), "200.00", "TRY");
        // "200" ile "200.00" aynı tutar: aynı istek sayılır
        var second = transfer(key, from.getIban(), to.getIban(), "200", "TRY");

        assertThat(second.statusCode()).isEqualTo(201);
        assertThat((String) json(second, "$.id")).isEqualTo(json(first, "$.id"));
        assertThat(balanceOf(from)).isEqualTo("300.00"); // bir kez düştü
    }

    @Test
    void ayniAnahtarEszamanliIkiIstekTekTransfer() throws Exception {
        Account from = myAccount(TRY, "500.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String key = key();
        Callable<HttpResponse<String>> send = () -> transfer(key, from.getIban(), to.getIban(), "50.00", "TRY");

        try (var pool = Executors.newFixedThreadPool(2)) {
            List<Future<HttpResponse<String>>> results = pool.invokeAll(List.of(send, send));
            assertThat((String) json(results.get(0).get(), "$.id")).isEqualTo(json(results.get(1).get(), "$.id"));
        }
        assertThat(balanceOf(from)).isEqualTo("450.00");
    }

    @Test
    void ayniAnahtarFarkliGovde422() throws Exception {
        Account from = myAccount(TRY, "500.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String key = key();
        transfer(key, from.getIban(), to.getIban(), "10.00", "TRY");

        var reused = transfer(key, from.getIban(), to.getIban(), "20.00", "TRY");

        assertThat(reused.statusCode()).isEqualTo(422);
        assertThat((String) json(reused, "$.code")).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(balanceOf(from)).isEqualTo("490.00");
    }

    @Test
    void anahtarYoksa400() throws Exception {
        Account from = myAccount(TRY, "500.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        var response = transfer(null, from.getIban(), to.getIban(), "10.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat((String) json(response, "$.code")).isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
        assertThat(balanceOf(from)).isEqualTo("500.00");
    }

    @Test
    void yetersizBakiye409VeAyniAnahtarlaTekrardaAyniSonuc() throws Exception {
        Account from = myAccount(TRY, "10.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String key = key();

        var first = transfer(key, from.getIban(), to.getIban(), "50.00", "TRY");
        var retry = transfer(key, from.getIban(), to.getIban(), "50.00", "TRY");

        assertThat(first.statusCode()).isEqualTo(409);
        assertThat(first.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat((String) json(first, "$.code")).isEqualTo("INSUFFICIENT_BALANCE");
        assertThat(first.body()).doesNotContain(from.getIban()); // detail'de IBAN maskeli
        assertThat(retry.statusCode()).isEqualTo(409);
    }

    @Test
    void sifirTutar400AlanHatasi() throws Exception {
        Account from = myAccount(TRY, "10.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        var response = transfer(key(), from.getIban(), to.getIban(), "0.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat((String) json(response, "$.code")).isEqualTo("VALIDATION_FAILED");
        Map<String, List<String>> errors = json(response, "$.errors");
        assertThat(errors).containsKey("amount.amount");
    }

    @Test
    void ucHaneliKurus400() throws Exception {
        Account from = myAccount(TRY, "10.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        assertThat(transfer(key(), from.getIban(), to.getIban(), "1.005", "TRY").statusCode()).isEqualTo(400);
    }

    @Test
    void gecersizIban400() throws Exception {
        Account from = myAccount(TRY, "10.00");

        var response = transfer(key(), from.getIban(), "TR12-bozuk", "1.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(400);
        Map<String, List<String>> errors = json(response, "$.errors");
        assertThat(errors).containsKey("toIban");
    }

    @Test
    void ayniHesap422() throws Exception {
        Account from = myAccount(TRY, "10.00");

        var response = transfer(key(), from.getIban(), from.getIban(), "1.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat((String) json(response, "$.code")).isEqualTo("SAME_ACCOUNT");
    }

    @Test
    void paraBirimiUyusmazligi422() throws Exception {
        Account from = myAccount(TRY, "10.00");
        Account to = someoneElsesAccount(USD, "0.00");

        var response = transfer(key(), from.getIban(), to.getIban(), "1.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat((String) json(response, "$.code")).isEqualTo("CURRENCY_MISMATCH");
    }

    @Test
    void blokeAlici423AccountNotActive() throws Exception {
        Account from = myAccount(TRY, "10.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        to.freeze();
        accounts.save(to);

        var response = transfer(key(), from.getIban(), to.getIban(), "1.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(423);
        assertThat((String) json(response, "$.code")).isEqualTo("ACCOUNT_NOT_ACTIVE");
        assertThat((String) json(response, "$.reason")).isEqualTo("ACCOUNT_FROZEN");
        assertThat(balanceOf(from)).isEqualTo("10.00");
    }

    @Test
    void baskasininHesabindanGonderilemez404() throws Exception {
        Account victim = someoneElsesAccount(TRY, "1000.00");
        Account attacker = myAccount(TRY, "0.00");

        var response = transfer(key(), victim.getIban(), attacker.getIban(), "500.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(balanceOf(victim)).isEqualTo("1000.00");
    }

    @Test
    void olmayanAlici404() throws Exception {
        Account from = myAccount(TRY, "10.00");

        var response = transfer(key(), from.getIban(), ibans.next(), "1.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat((String) json(response, "$.code")).isEqualTo("ACCOUNT_NOT_FOUND");
    }

    @Test
    void baskalarininTransferiOkunamaz() throws Exception {
        Account a = someoneElsesAccount(TRY, "100.00");
        Account b = someoneElsesAccount(TRY, "0.00");
        // İki tarafı da başkasının olan bir işlem (alan servisiyle doğrudan)
        var tx = transferService.transfer(a.getIban(), b.getIban(), Money.of("5.00", TRY));

        assertThat(get("/api/transfers/" + tx.id()).statusCode()).isEqualTo(404);
    }

    /**
     * Gün 10 (Gün 9 denetimi): kilit gerçekten HTTP yolunda mı? Bakiye 100, FARKLI anahtarlarla aynı anda 60 + 60:
     * biri 201, diğeri 409; bakiye 40. Kilitsiz olsaydı ikisi de 100'ü okuyup 201 alabilirdi (lost update).
     */
    @Test
    void farkliAnahtarlarlaEszamanliCekimBakiyeyiAsmaz() throws Exception {
        Account from = myAccount(TRY, "100.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        Callable<HttpResponse<String>> sixty = () -> transfer(key(), from.getIban(), to.getIban(), "60.00", "TRY");

        List<Integer> statuses;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(sixty, sixty));
            statuses = List.of(results.get(0).get().statusCode(), results.get(1).get().statusCode());
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(balanceOf(from)).isEqualTo("40.00");
        assertThat(balanceOf(to)).isEqualTo("60.00");
    }

    @Test
    void aciklamaKaydedilirVeHareketlerdeGorunur() throws Exception {
        Account from = myAccount(TRY, "100.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        String id = json(transfer(key(), from.getIban(), to.getIban(), "1.00", "TRY"), "$.id");

        List<String> descriptions = json(get("/api/accounts/" + from.getIban() + "/transactions"),
                "$.content[?(@.id == '" + id + "')].description");
        assertThat(descriptions).containsExactly("kira");
    }

    /**
     * Gün 11: A→B ve B→A aynı anda, defalarca. Kilitler çağıranın from/to sırasıyla alınsaydı biri A'yı, diğeri B'yi
     * tutup birbirini bekleyebilirdi (deadlock; PostgreSQL birini 40P01 ile öldürürdü → 409). Kimlik sırasıyla kilitlemede
     * hepsi başarılı ve toplam para korunur.
     */
    @Test
    void karsilikliEszamanliTransferlerdeDeadlockYok() throws Exception {
        Account a = myAccount(TRY, "1000.00");
        Account b = myAccount(TRY, "1000.00");
        List<Callable<HttpResponse<String>>> calls = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            calls.add(() -> transfer(key(), a.getIban(), b.getIban(), "10.00", "TRY"));
            calls.add(() -> transfer(key(), b.getIban(), a.getIban(), "5.00", "TRY"));
        }

        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (Future<HttpResponse<String>> f : pool.invokeAll(calls)) {
                statuses.add(f.get().statusCode());
            }
        }

        assertThat(statuses).containsOnly(201);
        assertThat(balanceOf(a)).isEqualTo("950.00"); // 1000 − 10×10 + 10×5
        assertThat(balanceOf(b)).isEqualTo("1050.00");
    }

    /** Gün 12: günlük limit (TRY 50.000, application.yml). */
    @Test
    void gunlukLimitAsilinca422VeKalanLimitYanitta() throws Exception {
        Account from = myAccount(TRY, "100000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        assertThat(transfer(key(), from.getIban(), to.getIban(), "45000.00", "TRY").statusCode()).isEqualTo(201);

        var over = transfer(key(), from.getIban(), to.getIban(), "5000.01", "TRY");

        assertThat(over.statusCode()).isEqualTo(422);
        assertThat((String) json(over, "$.code")).isEqualTo("DAILY_LIMIT_EXCEEDED");
        assertThat((String) json(over, "$.remainingToday.amount")).isEqualTo("5000.00");
        assertThat(balanceOf(from)).isEqualTo("55000.00");
        // Tam kalan kadar olur
        assertThat(transfer(key(), from.getIban(), to.getIban(), "5000.00", "TRY").statusCode()).isEqualTo(201);

        var limits = get("/api/accounts/" + from.getIban() + "/limits");
        assertThat((String) json(limits, "$.dailyLimit.amount")).isEqualTo("50000.00");
        assertThat((String) json(limits, "$.usedToday.amount")).isEqualTo("50000.00");
        assertThat((String) json(limits, "$.remainingToday.amount")).isEqualTo("0.00");
    }

    /**
     * Gün 12: limit kontrolü satır kilidi ALTINDA. Kalan 50.000; aynı anda iki 30.000: kilitsiz olsaydı ikisi de
     * "bugün 0 gönderilmiş" görüp geçerdi (toplam 60.000). Biri 201, diğeri 422.
     */
    @Test
    void eszamanliTransferlerBirlikteLimitiAsamaz() throws Exception {
        Account from = myAccount(TRY, "100000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        Callable<HttpResponse<String>> thirtyK = () -> transfer(key(), from.getIban(), to.getIban(), "30000.00", "TRY");

        List<Integer> statuses;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(thirtyK, thirtyK));
            statuses = List.of(results.get(0).get().statusCode(), results.get(1).get().statusCode());
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 422);
        assertThat(balanceOf(from)).isEqualTo("70000.00");
    }

    /** Gün 12 denetimi: bloke hesaptan limit üstü transfer → "limit" değil "hesap aktif değil" (asıl engel). */
    @Test
    void blokeHesaptaLimittenOnceHesapDurumu() throws Exception {
        Account from = myAccount(TRY, "100000.00");
        from.freeze();
        accounts.save(from);
        Account to = someoneElsesAccount(TRY, "0.00");

        var response = transfer(key(), from.getIban(), to.getIban(), "60000.00", "TRY");

        assertThat(response.statusCode()).isEqualTo(423);
        assertThat((String) json(response, "$.code")).isEqualTo("ACCOUNT_NOT_ACTIVE");
    }
}
