package com.securebank.api.account;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.securebank.api.common.MoneyResponse;
import com.securebank.core.model.Transaction;
import java.util.UUID;

/** İşlem DTO'su (önyüz: {@code TransactionSchema}). Tarih ISO-8601 UTC string: {@code 2026-12-10T09:15:00Z}. */
@JsonInclude(JsonInclude.Include.NON_NULL) // açıklama yoksa alan hiç yazılmaz: önyüzde `z.string().optional()`, null değil
public record TransactionResponse(
        UUID id, String fromIban, String toIban, MoneyResponse amount, String status, String createdAt,
        String description, MoneyResponse creditedAmount, String fxRate) {

    /** Gün 17: dövizli işlemde alıcıya geçen tutar ve kur (aynı para biriminde alanlar yok). */
    public static TransactionResponse from(Transaction tx) {
        return new TransactionResponse(tx.id(), tx.fromIban(), tx.toIban(), MoneyResponse.from(tx.amount()),
                tx.status().name(), tx.createdAt().toString(), tx.description(),
                tx.credited() == null ? null : MoneyResponse.from(tx.credited()),
                tx.fxRate() == null ? null : tx.fxRate().toPlainString());
    }
}
