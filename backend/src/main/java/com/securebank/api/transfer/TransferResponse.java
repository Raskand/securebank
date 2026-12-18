package com.securebank.api.transfer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.securebank.api.common.MoneyResponse;
import com.securebank.core.model.Transaction;
import java.util.UUID;

/**
 * Gün 17: dövizli transferde {@code amount} gönderilen (gönderen para birimi), {@code creditedAmount} alıcıya geçen
 * tutar, {@code fxRate} 1 birim gönderilen = fxRate birim alınan (string: BigDecimal hassasiyeti korunur).
 *
 * Transfer DTO'su (önyüz: {@code TransferSchema}). Önyüzde {@code PENDING_OTP} de tanımlı; backend Gün 17'ye kadar
 * sadece COMPLETED üretir (başarısız transfer kayıt değil, 4xx ProblemDetail).
 */
@JsonInclude(JsonInclude.Include.NON_NULL) // Gün 17: dövizsiz işlemde creditedAmount/fxRate alanları yok
public record TransferResponse(
        UUID id, String fromIban, String toIban, MoneyResponse amount, String status, String createdAt,
        MoneyResponse creditedAmount, String fxRate) {

    static TransferResponse from(Transaction tx) {
        return new TransferResponse(tx.id(), tx.fromIban(), tx.toIban(), MoneyResponse.from(tx.amount()),
                tx.status().name(), tx.createdAt().toString(),
                tx.credited() == null ? null : MoneyResponse.from(tx.credited()),
                tx.fxRate() == null ? null : tx.fxRate().toPlainString());
    }
}
