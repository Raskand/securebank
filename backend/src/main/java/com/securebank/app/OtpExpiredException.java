package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: kodun süresi doldu (3 dk). 410: yeni kod istenebilir ({@code POST /api/transfers/{id}/otp}). */
public final class OtpExpiredException extends BankingException {

    private static final long serialVersionUID = 1L;

    public OtpExpiredException() {
        super("OTP_EXPIRED", "Onay kodunun süresi doldu. Yeni kod isteyin.");
    }
}
