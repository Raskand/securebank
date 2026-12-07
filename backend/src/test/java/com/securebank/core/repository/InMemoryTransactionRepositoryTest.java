package com.securebank.core.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryTransactionRepositoryTest {

    private static final String A = "TR330006100519786457841326";
    private static final String B = "TR560001001234567890123456";
    private static final String C = "TR120004600011888000012345";

    private static Transaction tx(String from, String to, String at) {
        return new Transaction(UUID.randomUUID(), from, to, Money.of("1", "TRY"), TransactionStatus.COMPLETED,
                Instant.parse(at));
    }

    @Test
    void ibanaGoreEnYenidenEskiye() {
        InMemoryTransactionRepository repo = new InMemoryTransactionRepository();
        Transaction old = repo.save(tx(A, B, "2026-11-01T10:00:00Z"));
        Transaction newest = repo.save(tx(B, A, "2026-12-01T10:00:00Z"));
        Transaction middle = repo.save(tx(A, C, "2026-11-15T10:00:00Z"));
        repo.save(tx(B, C, "2026-12-05T10:00:00Z")); // A ile ilgisiz

        assertEquals(List.of(newest, middle, old), repo.findByIban(A));
    }

    @Test
    void ayniAndaOlusanIslemlerDeterministikSiralanir() {
        InMemoryTransactionRepository repo = new InMemoryTransactionRepository();
        Transaction t1 = repo.save(tx(A, B, "2026-12-01T10:00:00Z"));
        Transaction t2 = repo.save(tx(A, B, "2026-12-01T10:00:00Z"));
        List<Transaction> first = repo.findByIban(A);
        assertEquals(first, repo.findByIban(A));
        assertEquals(2, first.size());
        assertEquals(t1.id().compareTo(t2.id()) < 0 ? t1 : t2, first.get(0));
    }

    @Test
    void findAllDeEnYenidenEskiye() {
        InMemoryTransactionRepository repo = new InMemoryTransactionRepository();
        Transaction old = repo.save(tx(A, B, "2026-11-01T10:00:00Z"));
        Transaction newest = repo.save(tx(B, C, "2026-12-05T10:00:00Z"));
        Transaction middle = repo.save(tx(C, A, "2026-11-20T10:00:00Z"));

        // Ekleme sırası (old, newest, middle) DEĞİL, zaman sırası
        assertEquals(List.of(newest, middle, old), repo.findAll());
    }

    @Test
    void boslukluVeKucukHarfIbanIleDeBulunur() {
        InMemoryTransactionRepository repo = new InMemoryTransactionRepository();
        Transaction t = repo.save(tx(A, B, "2026-11-01T10:00:00Z"));

        assertEquals(List.of(t), repo.findByIban("tr33 0006 1005 1978 6457 8413 26"));
    }

    @Test
    void nullIbanIleAramaNpe() {
        InMemoryTransactionRepository repo = new InMemoryTransactionRepository();
        assertThrows(NullPointerException.class, () -> repo.findByIban(null));
    }
}
