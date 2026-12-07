package com.securebank.core.exception;

import com.securebank.core.model.IbanMask;

/** Kapalı (CLOSED) hesapta işlem denendi. */
public class AccountClosedException extends BankingException {

    private static final long serialVersionUID = 1L;

    public AccountClosedException(String iban) {
        super("ACCOUNT_CLOSED", "Hesap kapalı: " + IbanMask.mask(iban));
    }
}
