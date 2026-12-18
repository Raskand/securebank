package com.securebank.core.model;

/** İşlem durumu. Önyüzdeki {@code TransactionStatusSchema} ile birebir aynı. */
public enum TransactionStatus {
    PENDING,
    /** Gün 17: 10.000 TL üstü, para henüz hareket etmedi, SMS kodu bekleniyor */
    PENDING_OTP,
    COMPLETED,
    FAILED,
    /** Gün 17: OTP 3 kez hatalı girildi ya da onay anında kurallar artık sağlanmıyor, para hareket etmedi */
    CANCELLED
}
