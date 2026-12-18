package com.securebank.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import com.securebank.app.OtpSender;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import com.securebank.core.repository.TransactionRepository;
import java.time.Instant;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Gün 17: 10.000 TL üstü transfer SMS koduyla onaylanır. SMS gönderici sahte: kodu log yerine testin yakalaması için
 * ({@code ArgumentCaptor}). Eşik gerçek değerinde (diğer testler için kapalı, bkz. test application.yml).
 */
// İşlem ömrü 2 gün: gece yarısını geçen onay testi için. Süre aşımı testi işlemi 3 gün eskitir.
@TestPropertySource(properties = {"securebank.transfers.otp-threshold-try=10000.00",
        "securebank.transfers.otp-pending-max-age=2d"})
class OtpTransferApiTest extends ApiTestSupport {

    @MockitoBean
    OtpSender sms;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    TransactionRepository transactions;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    private HttpResponse<String> transfer(Account from, Account to, String amount) throws Exception {
        return post("/api/transfers", """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"%s","currency":"TRY"}}"""
                .formatted(from.getIban(), to.getIban(), amount), "Idempotency-Key", UUID.randomUUID().toString());
    }

    private HttpResponse<String> confirm(String id, String code) throws Exception {
        return post("/api/transfers/" + id + "/confirm", "{\"code\":\"" + code + "\"}");
    }

    /** Son gönderilen kod (SMS simülasyonu). */
    private String lastCode() {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(sms, atLeastOnce()).send(any(Transaction.class), code.capture());
        return code.getValue();
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private String balanceOf(Account account) throws Exception {
        return json(get("/api/accounts/" + account.getIban()), "$.balance.amount");
    }

    @Test
    void esikteOtpYokUstundePendingOtp() throws Exception {
        Account from = myAccount(TRY, "30000.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        assertThat(transfer(from, to, "10000.00").statusCode()).isEqualTo(201); // tam 10.000: onay istemez

        var pending = transfer(from, to, "10000.01");
        assertThat(pending.statusCode()).isEqualTo(202);
        assertThat((String) json(pending, "$.status")).isEqualTo("PENDING_OTP");
        assertThat((Integer) json(pending, "$.otpExpiresInSeconds")).isBetween(170, 180);
        assertThat((Integer) json(pending, "$.otpRemainingAttempts")).isEqualTo(3);
        assertThat(balanceOf(from)).isEqualTo("20000.00"); // ikinci transferde para HENÜZ çıkmadı
        assertThat(lastCode()).matches("\\d{6}");
    }

    @Test
    void dogruKodlaTamamlanirTekrarOnayAyniIslemiDoner() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "15000.00"), "$.id");

        var done = confirm(id, lastCode());

