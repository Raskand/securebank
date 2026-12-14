package com.securebank.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Gün 10: {@code audit_logs}. Sadece eklenir (append-only); güncelleme ve silme yok. */
@Entity
@Table(name = "audit_logs")
class AuditLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // GENERATED ALWAYS AS IDENTITY
    private Long id;

    @Column(nullable = false, length = 50, updatable = false)
    private String action;

    @Column(length = 50, updatable = false)
    private String principal;

    @Column(nullable = false, length = 500, updatable = false)
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuditLogEntity() {}

    AuditLogEntity(String action, String principal, String detail, Instant createdAt) {
        this.action = action;
        this.principal = principal;
        this.detail = detail;
        this.createdAt = createdAt;
    }

    String getAction() {
        return action;
    }

    String getDetail() {
        return detail;
    }
}
