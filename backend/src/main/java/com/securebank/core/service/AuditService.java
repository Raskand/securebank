package com.securebank.core.service;

import com.securebank.core.model.IbanMask;
import com.securebank.core.model.Transaction;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Denetim kaydı (audit log): kim, ne zaman, hangi parayı nereye gönderdi. Bankacılıkta yasal zorunluluk.
 *
 * <p>Bugün bellek içi bir liste; Gün 15'te ayrı bir tabloya / olay akışına yazılacak. Kayıtta IBAN MASKELİ:
 * audit log'ları geniş bir ekip okur ve uzun süre saklanır.
 *
 * <p>Sınıf {@code final} DEĞİL ve metotlar gerçek iş yapıyor: Gün 6'da Mockito {@code spy} ile "gerçek metot çalışsın,
 * ama çağrıldığını da doğrulayayım" örneği bu sınıf üzerinden gösteriliyor.
 */
public class AuditService {

    public record AuditEntry(String action, String detail, Instant at) {}

    private final List<AuditEntry> entries = new CopyOnWriteArrayList<>(); // okuma çok, yazma az; thread-safe
    private final Clock clock;

    public AuditService() {
        this(Clock.systemUTC());
    }

    public AuditService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public void record(String action, Transaction tx) {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(tx, "tx");
        entries.add(new AuditEntry(action, describe(tx), clock.instant()));
    }

    /** Maskeli özet: "TR33****1326 → TR56****3456 · 250.00 TRY · <id>". */
    String describe(Transaction tx) {
        return IbanMask.mask(tx.fromIban()) + " → " + IbanMask.mask(tx.toIban()) + " · " + tx.amount() + " · " + tx.id();
    }

    public List<AuditEntry> entries() {
        return List.copyOf(entries);
    }
}
