package com.securebank.core.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import java.util.Currency;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Kurallar tek yerde olduğu için sıraları da burada sabitlenir: ilk ihlal döner. */
class TransferValidatorTest {

    private static final Currency TRY = Currency.getInstance("TRY");
    private static final String IBAN_A = "TR330006100519786457841326";
    private static final String IBAN_B = "TR560001001234567890123456";

    private final TransferValidator validator = new TransferValidator();
    private Account from;
    private Account to;

    @BeforeEach
    void setUp() {
        from = Account.open(IBAN_A, User.create("aras", "hash", Role.CUSTOMER), TRY);
        to = Account.open(IBAN_B, User.create("elif", "hash", Role.CUSTOMER), TRY);
        from.deposit(tl("100.00"));
    }

    private static Money tl(String amount) {
        return Money.of(amount, TRY);
    }

    private static FailureReason reasonOf(Optional<TransferViolation> v) {
        return v.map(TransferViolation::reason).orElseThrow();
    }

    @Test
    void gecerliTransferdeIhlalYok() {
        assertTrue(validator.validate(from, to, tl("100.00")).isEmpty());
    }

    @Test
    void ayniHesapKanonikIbanIleYakalanir() {
        assertEquals(FailureReason.SAME_ACCOUNT,
                reasonOf(validator.validateRequest(IBAN_A, "tr33 0006 1005 1978 6457 8413 26", tl("1.00"))));
    }

    @Test
    void sifirTutar() {
        assertEquals(FailureReason.INVALID_AMOUNT, reasonOf(validator.validateRequest(IBAN_A, IBAN_B, tl("0"))));
    }

    @Test
    void farkliParaBirimi() {
        Account usd = Account.open("TR120004600011888000012345", User.create("x", "hash", Role.CUSTOMER),
                Currency.getInstance("USD"));
        assertEquals(FailureReason.CURRENCY_MISMATCH, reasonOf(validator.validate(from, usd, tl("1.00"))));
    }

    @Test
    void aliciBlokeIseHesapAktifDegil() {
        to.freeze();
        assertEquals(FailureReason.ACCOUNT_NOT_ACTIVE, reasonOf(validator.validate(from, to, tl("1.00"))));
    }

    @Test
    void yetersizBakiye() {
        assertEquals(FailureReason.INSUFFICIENT_BALANCE, reasonOf(validator.validate(from, to, tl("100.01"))));
    }

    @Test
    void siraIstekKurallariHesapKurallarindanOnce() {
        // Hem tutar sıfır hem alıcı bloke: ilk kural (girdi) kazanır
        to.freeze();
        assertEquals(FailureReason.INVALID_AMOUNT, reasonOf(validator.validate(from, to, tl("0"))));
        // Hesap durumu bakiyeden önce: bloke alıcıya bakiyeyi aşan tutar → ACCOUNT_NOT_ACTIVE
        assertEquals(FailureReason.ACCOUNT_NOT_ACTIVE, reasonOf(validator.validate(from, to, tl("500.00"))));
    }

    @Test
    void validateHicbirHesabiDegistirmez() {
        validator.validate(from, to, tl("50.00"));
        assertEquals(tl("100.00"), from.getBalance());
        assertEquals(tl("0.00"), to.getBalance());
    }

    @Test
    void gonderenBlokeVeKapali() {
        from.freeze();
        assertEquals(FailureReason.ACCOUNT_NOT_ACTIVE, reasonOf(validator.validate(from, to, tl("1.00"))));

        Account empty = Account.open("TR990001000000000000000001", User.create("z", "hash", Role.CUSTOMER), TRY);
        empty.close();
        assertEquals(FailureReason.ACCOUNT_NOT_ACTIVE, reasonOf(validator.validate(empty, to, tl("1.00"))));
    }

    // ---- Gün 17: dövizli transfer ----

    private Account usdAccount() {
        return Account.open("TR120004600011888000012345", User.create("x", "hash", Role.CUSTOMER),
                Currency.getInstance("USD"));
    }

    private static Money usd(String amount) {
        return Money.of(amount, "USD");
    }

    @Test
    void dovizliGecerliTransferdeIhlalYok() {
        assertTrue(validator.validateConversion(from, usdAccount(), tl("34.50"), usd("1.00")).isEmpty());
    }

    @Test
    void dovizliKarsiTutarAliciParaBirimindeOlmali() {
        assertEquals(FailureReason.CURRENCY_MISMATCH,
                reasonOf(validator.validateConversion(from, usdAccount(), tl("34.50"), tl("1.00"))));
    }

    @Test
    void dovizliAyniParaBirimliHesaplarArasindaKullanilamaz() {
        assertEquals(FailureReason.CURRENCY_MISMATCH,
                reasonOf(validator.validateConversion(from, to, tl("1.00"), usd("1.00"))));
    }

    @Test
    void dovizliBakiyeGonderilenTutarUzerinden() {
        assertEquals(FailureReason.INSUFFICIENT_BALANCE,
                reasonOf(validator.validateConversion(from, usdAccount(), tl("100.01"), usd("3.00"))));
    }

    @Test
    void dovizliSiraAyni_once_istek() {
        assertEquals(FailureReason.INVALID_AMOUNT,
                reasonOf(validator.validateConversion(from, usdAccount(), tl("0"), usd("1.00"))));
    }
}
