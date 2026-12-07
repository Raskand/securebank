package com.securebank.core.model;

/**
 * IBAN maskeleme: log'lara, exception mesajlarına ve {@code toString}'e TAM IBAN yazılmaz.
 * IBAN tek başına sır değildir ama kişisel veridir (KVKK); log'lar geniş bir kitleye açıktır ve uzun süre saklanır.
 * Biçim: ilk 4 + **** + son 4 → {@code TR33****1326}. Önyüzdeki {@code maskIban} ile aynı fikir.
 */
public final class IbanMask {

    private IbanMask() {}

    public static String mask(String iban) {
        if (iban == null || iban.length() <= 8) {
            return "****";
        }
        return iban.substring(0, 4) + "****" + iban.substring(iban.length() - 4);
    }
}
