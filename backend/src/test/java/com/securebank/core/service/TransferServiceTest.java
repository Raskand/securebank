package com.securebank.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.transfer.FailureReason;
import com.securebank.core.transfer.TransferResult;
import java.util.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransferServiceTest {

    private static final Currency TRY = Currency.getInstance("TRY");
    private final TransferService service = new TransferService();
    private Account from;
    private Account to;

    @BeforeEach
    void setUp() {
        User owner = User.create("aras", "hash", Role.CUSTOMER);
        from = Account.open("TR330006100519786457841326", owner, TRY);
        to = Account.open("TR560001001234567890123456", owner, TRY);
        from.deposit(Money.of("100", TRY));
    }

    @Test
    void basariliTransferIkiHesabiGuncellerVeIslemDoner() {
        TransferResult result = service.transfer(from, to, Money.of("30.10", TRY));

        // Pattern matching ile test: Success değilse test zaten başarısız
        if (!(result instanceof TransferResult.Success(var tx))) {
            throw new AssertionError("Success bekleniyordu: " + result);
        }
        assertEquals(Money.of("30.10", TRY), tx.amount());
        assertEquals(TransactionStatus.COMPLETED, tx.status());
        assertEquals(Money.of("69.90", TRY), from.getBalance());
        assertEquals(Money.of("30.10", TRY), to.getBalance());
    }

    @Test
    void yetersizBakiyedeFailedDonerVeHicbirHesapDegismez() {
        TransferResult result = service.transfer(from, to, Money.of("100.01", TRY));
        assertReason(result, FailureReason.INSUFFICIENT_BALANCE);
        assertEquals(Money.of("100", TRY), from.getBalance());
        assertEquals(Money.zero(TRY), to.getBalance());
    }

    @Test
    void blokeAliciyaTransferYapilamaz() {
        to.freeze();
        assertReason(service.transfer(from, to, Money.of("1", TRY)), FailureReason.ACCOUNT_NOT_ACTIVE);
        assertEquals(Money.of("100", TRY), from.getBalance());
    }

    @Test
    void ayniHesapFarkliParaBirimiVeSifirTutar() {
        assertReason(service.transfer(from, from, Money.of("1", TRY)), FailureReason.SAME_ACCOUNT);
        assertReason(service.transfer(from, to, Money.of("1", "USD")), FailureReason.CURRENCY_MISMATCH);
        assertReason(service.transfer(from, to, Money.zero(TRY)), FailureReason.INVALID_AMOUNT);
    }

    @Test
    void describeSwitchPatternMatchingIleHerDurumuIsler() {
        String ok = TransferService.describe(service.transfer(from, to, Money.of("1", TRY)));
        String fail = TransferService.describe(service.transfer(from, to, Money.of("1000", TRY)));
        String frozen;
        to.freeze();
        frozen = TransferService.describe(service.transfer(from, to, Money.of("1", TRY)));
        assertTrue(frozen.contains("[ACCOUNT_NOT_ACTIVE]"));
        assertTrue(ok.startsWith("Başarılı: 1.00 TRY"));
        assertTrue(fail.contains("[INSUFFICIENT_BALANCE]"));
        for (FailureReason reason : FailureReason.values()) {
            assertFalse(TransferService.hint(reason).isBlank());
        }
    }

    private static void assertReason(TransferResult result, FailureReason expected) {
        switch (result) {
            case TransferResult.Failed(FailureReason reason, String message) -> assertEquals(expected, reason, message);
            case TransferResult.Success s -> throw new AssertionError("Failed bekleniyordu: " + s);
        }
    }
}
