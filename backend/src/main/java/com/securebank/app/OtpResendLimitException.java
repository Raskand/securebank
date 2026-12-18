package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: bir işlem için en çok 3 kod gönderilir. 429. */
public final class OtpResendLimitException extends BankingException {

    private static final long serialVersionUID = 1L;

    public OtpResendLimitException() {
        super("OTP_RESEND_LIMIT", "Bu işlem için çok fazla kod istendi. Transferi yeniden başlatın.");
    }
}
