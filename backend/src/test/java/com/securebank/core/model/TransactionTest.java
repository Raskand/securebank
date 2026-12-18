package com.securebank.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.securebank.core.money.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Transaction bir muhasebe kaydı: geçersiz kayıt hiç oluşamamalı. Gün 2: record + Money. */
class TransactionTest {

    private static final String FROM = "TR330006100519786457841326";
    private static final String TO = "TR560001001234567890123456";
    private static final Money ONE = Money.of("1", "TRY");

    @Test
    void gecerliKayitOlusur() {
        Transaction tx = Transaction.completed(FROM, TO, Money.of("12.5", "TRY"));
        assertEquals(Money.of("12.50", "TRY"), tx.amount());
        assertEquals(TransactionStatus.COMPLETED, tx.status());
    }

    @Test
    void sifirTutarReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> Transaction.completed(FROM, TO, Money.zero(ONE.currency())));
    }

    @Test
    void nullAlanlarReddedilir() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        TransactionStatus ok = TransactionStatus.COMPLETED;
        assertThrows(NullPointerException.class, () -> new Transaction(null, FROM, TO, ONE, ok, now));
        assertThrows(NullPointerException.class, () -> new Transaction(id, null, TO, ONE, ok, now));
        assertThrows(NullPointerException.class, () -> new Transaction(id, FROM, null, ONE, ok, now));
        assertThrows(NullPointerException.class, () -> new Transaction(id, FROM, TO, null, ok, now));
        assertThrows(NullPointerException.class, () -> new Transaction(id, FROM, TO, ONE, null, now));
        assertThrows(NullPointerException.class, () -> new Transaction(id, FROM, TO, ONE, ok, null));
    }

    @Test
    void recordEqualsTumAlanlaraBakar() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Transaction a = new Transaction(id, FROM, TO, Money.of("10.0", "TRY"), TransactionStatus.COMPLETED, now);
        Transaction b = new Transaction(id, FROM, TO, Money.of("10.00", "TRY"), TransactionStatus.COMPLETED, now);
        // Money scale'i normalize ettiği için 10.0 ve 10.00 aynı kayıt sayılır (Gün 1 denetiminin 1. sorusu)
        assertEquals(a, b);
    }

    @Test
    void toStringTamIbanIcermez() {
        assertFalse(Transaction.completed(FROM, TO, ONE).toString().contains("0006100519786457841326"));
    }

    // ---- Gün 17: dövizli işlem ----

    @Test
    void dovizliIslemdeAliciKarsiTutariGonderenGonderilenTutariGorur() {
        Transaction tx = Transaction.completedConverted(FROM, TO, Money.of("100", "USD"), Money.of("3450", "TRY"),
                new java.math.BigDecimal("34.5"), null, Instant.now());

        assertEquals(Money.of("100.00", "USD"), tx.amountFor(FROM));
        assertEquals(Money.of("3450.00", "TRY"), tx.amountFor("tr56 0001 0012 3456 7890 1234 56")); // kanonik IBAN
    }

    @Test
    void karsiTutarVeKurBirlikteOlmali() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(UUID.randomUUID(), FROM, TO,
                Money.of("1", "USD"), TransactionStatus.COMPLETED, Instant.now(), null, Money.of("34", "TRY"), null));
    }

    @Test
    void karsiTutarAyniParaBirimindeOlamaz() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(UUID.randomUUID(), FROM, TO, ONE,
                TransactionStatus.COMPLETED, Instant.now(), null, ONE, java.math.BigDecimal.ONE));
    }

    @Test
    void durumDegisinceDigerAlanlarAyni() {
        Transaction tx = Transaction.completed(FROM, TO, ONE);
        Transaction failed = tx.withStatus(TransactionStatus.FAILED);
        assertEquals(tx.id(), failed.id());
        assertEquals(TransactionStatus.FAILED, failed.status());
    }
}
