package com.securebank.persistence;

import com.securebank.core.service.AuditService.AuditEntry;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 10: {@code AuditService} kayıtlarını {@code audit_logs}'a yazar. Transfer içinde çağrıldığında aynı
 * transaction'a katılır: transfer geri alınırsa "transfer yapıldı" kaydı da geri alınır (yalan kayıt kalmaz).
 */
@Component
public class AuditLogWriter implements Consumer<AuditEntry> {

    private final AuditLogJpaRepository logs;

    AuditLogWriter(AuditLogJpaRepository logs) {
        this.logs = logs;
    }

    @Override
    @Transactional
    public void accept(AuditEntry entry) {
        logs.save(new AuditLogEntity(entry.action(), null, entry.detail(), entry.at()));
    }
}
