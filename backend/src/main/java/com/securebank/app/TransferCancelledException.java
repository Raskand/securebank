package com.securebank.app;

import com.securebank.core.exception.BankingException;

/** Gün 17: işlem iptal edildi (3 hatalı kod) ya da zaten iptaldi. 409; para hareket etmedi. */
public final class TransferCancelledException extends BankingException {

    private static final long serialVersionUID = 1L;

    public TransferCancelledException() {
        super("TRANSFER_CANCELLED", "3 kez hatalı kod girildiği için transfer iptal edildi. Para hesabınızdan çıkmadı.");
    }
}
