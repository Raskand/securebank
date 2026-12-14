package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;
import com.securebank.core.model.Transaction;
import java.util.UUID;

/** İşlem DTO'su (önyüz: {@code TransactionSchema}). Tarih ISO-8601 UTC string: {@code 2026-12-10T09:15:00Z}. */
public record TransactionResponse(
        UUID id, String fromIban, String toIban, MoneyResponse amount, String status, String createdAt) {

    public static TransactionResponse from(Transaction tx) {
        return new TransactionResponse(tx.id(), tx.fromIban(), tx.toIban(), MoneyResponse.from(tx.amount()),
                tx.status().name(), tx.createdAt().toString());
    }
}
