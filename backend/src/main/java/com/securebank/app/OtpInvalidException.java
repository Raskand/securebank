package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: kod yanlış. 422; kalan hak yanıtta ({@code remainingAttempts}). */
public final class OtpInvalidException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final int remainingAttempts;

    public OtpInvalidException(int remainingAttempts) {
        super("OTP_INVALID", "Onay kodu hatalı. Kalan deneme hakkı: " + remainingAttempts + ".");
        this.remainingAttempts = remainingAttempts;
    }

    public int remainingAttempts() {
        return remainingAttempts;
    }
}
