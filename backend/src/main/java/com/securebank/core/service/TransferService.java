package com.securebank.core.service;

import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.money.Money;
import com.securebank.core.transfer.FailureReason;
import com.securebank.core.transfer.TransferResult;
import java.util.Objects;

/**
 * Transfer iş kuralları. Gün 2: beklenen iş hataları (yetersiz bakiye vb.) exception değil {@link TransferResult.Failed}
 * olarak DÖNER. Neden? Bunlar "istisnai" değil, olağan iş sonuçlarıdır; çağıran tarafı derleyici zoruyla ele alır.
 * (Gün 4'te exception hiyerarşisi gelecek; ikisinin ne zaman tercih edileceği orada tartışılacak.)
 */
public class TransferService {

    public TransferResult transfer(Account from, Account to, Money amount) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(amount, "amount");

        if (from.equals(to)) {
            return failed(FailureReason.SAME_ACCOUNT, "Aynı hesaba transfer yapılamaz");
        }
        if (!amount.isPositive()) {
            return failed(FailureReason.INVALID_AMOUNT, "Tutar sıfırdan büyük olmalı");
        }
        if (!from.getCurrency().equals(to.getCurrency()) || !from.getCurrency().equals(amount.currency())) {
            return failed(FailureReason.CURRENCY_MISMATCH, "Para birimleri uyuşmuyor");
        }
        if (!from.getStatus().allowsTransactions() || !to.getStatus().allowsTransactions()) {
            return failed(FailureReason.ACCOUNT_NOT_ACTIVE, "Hesaplardan biri işleme kapalı");
        }
        if (!from.canWithdraw(amount)) {
            return failed(FailureReason.INSUFFICIENT_BALANCE, "Yetersiz bakiye");
        }

        // Tüm kontroller geçti: iki hesap da değişir ya da hiçbiri (tek thread için; çok thread Gün 5).
        from.withdraw(amount);
        to.deposit(amount);
        return new TransferResult.Success(Transaction.completed(from.getIban(), to.getIban(), amount));
    }

    private static TransferResult failed(FailureReason reason, String message) {
        return new TransferResult.Failed(reason, message);
    }

    /**
     * Sonucu kullanıcı mesajına çevirir: switch pattern matching + record pattern (Java 21).
     * {@code default} YOK: sealed interface sayesinde derleyici iki durumun da ele alındığını bilir.
     */
    public static String describe(TransferResult result) {
        return switch (result) {
            case TransferResult.Success(Transaction tx) ->
                    "Başarılı: " + tx.amount() + " gönderildi (işlem " + tx.id() + ")";
            case TransferResult.Failed(FailureReason reason, String message) ->
                    "Başarısız [" + reason + "]: " + message + " · " + hint(reason);
        };
    }

    /** Enum üzerinde exhaustive switch expression: yeni bir FailureReason eklenirse burası derlenmez. */
    static String hint(FailureReason reason) {
        return switch (reason) {
            case SAME_ACCOUNT -> "Farklı bir alıcı seç.";
            case CURRENCY_MISMATCH -> "Aynı para birimindeki hesaplar arasında transfer yap.";
            case INSUFFICIENT_BALANCE -> "Tutarı azalt ya da hesaba para yatır.";
            case ACCOUNT_NOT_ACTIVE -> "Hesap durumunu kontrol et.";
            case INVALID_AMOUNT -> "Sıfırdan büyük bir tutar gir.";
        };
    }
}
