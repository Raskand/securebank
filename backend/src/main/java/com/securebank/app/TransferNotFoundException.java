package com.securebank.app;

import com.securebank.core.exception.BankingException;
import java.util.UUID;

/** Transfer yok ya da kullanıcının değil (ikisi de 404: varlık bilgisi sızmasın). */
public final class TransferNotFoundException extends BankingException {

    private static final long serialVersionUID = 1L;

    public TransferNotFoundException(UUID id) {
        super("TRANSFER_NOT_FOUND", "Transfer bulunamadı: " + id);
    }
}
