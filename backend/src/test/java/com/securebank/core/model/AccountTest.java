package com.securebank.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountTest {

    private Account account;

    @BeforeEach
    void setUp() {
        User owner = User.create("aras", "hash", Role.CUSTOMER);
        account = Account.open("TR330006100519786457841326", owner, Currency.getInstance("TRY"));
    }

    @Test
    void yeniHesabinBakiyesiSifir() {
        assertEquals(new BigDecimal("0.00"), account.getBalance());
    }

    @Test
    void paraYatirmaBakiyeyiArtirir() {
        account.deposit(new BigDecimal("100.50"));
        assertEquals(new BigDecimal("100.50"), account.getBalance());
    }

    @Test
    void paraCekmeBakiyeyiAzaltir() {
        account.deposit(new BigDecimal("100"));
        account.withdraw(new BigDecimal("40.25"));
        assertEquals(new BigDecimal("59.75"), account.getBalance());
    }

    @Test
    void yetersizBakiyedeCekimReddedilirVeBakiyeDegismez() {
        account.deposit(new BigDecimal("10"));
        assertThrows(IllegalStateException.class, () -> account.withdraw(new BigDecimal("10.01")));
        assertEquals(new BigDecimal("10.00"), account.getBalance());
    }

    @Test
    void bakiyeninTamamiCekilebilir() {
        account.deposit(new BigDecimal("10"));
        account.withdraw(new BigDecimal("10.00"));
        assertEquals(0, account.getBalance().signum());
    }

    @Test
    void sifirNegatifVeNullTutarReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> account.deposit(new BigDecimal("-5")));
        assertThrows(NullPointerException.class, () -> account.deposit(null));
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(new BigDecimal("-1")));
    }

    @Test
    void kurustanKucukTutarReddedilirAmaSondakiSifirlarKabul() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(new BigDecimal("1.005")));
        account.deposit(new BigDecimal("1.500")); // 1.50 ile aynı tutar
        assertEquals(new BigDecimal("1.50"), account.getBalance());
    }

    @Test
    void ibanNormalizeEdilirVeBicimKontrolEdilir() {
        // küçük harf + boşluklu giriş gerçekten normalize ediliyor mu?
        Account spaced = Account.open("tr33 0006 1005 1978 6457 8413 26", account.getOwner(), Currency.getInstance("TRY"));
        assertEquals("TR330006100519786457841326", spaced.getIban());
        User owner = account.getOwner();
        Currency tryCur = Currency.getInstance("TRY");
        assertThrows(IllegalArgumentException.class, () -> Account.open("DE89370400440532013000", owner, tryCur));
        assertThrows(IllegalArgumentException.class, () -> Account.open("TR33", owner, tryCur));
    }

    @Test
    void hataMesajiVeToStringTamIbanIcermez() {
        account.deposit(new BigDecimal("1"));
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> account.withdraw(new BigDecimal("2")));
        assertFalse(e.getMessage().contains("0006100519786457841326"));
        assertTrue(e.getMessage().contains("TR33****1326"));
        assertFalse(account.toString().contains("0006100519786457841326"));
    }

    @Test
    void bigDecimalStringIleOlusturulur() {
        // double'dan oluşturulan BigDecimal, 0.1'in ikili yaklaşığını taşır
        assertNotEquals(new BigDecimal("0.1"), new BigDecimal(0.1));
        assertEquals(new BigDecimal("0.1"), BigDecimal.valueOf(0.1));
    }

    @Test
    void equalsScaleDuyarliCompareToDegil() {
        assertNotEquals(new BigDecimal("2.0"), new BigDecimal("2.00"));
        assertEquals(0, new BigDecimal("2.0").compareTo(new BigDecimal("2.00")));
    }
}
