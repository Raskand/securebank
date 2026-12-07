package com.securebank.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Transaction bir muhasebe kaydı: geçersiz kayıt hiç oluşamamalı. */
class TransactionTest {

    private static final String FROM = "TR330006100519786457841326";
    private static final String TO = "TR560001001234567890123456";

    @Test
    void gecerliKayitOlusurVeTutarNormalizeEdilir() {
        Transaction tx = Transaction.of(FROM, TO, new BigDecimal("12.5"));
        assertEquals(new BigDecimal("12.50"), tx.getAmount());
        assertEquals(FROM, tx.getFromIban());
    }

    @Test
    void sifirVeNegatifTutarReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> Transaction.of(FROM, TO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> Transaction.of(FROM, TO, new BigDecimal("-1")));
    }

    @Test
    void nullAlanlarReddedilir() {
        BigDecimal one = BigDecimal.ONE;
        Instant now = Instant.now();
        assertThrows(NullPointerException.class, () -> new Transaction(null, FROM, TO, one, now));
        assertThrows(NullPointerException.class, () -> new Transaction(UUID.randomUUID(), null, TO, one, now));
        assertThrows(NullPointerException.class, () -> new Transaction(UUID.randomUUID(), FROM, null, one, now));
        assertThrows(NullPointerException.class, () -> new Transaction(UUID.randomUUID(), FROM, TO, null, now));
        assertThrows(NullPointerException.class, () -> new Transaction(UUID.randomUUID(), FROM, TO, one, null));
    }

    @Test
    void toStringTamIbanIcermez() {
        assertFalse(Transaction.of(FROM, TO, BigDecimal.ONE).toString().contains("0006100519786457841326"));
    }
}
