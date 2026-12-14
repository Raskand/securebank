package com.securebank.api.common;

import org.springframework.http.HttpStatus;

/**
 * Alan (domain) kuralı olmayan, HTTP'ye özgü hatalar (ör. eksik Idempotency-Key). Domain hataları
 * {@code BankingException}'da kalır; çekirdek paket HTTP durum kodlarını bilmez.
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
