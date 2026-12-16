package com.securebank.app;

import com.securebank.core.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

/**
 * Gün 14 refactor: DB'den gelen {@code NUMERIC} toplamları {@link Money}'ye çevirme, tek yerde. Önce aynı satır
 * ({@code Money.of(x.setScale(2).toPlainString(), currency)}) üç yerde tekrarlanıyordu.
 *
 * <p>Ölçek para biriminin kuruş hanesi ({@link Currency#getDefaultFractionDigits()}, TRY/USD/EUR için 2).
 * {@link RoundingMode#UNNECESSARY}: DB'deki tutarlar zaten 2 haneli ({@code NUMERIC(19,2)}); daha fazla hane gelirse bu
 * bir hata, sessizce yuvarlamak yerine {@code ArithmeticException} ile görünür olsun.
 */
final class Amounts {

    private Amounts() {
    }

    static Money money(BigDecimal value, Currency currency) {
        return Money.of(value.setScale(currency.getDefaultFractionDigits(), RoundingMode.UNNECESSARY).toPlainString(),
                currency);
    }
}
