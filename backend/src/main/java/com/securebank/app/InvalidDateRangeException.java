package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Ekstre/hareket sorgusunda başlangıç > bitiş (400; eşlemeyi {@code ApiExceptionHandler} yapar). */
public final class InvalidDateRangeException extends BankingException {

    private static final long serialVersionUID = 1L;

    public InvalidDateRangeException() {
        super("INVALID_DATE_RANGE", "Başlangıç tarihi bitiş tarihinden sonra olamaz.");
    }
}