        assertThat(done.statusCode()).isEqualTo(200);
        assertThat((String) json(done, "$.status")).isEqualTo("COMPLETED");
        assertThat(balanceOf(from)).isEqualTo("5000.00");
        assertThat(accounts.findById(to.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("15000.00"); // başkasının hesabı: API 404, depodan
        var again = confirm(id, "123456"); // çift tıklama: kod artık yok ama işlem tamam
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(balanceOf(from)).isEqualTo("5000.00");
    }

    @Test
    void ucHataliDenemedeIptalParaHareketEtmez() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "15000.00"), "$.id");
        String bad = wrong(lastCode());

        var first = confirm(id, bad);
        assertThat(first.statusCode()).isEqualTo(422);
        assertThat((String) json(first, "$.code")).isEqualTo("OTP_INVALID");
        assertThat((Integer) json(first, "$.remainingAttempts")).isEqualTo(2);
        assertThat((Integer) json(confirm(id, bad), "$.remainingAttempts")).isEqualTo(1);

        var third = confirm(id, bad);
        assertThat(third.statusCode()).isEqualTo(409);
        assertThat((String) json(third, "$.code")).isEqualTo("TRANSFER_CANCELLED");
        assertThat((String) json(third, "$.cancelReason")).isEqualTo("WRONG_CODE");
        assertThat((String) json(get("/api/transfers/" + id), "$.status")).isEqualTo("CANCELLED");
        assertThat(confirm(id, lastCode()).statusCode()).isEqualTo(409); // doğru kod da artık işe yaramaz
        assertThat(balanceOf(from)).isEqualTo("20000.00");
    }

    @Test
    void suresiDolanKod410YeniKodlaOnaylanir() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "12000.00"), "$.id");
        redis.delete("otp:" + id); // 3 dakika beklemek yerine: TTL doldu

        var expired = confirm(id, lastCode());
        assertThat(expired.statusCode()).isEqualTo(410);
        assertThat((String) json(expired, "$.code")).isEqualTo("OTP_EXPIRED");

        var resent = post("/api/transfers/" + id + "/otp", "");
        assertThat(resent.statusCode()).isEqualTo(202);
        assertThat((Integer) json(resent, "$.otpExpiresInSeconds")).isGreaterThan(170);
        assertThat(confirm(id, lastCode()).statusCode()).isEqualTo(200);
        assertThat(balanceOf(from)).isEqualTo("8000.00");
    }

    @Test
    void hataliDenemeYenidenGondermedeSifirlanmazGonderimSiniri() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "12000.00"), "$.id");
        confirm(id, wrong(lastCode()));

        var resent = post("/api/transfers/" + id + "/otp", "");
        assertThat((Integer) json(resent, "$.otpRemainingAttempts")).isEqualTo(2);
        post("/api/transfers/" + id + "/otp", ""); // 3. gönderim

        var fourth = post("/api/transfers/" + id + "/otp", "");
        assertThat(fourth.statusCode()).isEqualTo(429);
        assertThat((String) json(fourth, "$.code")).isEqualTo("OTP_RESEND_LIMIT");
    }

    @Test
    void ayniKoduIkiIstekBirdenGonderirseTekTransfer() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "15000.00"), "$.id");
        String code = lastCode();
        Callable<HttpResponse<String>> send = () -> confirm(id, code);

        java.util.List<Integer> statuses = new java.util.ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var result : pool.invokeAll(java.util.List.of(send, send))) {
                statuses.add(result.get().statusCode());
            }
        }
        // Kod Lua ile atomik tüketilir: yalnızca biri doğrular. Diğeri işlem bitmişse 200 (aynı işlem), henüz
        // bitmemişse 410 (kod artık yok) alır; hiçbir durumda para iki kez çıkmaz.
        assertThat(statuses).contains(200).allMatch(s -> s == 200 || s == 410);
        assertThat(balanceOf(from)).isEqualTo("5000.00");
    }

    /** Onaylayan yalnızca gönderen: alıcı bile olsam başkasının başlattığı transferi onaylayamam (404). */
    @Test
    void baskasininTransferiniOnaylayamam404() throws Exception {
        Account theirs = someoneElsesAccount(TRY, "20000.00");
        Account mine = myAccount(TRY, "0.00");
        Transaction pending = new Transaction(UUID.randomUUID(), theirs.getIban(), mine.getIban(),
                Money.of("15000.00", TRY), TransactionStatus.PENDING_OTP, Instant.now(), null);
        transactions.save(pending);

        assertThat(confirm(pending.id().toString(), "123456").statusCode()).isEqualTo(404);
        assertThat(post("/api/transfers/" + pending.id() + "/otp", "").statusCode()).isEqualTo(404);
    }

    /** Biçim hatası (6 rakam değil) 400 ve deneme hakkından düşmez. */
    @Test
    void kodBicimiHatali400HakDusmez() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "15000.00"), "$.id");

        assertThat(confirm(id, "12ab").statusCode()).isEqualTo(400);
        assertThat((Integer) json(get("/api/transfers/" + id), "$.otpRemainingAttempts")).isEqualTo(3);
    }

    @Test
    void onayAnindaBakiyeYetmezseIptalVe409() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account other = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, other, "15000.00"), "$.id");
        String code = lastCode();
        assertThat(transfer(from, other, "9000.00").statusCode()).isEqualTo(201); // kod beklenirken bakiye harcandı

        var late = confirm(id, code);

        assertThat(late.statusCode()).isEqualTo(409);
        assertThat((String) json(late, "$.code")).isEqualTo("INSUFFICIENT_BALANCE");
        assertThat((String) json(get("/api/transfers/" + id), "$.status")).isEqualTo("CANCELLED");
        verify(sms, atLeastOnce()).send(any(Transaction.class), anyString());
    }

    /** Gün 17 fix: İŞLEMİN ömrü. Süresi geçen işlem onaylanamaz, yeni kod da istenemez: iptal, para hareket etmez. */
    @Test
    void suresiGecenIslemOnaylanamazIptalEdilir() throws Exception {
        Account from = myAccount(TRY, "20000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "15000.00"), "$.id");
        String code = lastCode();
        jdbc.update("UPDATE transactions SET created_at = now() - interval '3 days' WHERE id = ?::uuid", id);

        var late = confirm(id, code);

        assertThat(late.statusCode()).isEqualTo(409);
        assertThat((String) json(late, "$.cancelReason")).isEqualTo("EXPIRED");
        assertThat((String) json(get("/api/transfers/" + id), "$.status")).isEqualTo("CANCELLED");
        assertThat(post("/api/transfers/" + id + "/otp", "").statusCode()).isEqualTo(409);
        assertThat(balanceOf(from)).isEqualTo("20000.00");
    }

    /**
     * Gün 17 fix (V7): dün başlatılıp bugün onaylanan transfer BUGÜNÜN limitine sayılır. Önceden limit created_at
     * gününe göreydi: dünün toplamına (PENDING_OTP olduğu için) girmiyor, bugünün toplamına (dünkü işlem) da girmiyordu.
     */
    @Test
    void geceYarisiniGecenOnayBugununLimitineSayilir() throws Exception {
        Account from = myAccount(TRY, "60000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        String id = json(transfer(from, to, "15000.00"), "$.id");
        String code = lastCode();
        jdbc.update("UPDATE transactions SET created_at = now() - interval '1 day' WHERE id = ?::uuid", id);

        assertThat(confirm(id, code).statusCode()).isEqualTo(200);

        var limits = get("/api/accounts/" + from.getIban() + "/limits");
        assertThat((String) json(limits, "$.usedToday.amount")).isEqualTo("15000.00");
    }

    /** Gün 17 fix: alıcı onay bekleyen transferi hareketlerinde ve detayda GÖRMEZ ("parayı yolladım" dolandırıcılığı). */
    @Test
    void aliciOnayBekleyenTransferiGormez() throws Exception {
        Account theirs = someoneElsesAccount(TRY, "20000.00");
        Account mine = myAccount(TRY, "0.00");
        Transaction pending = new Transaction(UUID.randomUUID(), theirs.getIban(), mine.getIban(),
                Money.of("15000.00", TRY), TransactionStatus.PENDING_OTP, Instant.now(), null);
        transactions.save(pending);

        java.util.List<String> ids = json(get("/api/accounts/" + mine.getIban() + "/transactions"), "$.content[*].id");
        assertThat(ids).doesNotContain(pending.id().toString());
        assertThat(get("/api/transfers/" + pending.id()).statusCode()).isEqualTo(404);
    }
}
