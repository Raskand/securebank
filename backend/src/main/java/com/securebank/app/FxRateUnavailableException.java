package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: kur servisine ulaşılamadı ya da çift için kur yok. 503: dövizli işlem şu an yapılamaz, sonra denenir. */
public final class FxRateUnavailableException extends BankingException {

    private static final long serialVersionUID = 1L;

    public FxRateUnavailableException(String from, String to, Throwable cause) {
        super("FX_RATE_UNAVAILABLE", "Şu an " + from + "/" + to + " kuru alınamıyor. Lütfen biraz sonra tekrar deneyin.");
        initCause(cause);
    }
}
