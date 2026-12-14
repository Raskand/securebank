package com.securebank.api.common;

import com.securebank.core.money.Money;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * İstekteki tutar. JSON'da string gelir ({@code "125.50"}); Jackson onu doğrudan {@link BigDecimal}'e çevirir
 * (double'a uğramadan). {@code @Digits(fraction = 2)}: 3 haneli kuruş daha doğrulamada reddedilir.
 */
public record MoneyRequest(
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal amount,
        @NotNull CurrencyCode currency) {

    public Money toMoney() {
        return Money.of(amount.toPlainString(), currency.toCurrency());
    }
}
