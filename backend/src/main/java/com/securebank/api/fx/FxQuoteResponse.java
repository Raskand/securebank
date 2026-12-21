package com.securebank.api.fx;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.securebank.api.common.MoneyResponse;

/**
 * Gün 17: kur önizlemesi. {@code rate} string (BigDecimal hassasiyeti korunur, Gün 9 tutar sözleşmesiyle aynı);
 * tutar verildiyse {@code amount} ve karşılığı {@code converted}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FxQuoteResponse(String from, String to, String rate, String rateDate, MoneyResponse amount,
        MoneyResponse converted, Boolean stale) {

    /**
     * Gün 19: kur servisi erişilemezken son başarılı kur döndüyse {@code true}; taze kurda alan yok (NON_NULL). Önyüz
     * kullanıcıya "son bilinen kur" diyebilir.
     */
    public static Boolean staleFlag(boolean fallback) {
        return fallback ? Boolean.TRUE : null;
    }
}
