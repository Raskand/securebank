package com.securebank.notification;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.UUID;

/**
 * Gün 18: bank-service'in {@code TransferCompleted} olayının BU servisteki karşılığı. Sınıf paylaşılmaz (ortak jar
 * iki servisi aynı anda deploy etmeye zorlar); sözleşme {@code contract/events/transfer-completed.json}.
 * Bilinmeyen alanlar yok sayılır: üretici yeni alan eklerse bu servis kırılmaz (geriye uyumlu evrim).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TransferCompleted(UUID eventId, UUID transferId, String fromIban, String toIban, String amount,
        String currency, Instant completedAt, String creditedAmount, String creditedCurrency) {

    /** Gün 19: döviz transferinde alıcı hesaba geçen tutar (isteğe bağlı; aynı para biriminde null). */
    boolean isConverted() {
        return creditedAmount != null && creditedCurrency != null;
    }

    boolean isComplete() {
        return eventId != null && transferId != null && fromIban != null && toIban != null && amount != null
                && currency != null && completedAt != null;
    }
}
