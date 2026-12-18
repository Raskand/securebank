package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: onay bekleyen bir işlem değil (ör. OTP gerektirmeyen tamamlanmış işlem). 409. */
public final class TransferNotPendingException extends BankingException {

    private static final long serialVersionUID = 1L;

    public TransferNotPendingException() {
        super("TRANSFER_NOT_PENDING", "Bu transfer onay beklemiyor.");
    }
}
