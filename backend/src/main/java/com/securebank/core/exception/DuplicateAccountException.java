package com.securebank.core.exception;

import com.securebank.core.model.IbanMask;

/** Aynı IBAN ile ikinci hesap (Gün 3 kuralı). */
public class DuplicateAccountException extends BankingException {

    private static final long serialVersionUID = 1L;

    public DuplicateAccountException(String iban) {
        super("DUPLICATE_ACCOUNT", "Bu IBAN ile kayıtlı bir hesap zaten var: " + IbanMask.mask(iban));
    }
}
