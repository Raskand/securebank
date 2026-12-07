package com.securebank.core.exception;

import com.securebank.core.model.IbanMask;

public class AccountNotFoundException extends BankingException {

    private static final long serialVersionUID = 1L;

    public AccountNotFoundException(String iban) {
        super("ACCOUNT_NOT_FOUND", "Hesap bulunamadı: " + IbanMask.mask(iban));
    }
}
