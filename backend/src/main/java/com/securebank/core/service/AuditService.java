package com.securebank.core.service;

import com.securebank.core.model.IbanMask;
import com.securebank.core.model.Transaction;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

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
    private final Consumer<AuditEntry> sink;

    public AuditService() {
        this(Clock.systemUTC());
    }

    /** Bellek içi: kayıtlar {@link #entries()}'te (testler, Gün 1–9). */
    public AuditService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sink = entries::add;
    }

    /**
     * Gün 10: kayıtlar dışarıdaki bir hedefe yazılır (DB'deki {@code audit_logs}); bellekte TUTULMAZ. Spring singleton'ı
     * olunca bellek içi liste hiç küçülmeyen bir sızıntı olurdu. Çekirdek paket yine veritabanını bilmiyor: hedef bir
     * {@link Consumer}.
     */
    public AuditService(Clock clock, Consumer<AuditEntry> sink) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sink = Objects.requireNonNull(sink, "sink");
    }

    public void record(String action, Transaction tx) {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(tx, "tx");
        sink.accept(new AuditEntry(action, describe(tx), clock.instant()));
    }

    /** Maskeli özet: "TR33****1326 → TR56****3456 · 250.00 TRY · <id>". */
    String describe(Transaction tx) {
        return IbanMask.mask(tx.fromIban()) + " → " + IbanMask.mask(tx.toIban()) + " · " + tx.amount() + " · " + tx.id();
    }

    /** Sadece bellek içi kurulumda dolu; dış hedefle kurulduysa boş. */
    public List<AuditEntry> entries() {
        return List.copyOf(entries);
    }
}
