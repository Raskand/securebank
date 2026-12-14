package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;
import com.securebank.core.statement.Statement;
import java.util.List;

/**
 * Ekstre DTO'su (önyüz: {@code StatementSchema}). Toplamlar ve en yüksek 5 işlem SADECE {@code COMPLETED}
 * işlemlerden hesaplanır (Gün 4 denetimi); liste ise tüm durumları içerir.
 */
public record StatementResponse(
        String iban,
        String from,
        String to,
        List<TransactionResponse> transactions,
        MoneyResponse totalIncoming,
        MoneyResponse totalOutgoing,
        List<TransactionResponse> topTransactions) {

    public static StatementResponse from(Statement s) {
        return new StatementResponse(s.iban(), s.from().toString(), s.to().toString(),
                s.transactions().stream().map(TransactionResponse::from).toList(),
                MoneyResponse.from(s.totalIncoming()), MoneyResponse.from(s.totalOutgoing()),
                s.topTransactions().stream().map(TransactionResponse::from).toList());
    }
}
