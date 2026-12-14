package com.securebank.app;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/**
 * Yeni hesap için TR IBAN üretir: TR + 2 kontrol hanesi + 5 banka kodu + 1 rezerv (0) + 16 hesap no.
 * Kontrol hanesi ISO 13616 mod-97: ülke kodu ve "00" sona alınır, harfler sayıya çevrilir (T=29, R=27),
 * {@code 98 − (sayı mod 97)}.
 *
 * <p>{@link SecureRandom}: hesap numaraları tahmin edilebilir olmasın (ardışık numara = hesap sayımı ve IBAN tahmini).
 */
@Component
public class IbanGenerator {

    static final String BANK_CODE = "00061";

    private final RandomGenerator random;

    public IbanGenerator() {
        this(new SecureRandom());
    }

    IbanGenerator(RandomGenerator random) {
        this.random = random;
    }

    public String next() {
        var account = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            account.append(random.nextInt(10));
        }
        String bban = BANK_CODE + "0" + account;
        int check = 98 - new BigInteger(bban + "292700").mod(BigInteger.valueOf(97)).intValue();
        return "TR%02d%s".formatted(check, bban);
    }

    /** ISO 13616 doğrulaması: yeniden düzenlenmiş sayı mod 97 = 1. */
    public static boolean isValid(String iban) {
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        var digits = new StringBuilder();
        for (char c : rearranged.toCharArray()) {
            digits.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }
        return new BigInteger(digits.toString()).mod(BigInteger.valueOf(97)).intValue() == 1;
    }
}
