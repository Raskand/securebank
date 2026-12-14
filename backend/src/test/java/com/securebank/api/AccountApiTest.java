package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.app.IbanGenerator;
import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
import com.securebank.core.service.AccountTransferService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AccountApiTest extends ApiTestSupport {

    @Test
    void hesapAc201LocationVeStringTutar() throws Exception {
        var response = post("/api/accounts", "{\"currency\":\"USD\"}");

        assertThat(response.statusCode()).isEqualTo(201);
        String iban = json(response, "$.iban");
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(
                location -> assertThat(location).endsWith("/api/accounts/" + iban));
        assertThat(IbanGenerator.isValid(iban)).isTrue();
        // Tutar string ("0.00"), number değil: önyüzdeki DecimalStringSchema
        assertThat(response.body()).contains("\"balance\":{\"amount\":\"0.00\",\"currency\":\"USD\"}");
        assertThat((String) json(response, "$.status")).isEqualTo("ACTIVE");
        assertThat((String) json(response, "$.ownerName")).isEqualTo(me.getUsername());
    }

    @Test
    void acilanHesapListedeVeDetaydaGorunur() throws Exception {
        String iban = json(post("/api/accounts", "{\"currency\":\"TRY\"}"), "$.iban");

        List<String> listed = json(get("/api/accounts"), "$[*].iban");
        assertThat(listed).contains(iban);
        assertThat(get("/api/accounts/" + iban).statusCode()).isEqualTo(200);
    }

    @Test
    void eksikParaBirimi400AlanHatasi() throws Exception {
        var response = post("/api/accounts", "{}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat((String) json(response, "$.code")).isEqualTo("VALIDATION_FAILED");
        Map<String, List<String>> errors = json(response, "$.errors");
        assertThat(errors).containsKey("currency");
    }

    @Test
    void desteklenmeyenParaBirimi400IcAyrintiSizmaz() throws Exception {
        var response = post("/api/accounts", "{\"currency\":\"XAU\"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat((String) json(response, "$.code")).isEqualTo("MALFORMED_REQUEST");
        assertThat(response.body()).doesNotContain("jackson", "CurrencyCode", "com.securebank");
    }

    @Test
    void olmayanHesap404MaskeliIban() throws Exception {
        String iban = ibans.next();
        var response = get("/api/accounts/" + iban);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat((String) json(response, "$.code")).isEqualTo("ACCOUNT_NOT_FOUND");
        // detail maskeli. (instance = istek yolu, IBAN'ı istemci zaten gönderdi; ama URL'deki IBAN erişim
        // log'larına düşer: Gün 13 sonrası IBAN yerine hesap id'si ile adresleme bir seçenek.)
        assertThat((String) json(response, "$.detail")).doesNotContain(iban).contains("****");
    }

    @Test
    void baskasininHesabi404IdorYok() throws Exception {
        Account other = someoneElsesAccount(TRY, "100.00");

        // 403 değil 404: hesabın var olduğu bilgisi de sızmasın
        assertThat(get("/api/accounts/" + other.getIban()).statusCode()).isEqualTo(404);
        assertThat(get("/api/accounts/" + other.getIban() + "/transactions").statusCode()).isEqualTo(404);
        List<String> listed = json(get("/api/accounts"), "$[*].iban");
        assertThat(listed).doesNotContain(other.getIban());
    }

    @Test
    void ekstreTarihAraligiTersse400() throws Exception {
        Account mine = myAccount(TRY, "10.00");

        var response = get("/api/accounts/" + mine.getIban() + "/statement?from=2026-12-10&to=2026-12-01");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat((String) json(response, "$.code")).isEqualTo("INVALID_DATE_RANGE");
    }

    @Test
    void gecersizTarihBicimi400() throws Exception {
        Account mine = myAccount(TRY, "10.00");

        var response = get("/api/accounts/" + mine.getIban() + "/transactions?from=10.12.2026");

        assertThat(response.statusCode()).isEqualTo(400);
    }

    @Test
    void ozetParaBirimiBazinda() throws Exception {
        myAccount(USD, "15.25");

        var response = get("/api/accounts/summary");

        assertThat(response.statusCode()).isEqualTo(200);
        List<String> currencies = json(response, "$[*].currency");
        assertThat(currencies).contains("USD").isSorted();
        assertThat(response.body()).contains("\"total\":{\"amount\":\"");
    }

    @Test
    void swaggerVeOpenApiAcik() throws Exception {
        var docs = get("/v3/api-docs");

        assertThat(docs.statusCode()).isEqualTo(200);
        assertThat(docs.body()).contains("/api/accounts", "/api/transfers", "SecureBank API");
        assertThat(get("/swagger-ui/index.html").statusCode()).isEqualTo(200);
    }

    @Test
    void springinKendiHatalarindaDaCodeVar() throws Exception {
        // MethodArgumentTypeMismatchException (UUID değil): ProblemDetail'i Spring üretir, code'u biz ekleriz
        var response = get("/api/transfers/uuid-degil");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat((String) json(response, "$.code")).isEqualTo("HTTP_400");
    }

    /** Gün 11: sayfalı hareketler (page/size/sort → Pageable). */
    @Test
    void hareketlerSayfaliVeSiralanabilir() throws Exception {
        Account mine = myAccount(TRY, "100.00");
        Account other = someoneElsesAccount(TRY, "0.00");
        for (String amount : List.of("1.00", "3.00", "2.00", "5.00", "4.00")) {
            transferService.transfer(mine.getIban(), other.getIban(), Money.of(amount, TRY));
        }
        String base = "/api/accounts/" + mine.getIban() + "/transactions";

        var firstPage = get(base + "?page=0&size=2&sort=amount,desc");
        assertThat(firstPage.statusCode()).isEqualTo(200);
        List<String> amounts = json(firstPage, "$.content[*].amount.amount");
        assertThat(amounts).containsExactly("5.00", "4.00");
        assertThat((Integer) json(firstPage, "$.totalElements")).isEqualTo(5);
        assertThat((Integer) json(firstPage, "$.totalPages")).isEqualTo(3);

        List<String> last = json(get(base + "?page=2&size=2&sort=amount,desc"), "$.content[*].amount.amount");
        assertThat(last).containsExactly("1.00");
    }

    @Test
    void gecersizSayfalamaIstegi400() throws Exception {
        Account mine = myAccount(TRY, "1.00");
        String base = "/api/accounts/" + mine.getIban() + "/transactions";

        for (String query : List.of("?size=1000", "?sort=fromAccount.owner.passwordHash,asc", "?sort=amount,yukari",
                "?page=-1")) {
            var response = get(base + query);
            assertThat(response.statusCode()).as(query).isEqualTo(400);
            assertThat((String) json(response, "$.code")).as(query).isEqualTo("INVALID_PAGE_REQUEST");
        }
    }

    @Autowired
    AccountTransferService transferService;

    /** Gün 12: aylık özet (procedure). Bu ay: 2 giden işlem. */
    @Test
    void aylikOzet() throws Exception {
        Account mine = myAccount(TRY, "100.00");
        Account other = someoneElsesAccount(TRY, "0.00");
        transferService.transfer(mine.getIban(), other.getIban(), Money.of("10.00", TRY));
        transferService.transfer(mine.getIban(), other.getIban(), Money.of("2.50", TRY));

        var response = get("/api/accounts/" + mine.getIban() + "/monthly-summary");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat((String) json(response, "$.totalOutgoing.amount")).isEqualTo("12.50");
        assertThat((String) json(response, "$.totalIncoming.amount")).isEqualTo("0.00");
        assertThat((Integer) json(response, "$.transactionCount")).isEqualTo(2);
        assertThat((String) json(response, "$.month")).matches("\\d{4}-\\d{2}");
        assertThat(get("/api/accounts/" + mine.getIban() + "/monthly-summary?month=2026-13").statusCode())
                .isEqualTo(400);
    }
}
