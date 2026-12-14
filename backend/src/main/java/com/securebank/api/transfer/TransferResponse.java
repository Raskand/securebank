package com.securebank.api.transfer;

import com.securebank.api.common.MoneyResponse;
import com.securebank.core.model.Transaction;
import java.util.UUID;

/**
 * Transfer DTO'su (önyüz: {@code TransferSchema}). Önyüzde {@code PENDING_OTP} de tanımlı; backend Gün 17'ye kadar
 * sadece COMPLETED üretir (başarısız transfer kayıt değil, 4xx ProblemDetail).
 */
public record TransferResponse(
        UUID id, String fromIban, String toIban, MoneyResponse amount, String status, String createdAt) {

    static TransferResponse from(Transaction tx) {
        return new TransferResponse(tx.id(), tx.fromIban(), tx.toIban(), MoneyResponse.from(tx.amount()),
                tx.status().name(), tx.createdAt().toString());
    }
}
