package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: onay bekleyen işlem iptal edildi. 409; para hareket etmedi. {@code reason} önyüzde doğru metni seçer. */
public final class TransferCancelledException extends BankingException {

    private static final long serialVersionUID = 1L;

    public enum Reason {
        /** 3. hatalı kod */
        WRONG_CODE("3 kez hatalı kod girildiği için transfer iptal edildi. Para hesabınızdan çıkmadı."),
        /** Gün 17 fix: işlemin onay süresi doldu (kodun değil, işlemin ömrü) */
        EXPIRED("Transferin onay süresi doldu ve transfer iptal edildi. Para hesabınızdan çıkmadı."),
        /** Daha önce iptal edilmiş işlem (neden ayrıca saklanmıyor) */
        ALREADY_CANCELLED("Bu transfer iptal edilmiş. Para hesabınızdan çıkmadı.");

        private final String message;

        Reason(String message) {
            this.message = message;
        }
    }

    private final Reason reason;

    public TransferCancelledException(Reason reason) {
        super("TRANSFER_CANCELLED", reason.message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
