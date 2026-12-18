package com.securebank.api.transfer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.securebank.api.common.MoneyResponse;
import com.securebank.app.OtpService;
import com.securebank.core.model.Transaction;
import java.util.UUID;

/**
 * Gün 17: dövizli transferde {@code amount} gönderilen (gönderen para birimi), {@code creditedAmount} alıcıya geçen
 * tutar, {@code fxRate} 1 birim gönderilen = fxRate birim alınan (string: BigDecimal hassasiyeti korunur).
 *
 * Transfer DTO'su (önyüz: {@code TransferSchema}). Gün 17: 10.000 TL üstü {@code PENDING_OTP} (202), onay sonrası
 * {@code COMPLETED}, 3 hatalı kodda {@code CANCELLED}. Başarısız transfer kayıt değil, 4xx ProblemDetail.
 */
@JsonInclude(JsonInclude.Include.NON_NULL) // Gün 17: dövizsiz işlemde creditedAmount/fxRate alanları yok
public record TransferResponse(
        UUID id, String fromIban, String toIban, MoneyResponse amount, String status, String createdAt,
        MoneyResponse creditedAmount, String fxRate, Long otpExpiresInSeconds, Integer otpRemainingAttempts) {

    static TransferResponse from(Transaction tx) {
        return from(tx, null);
    }

    /** Gün 17: onay bekleyen işlemde kodun kalan süresi (sn) ve kalan deneme hakkı; diğerlerinde alanlar yok. */
    static TransferResponse from(Transaction tx, OtpService.OtpStatus otp) {
        return new TransferResponse(tx.id(), tx.fromIban(), tx.toIban(), MoneyResponse.from(tx.amount()),
                tx.status().name(), tx.createdAt().toString(),
                tx.credited() == null ? null : MoneyResponse.from(tx.credited()),
                tx.fxRate() == null ? null : tx.fxRate().toPlainString(),
                otp == null ? null : otp.expiresInSeconds(), otp == null ? null : otp.remainingAttempts());
    }
}
