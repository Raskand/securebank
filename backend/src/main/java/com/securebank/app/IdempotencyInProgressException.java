package com.securebank.app;

import com.securebank.core.exception.BankingException;

/**
 * Gün 17: aynı Idempotency-Key ile ilk istek hâlâ işleniyor ve bekleme süresi doldu. 409: istemci biraz sonra AYNI
 * anahtarla tekrar denesin; ilk istek bittiyse sonucunu alır.
 */
public final class IdempotencyInProgressException extends BankingException {

    private static final long serialVersionUID = 1L;

    public IdempotencyInProgressException() {
        super("IDEMPOTENCY_IN_PROGRESS", "Bu işlem hâlâ işleniyor. Biraz sonra aynı istekle tekrar deneyin.");
    }
}
