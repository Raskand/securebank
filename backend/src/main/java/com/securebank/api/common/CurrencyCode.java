package com.securebank.api.common;

import java.util.Currency;

/**
 * API'nin kabul ettiği para birimleri (önyüzdeki {@code CurrencySchema} ile birebir). {@code java.util.Currency}
 * yerine enum: "XAU" ya da "BTC" gibi geçerli ISO kodları da Jackson'da sorunsuz parse olurdu; enum'da bilinmeyen
 * değer daha JSON okunurken 400 olur.
 */
public enum CurrencyCode {
    TRY,
    USD,
    EUR;

    public Currency toCurrency() {
        return Currency.getInstance(name());
    }
}
