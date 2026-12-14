package com.securebank.core.exception;

import com.securebank.core.model.IbanMask;
import com.securebank.core.money.Money;
import com.securebank.core.transfer.FailureReason;

/** Gün 12: transfer, hesabın günlük limitini aşıyor. {@code code()} = {@link FailureReason#DAILY_LIMIT_EXCEEDED}. */
public final class DailyLimitExceededException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final transient Money limit;
    private final transient Money remaining;

    public DailyLimitExceededException(String iban, Money limit, Money remaining) {
        super(FailureReason.DAILY_LIMIT_EXCEEDED.name(),
                "Günlük transfer limiti aşılıyor (" + IbanMask.mask(iban) + "): bugün kalan " + remaining
                        + ", günlük limit " + limit);
        this.limit = limit;
        this.remaining = remaining;
    }

    public Money limit() {
        return limit;
    }

    public Money remaining() {
        return remaining;
    }
}
