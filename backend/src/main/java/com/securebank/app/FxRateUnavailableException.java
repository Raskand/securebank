package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: kur servisine ulaşılamadı ya da çift için kur yok. 503: dövizli işlem şu an yapılamaz, sonra denenir. */
public final class FxRateUnavailableException extends BankingException {

    private static final long serialVersionUID = 1L;

    /** Gün 19: kaynak servisin arızası mı (bağlantı, zaman aşımı) yoksa "bu kur yok" cevabı mı. */
    private final boolean technical;

    public FxRateUnavailableException(String from, String to, Throwable cause) {
        this(from, to, cause, true);
    }

    public FxRateUnavailableException(String from, String to, Throwable cause, boolean technical) {
        super("FX_RATE_UNAVAILABLE", "Şu an " + from + "/" + to + " kuru alınamıyor. Lütfen biraz sonra tekrar deneyin.");
        initCause(cause);
        this.technical = technical;
    }

    public boolean isTechnical() {
        return technical;
    }
}
