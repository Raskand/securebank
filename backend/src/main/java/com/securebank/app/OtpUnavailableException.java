package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: OTP altyapısı (Redis) şu an çalışmıyor. 503; fail-closed: kod doğrulanamıyorsa transfer onaylanmaz. */
public final class OtpUnavailableException extends BankingException {

    private static final long serialVersionUID = 1L;

    public OtpUnavailableException(Throwable cause) {
        super("OTP_UNAVAILABLE", "Onay kodu servisi şu an kullanılamıyor. Lütfen biraz sonra tekrar deneyin.");
        initCause(cause);
    }
}
