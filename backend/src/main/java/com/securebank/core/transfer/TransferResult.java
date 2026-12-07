package com.securebank.core.transfer;

import com.securebank.core.model.Transaction;
import java.util.Objects;

/**
 * Transfer sonucu: ya {@link Success} ya {@link Failed}, başka bir şey OLAMAZ.
 *
 * <p>{@code sealed ... permits}: bu arayüzü sadece listelenen tipler uygulayabilir. Derleyici bütün alt tipleri
 * bildiği için {@code switch} ifadesinde {@code default} yazmadan "her durumu ele aldın mı?" kontrolü yapar
 * (exhaustiveness). Yeni bir sonuç tipi eklenirse onu ele almayan her switch DERLENMEZ.
 *
 * <p>TS karşılığı: discriminated union ({@code { kind: 'success' } | { kind: 'failed' }}) + {@code never} kontrolü.
 */
public sealed interface TransferResult permits TransferResult.Success, TransferResult.Failed {

    /** Başarılı transfer: oluşan işlemi taşır. */
    record Success(Transaction transaction) implements TransferResult {
        public Success {
            Objects.requireNonNull(transaction, "transaction");
        }
    }

    /** Başarısız transfer: sebep (makinenin okuyacağı) + mesaj (insanın okuyacağı). */
    record Failed(FailureReason reason, String message) implements TransferResult {
        public Failed {
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(message, "message");
        }
    }

    default boolean isSuccess() {
        return this instanceof Success;
    }
}
