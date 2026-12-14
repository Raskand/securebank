package com.securebank.core.service;

import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.money.Money;
import com.securebank.core.transfer.FailureReason;
import com.securebank.core.transfer.TransferResult;
import com.securebank.core.transfer.TransferValidator;
import java.util.Objects;

/**
 * Transfer iş kuralları. Gün 2: beklenen iş hataları (yetersiz bakiye vb.) exception değil {@link TransferResult.Failed}
 * olarak DÖNER. Neden? Bunlar "istisnai" değil, olağan iş sonuçlarıdır; çağıran tarafı derleyici zoruyla ele alır.
 * (Gün 4'te exception hiyerarşisi gelecek; ikisinin ne zaman tercih edileceği orada tartışılacak.)
 */
public class TransferService {

    /** Kurallar tek yerde (Gün 7). Durumsuz olduğu için varsayılan örnek paylaşılır. */
    private final TransferValidator validator;

    public TransferService() {
        this(new TransferValidator());
    }

    public TransferService(TransferValidator validator) {
        this.validator = Objects.requireNonNull(validator, "validator");
    }

    public TransferResult transfer(Account from, Account to, Money amount) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(amount, "amount");

        // İhlal varsa Failed; yoksa transferi yap. isPresent() + get()/orElseThrow() yerine map/orElseGet (Gün 7 fix)
        return validator.validate(from, to, amount)
                .<TransferResult>map(v -> new TransferResult.Failed(v.reason(), v.message()))
                .orElseGet(() -> execute(from, to, amount));
    }

    /** Tüm kontroller geçti: iki hesap da değişir ya da hiçbiri (tek thread için; çok thread Gün 5). */
    private static TransferResult execute(Account from, Account to, Money amount) {
        from.withdraw(amount);
        to.deposit(amount);
        return new TransferResult.Success(Transaction.completed(from.getIban(), to.getIban(), amount));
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
            // Gün 12: enum'a sabit eklenince bu switch derlenmedi; tam da istenen buydu (Gün 4/7 dersi)
            case DAILY_LIMIT_EXCEEDED -> "Daha küçük bir tutar dene ya da yarın tekrar gönder.";
        };
    }
}
