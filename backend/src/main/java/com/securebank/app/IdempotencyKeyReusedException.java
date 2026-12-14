package com.securebank.app;

import com.securebank.core.exception.BankingException;

/**
 * Aynı Idempotency-Key farklı bir istekle geldi. Gün 10 (Gün 9 denetimi): önceden {@code ApiException} +
 * {@code HttpStatus}'tu; uygulama katmanı HTTP'yi bilmemeli. Durum kodunu (422) {@code ApiExceptionHandler} seçer.
 */
public final class IdempotencyKeyReusedException extends BankingException {

    private static final long serialVersionUID = 1L;

    public IdempotencyKeyReusedException() {
        super("IDEMPOTENCY_KEY_REUSED", "Bu Idempotency-Key farklı bir istekle kullanılmış.");
    }
}
