package com.securebank.core.transfer;

/** Transferin neden başarısız olduğu. Önyüzdeki {@code FailureReasonSchema} ile birebir aynı. */
public enum FailureReason {
    SAME_ACCOUNT,
    CURRENCY_MISMATCH,
    INSUFFICIENT_BALANCE,
    ACCOUNT_NOT_ACTIVE,
    INVALID_AMOUNT,
    /** Gün 12: hesabın günlük transfer limiti aşılıyor (kontrol veritabanı fonksiyonu ile, satır kilidi altında). */
    DAILY_LIMIT_EXCEEDED
}
