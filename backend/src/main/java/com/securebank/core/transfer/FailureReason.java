package com.securebank.core.transfer;

/** Transferin neden başarısız olduğu. Önyüzdeki {@code FailureReasonSchema} ile birebir aynı. */
public enum FailureReason {
    SAME_ACCOUNT,
    CURRENCY_MISMATCH,
    INSUFFICIENT_BALANCE,
    ACCOUNT_NOT_ACTIVE,
    INVALID_AMOUNT
}
