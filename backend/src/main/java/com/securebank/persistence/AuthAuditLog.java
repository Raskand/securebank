package com.securebank.persistence;

import java.time.Clock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 13: her giriş denemesi {@code audit_logs}'a. {@code REQUIRES_NEW}: kayıt, çağıranın transaction'ından bağımsız
 * commit edilir; başarısız bir giriş (istisna) audit kaydını geri ALMAZ. Şifre ASLA yazılmaz; kullanıcı adı yazılır
 * (olmayan bir ad da: deneme tespiti için), en fazla 50 karakter.
 */
@Component
public class AuthAuditLog {

    private final AuditLogJpaRepository logs;
    private final Clock clock;

    AuthAuditLog(AuditLogJpaRepository logs, Clock clock) {
        this.logs = logs;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String username, String detail) {
        String principal = username == null ? null : username.length() > 50 ? username.substring(0, 50) : username;
        logs.save(new AuditLogEntity(action, principal, detail, clock.instant()));
    }
}
