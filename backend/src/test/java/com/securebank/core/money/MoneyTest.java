package com.securebank.core.money;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class MoneyTest {

    private static final Currency TRY = Currency.getInstance("TRY");

    @Test
    void compactConstructorNullVeNegatifiReddeder() {
        assertThrows(NullPointerException.class, () -> new Money(null, TRY));
        assertThrows(NullPointerException.class, () -> new Money(BigDecimal.ONE, null));
        assertThrows(IllegalArgumentException.class, () -> Money.of("-0.01", TRY));
        assertThrows(IllegalArgumentException.class, () -> Money.of("1.005", TRY));
    }

    @Test
    void scaleNormalizeEdildigiIcinEqualsTutarli() {
        assertEquals(Money.of("2.0", TRY), Money.of("2.00", TRY));
        assertEquals(Money.of("2.0", TRY).hashCode(), Money.of("2", TRY).hashCode());
        assertEquals(new BigDecimal("2.00"), Money.of("2", TRY).amount());
    }

    @Test
    void addVeSubtractYeniNesneDondururOrijinalDegismez() {
        Money a = Money.of("10.50", TRY);
        Money sum = a.add(Money.of("0.25", TRY));
        Money diff = a.subtract(Money.of("0.50", TRY));
        assertEquals(Money.of("10.75", TRY), sum);
        assertEquals(Money.of("10.00", TRY), diff);
        assertEquals(Money.of("10.50", TRY), a);
        assertNotSame(a, sum);
    }

    @Test
    void negatifSonucVeFarkliParaBirimiReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> Money.of("1", TRY).subtract(Money.of("2", TRY)));
        assertThrows(IllegalArgumentException.class, () -> Money.of("1", TRY).add(Money.of("1", "USD")));
    }

    @Test
    void ondalikHaneParaBirimineGore() {
        assertThrows(IllegalArgumentException.class, () -> Money.of("0.50", "JPY")); // yenin kuruşu yok
        assertEquals(new BigDecimal("100"), Money.of("100", "JPY").amount());
        assertEquals(new BigDecimal("1.250"), Money.of("1.25", "KWD").amount()); // 3 hane
        assertThrows(IllegalArgumentException.class, () -> Money.of("1.2345", "KWD"));
    }

    @Test
    void karsilastirma() {
        assertTrue(Money.of("10", TRY).isGreaterThanOrEqual(Money.of("10.00", TRY)));
        assertFalse(Money.of("9.99", TRY).isGreaterThanOrEqual(Money.of("10", TRY)));
        assertFalse(Money.zero(TRY).isPositive());
        assertEquals("10.50 TRY", Money.of("10.5", TRY).toString());
    }
}
