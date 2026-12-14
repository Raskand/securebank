package com.securebank.api.common;

import com.securebank.core.money.Money;

/**
 * Tutar JSON'da STRING: {@code {"amount": "125430.75", "currency": "TRY"}}.
 *
 * <p>Neden number değil? JavaScript'te tüm sayılar IEEE-754 double; {@code 0.1 + 0.2 !== 0.3}. JSON number olarak gelen
 * büyük ya da kuruşlu bir tutar önyüzde parse edilirken sessizce yuvarlanabilir. String, BigDecimal'in değerini birebir
 * taşır; önyüz onu number'a çevirmeden {@code Intl.NumberFormat} ile gösterir. {@code toPlainString()}: {@code 1E+3}
 * gibi bilimsel gösterim yok.
 */
public record MoneyResponse(String amount, String currency) {

    public static MoneyResponse from(Money money) {
        return new MoneyResponse(money.amount().toPlainString(), money.currency().getCurrencyCode());
    }
}
