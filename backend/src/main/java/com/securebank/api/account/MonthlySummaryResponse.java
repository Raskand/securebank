package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;

/** Gün 12: aylık özet (procedure çıktısı; önyüz: {@code MonthlySummarySchema}). {@code month}: YYYY-MM. */
public record MonthlySummaryResponse(String iban, String month, MoneyResponse totalIncoming,
        MoneyResponse totalOutgoing, int transactionCount) {}
