package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;
import com.securebank.app.AccountApplicationService.StatementSummary;
import java.util.List;

/**
 * Ekstre özeti (önyüz: {@code StatementSchema}). Toplamlar ve en yüksek 5 işlem SADECE {@code COMPLETED} işlemlerden
 * (Gün 4 denetimi). Gün 12 (Gün 11 denetimi): aralıktaki tüm işlemlerin listesi yanıttan çıktı; hareketler sayfalı
 * {@code GET /transactions} uç noktasında. Toplamları veritabanı hesaplıyor.
 */
public record StatementResponse(
        String iban,
        String from,
        String to,
        MoneyResponse totalIncoming,
        MoneyResponse totalOutgoing,
        List<TransactionResponse> topTransactions) {

    public static StatementResponse from(StatementSummary s) {
        return new StatementResponse(s.iban(), s.from().toString(), s.to().toString(),
                MoneyResponse.from(s.totalIncoming()), MoneyResponse.from(s.totalOutgoing()),
                s.topTransactions().stream().map(TransactionResponse::from).toList());
    }
}
