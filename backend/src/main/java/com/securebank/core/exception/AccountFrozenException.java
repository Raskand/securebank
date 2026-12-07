package com.securebank.core.exception;

import com.securebank.core.model.IbanMask;

/** Bloke (FROZEN) hesapta para hareketi ya da kapatma denendi. */
public class AccountFrozenException extends BankingException {

    private static final long serialVersionUID = 1L;

    public AccountFrozenException(String iban) {
        super("ACCOUNT_FROZEN", "Hesap bloke: " + IbanMask.mask(iban));
    }
}
