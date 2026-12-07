package com.securebank.core.exception;

import com.securebank.core.model.IbanMask;

/** Bakiye yetersiz. (Bakiye miktarı mesaja yazılmaz: log'a hesap bakiyesi sızmasın.) */
public class InsufficientBalanceException extends BankingException {

    private static final long serialVersionUID = 1L;

    public InsufficientBalanceException(String iban) {
        super("INSUFFICIENT_BALANCE", "Yetersiz bakiye: " + IbanMask.mask(iban));
    }
}
