package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;

/** Para birimi bazında toplam (önyüz: {@code AccountSummarySchema}). Farklı para birimleri asla toplanmaz. */
public record AccountSummaryResponse(String currency, MoneyResponse total, int accountCount) {}
