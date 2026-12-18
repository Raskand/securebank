package com.securebank.app;

import com.securebank.core.exception.BankingException;
import java.time.Duration;

/** Gün 17: kullanıcı dakikalık transfer deneme sınırını aştı. 429 + {@code Retry-After}. */
public final class TooManyTransfersException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final transient Duration retryAfter;

    public TooManyTransfersException(Duration retryAfter) {
        super("TOO_MANY_REQUESTS", "Çok fazla işlem denemesi, lütfen bir dakika bekleyin.");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
