package com.securebank.api.account;

import com.securebank.api.common.MoneyResponse;
import com.securebank.app.DailyLimitPolicy.DailyLimit;

/** Gün 12: günlük limit durumu (önyüz: {@code AccountLimitsSchema}). {@code day}: Türkiye saatine göre bugün. */
public record LimitsResponse(String day, MoneyResponse dailyLimit, MoneyResponse usedToday,
        MoneyResponse remainingToday) {

    static LimitsResponse from(DailyLimit d) {
        return new LimitsResponse(d.day().toString(), MoneyResponse.from(d.limit()), MoneyResponse.from(d.used()),
                MoneyResponse.from(d.remaining()));
    }
}
