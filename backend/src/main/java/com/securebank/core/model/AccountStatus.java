package com.securebank.core.model;

/**
 * Hesap durumu. Önyüzdeki {@code AccountStatusSchema} (frontend/src/domain/account.ts) ile BİREBİR aynı olmalı;
 * yeni bir değer eklenirse önyüzdeki sözleşme testi kırılır.
 */
public enum AccountStatus {
    /** Para çekilebilir ve yatırılabilir. */
    ACTIVE,
    /** Bloke: hiçbir para hareketi yapılamaz (ör. şüpheli işlem, mahkeme kararı). */
    FROZEN,
    /** Kapalı: geri açılamaz. */
    CLOSED;

    public boolean allowsTransactions() {
        return this == ACTIVE;
    }
}
