package com.securebank.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.securebank.core.exception.AccountClosedException;
import com.securebank.core.exception.AccountFrozenException;
import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.money.Money;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Currency TRY = Currency.getInstance("TRY");
    private User owner;
    private Account account;

    @BeforeEach
    void setUp() {
        owner = User.create("aras", "hash", Role.CUSTOMER);
        account = Account.open("TR330006100519786457841326", owner, TRY);
    }

    @Test
    void yeniHesapAktifVeBakiyesiSifir() {
        assertEquals(Money.zero(TRY), account.getBalance());
        assertEquals(AccountStatus.ACTIVE, account.getStatus());
    }

    @Test
    void paraYatirmaVeCekme() {
        account.deposit(Money.of("100", TRY));
        account.withdraw(Money.of("40.25", TRY));
        assertEquals(Money.of("59.75", TRY), account.getBalance());
    }

    @Test
    void yetersizBakiyedeCekimReddedilirVeBakiyeDegismez() {
        account.deposit(Money.of("10", TRY));
        assertThrows(InsufficientBalanceException.class, () -> account.withdraw(Money.of("10.01", TRY)));
        assertEquals(Money.of("10", TRY), account.getBalance());
    }

    @Test
    void sifirTutarVeFarkliParaBirimiReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(Money.zero(TRY)));
        assertThrows(IllegalArgumentException.class, () -> account.deposit(Money.of("5", "USD")));
        assertThrows(NullPointerException.class, () -> account.deposit(null));
    }

    @Test
    void blokeHesaptaIslemYapilamaz() {
        account.deposit(Money.of("10", TRY));
        account.freeze();
        assertEquals(AccountStatus.FROZEN, account.getStatus());
        assertThrows(AccountFrozenException.class, () -> account.withdraw(Money.of("1", TRY)));
        assertThrows(AccountFrozenException.class, () -> account.deposit(Money.of("1", TRY)));
        assertFalse(account.canWithdraw(Money.of("1", TRY)));
    }

    @Test
    void bakiyeliHesapKapatilamazKapaliHesapAcilamaz() {
        account.deposit(Money.of("1", TRY));
        assertThrows(IllegalStateException.class, account::close);
        account.withdraw(Money.of("1", TRY));
        account.close();
        assertThrows(AccountClosedException.class, account::activate);
        assertThrows(AccountClosedException.class, () -> account.deposit(Money.of("1", TRY)));
    }

    @Test
    void blokeHesapKapatilamaz() {
        account.freeze();
        assertThrows(AccountFrozenException.class, account::close);
        assertEquals(AccountStatus.FROZEN, account.getStatus());
    }

    @Test
    void ibanNormalizeEdilirVeBicimKontrolEdilir() {
        Account spaced = Account.open("tr33 0006 1005 1978 6457 8413 26", owner, TRY);
        assertEquals("TR330006100519786457841326", spaced.getIban());
        assertThrows(IllegalArgumentException.class, () -> Account.open("DE89370400440532013000", owner, TRY));
    }

    @Test
    void equalsVeHashCodeSadeceIbanUzerinden() {
        Account same = Account.open("TR33 0006 1005 1978 6457 8413 26", owner, Currency.getInstance("USD"));
        Account other = Account.open("TR560001001234567890123456", owner, TRY);
        assertEquals(account, same);
        assertEquals(account.hashCode(), same.hashCode());
        assertNotEquals(account, other);
    }

    @Test
    void bakiyeDegisinceHashSetteKaybolmaz() {
        Set<Account> set = new HashSet<>();
        set.add(account);
        account.deposit(Money.of("500", TRY)); // hashCode IBAN'a bağlı olduğu için değişmez
        assertTrue(set.contains(account));
        set.add(Account.open("TR330006100519786457841326", owner, TRY));
        assertEquals(1, set.size());
    }

    @Test
    void hataMesajiVeToStringTamIbanIcermez() {
        InsufficientBalanceException e =
                assertThrows(InsufficientBalanceException.class, () -> account.withdraw(Money.of("1", TRY)));
        assertFalse(e.getMessage().contains("0006100519786457841326"));
        assertTrue(e.getMessage().contains("TR33****1326"));
        assertFalse(account.toString().contains("0006100519786457841326"));
    }

    @Test
    void bigDecimalStringIleOlusturulur() {
        assertNotEquals(new BigDecimal("0.1"), new BigDecimal(0.1));
        assertEquals(new BigDecimal("0.1"), BigDecimal.valueOf(0.1));
    }

    @Test
    void inactivityDurumaGoreDogruExceptionuDonerFirlatmaz() {
        Account a = Account.open("TR330006100519786457841326", User.create("aras", "hash", Role.CUSTOMER),
                Currency.getInstance("TRY"));
        assertTrue(a.inactivity().isEmpty());

        a.freeze();
        assertInstanceOf(AccountFrozenException.class, a.inactivity().orElseThrow());
        assertThrows(AccountFrozenException.class, a::requireActive);

        a.activate();
        a.close();
        assertInstanceOf(AccountClosedException.class, a.inactivity().orElseThrow());
        assertThrows(AccountClosedException.class, a::requireActive);
    }
}
