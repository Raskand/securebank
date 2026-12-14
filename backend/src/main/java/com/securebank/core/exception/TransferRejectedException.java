package com.securebank.core.exception;

import com.securebank.core.transfer.FailureReason;
import java.util.Objects;

/**
 * Gün 9: transfer kuralı ihlali (aynı hesap, geçersiz tutar, para birimi uyuşmazlığı). Önceden
 * {@code IllegalArgumentException} fırlatılıyordu; REST katmanı onu hangi kural olduğunu bilmeden 400'e çevirmek
 * zorundaydı. Ayrıca her {@code IllegalArgumentException}'ı (ör. bir kütüphanenin iç hatası) kullanıcıya mesajıyla
 * göstermek bilgi sızdırır. Artık neden ({@link FailureReason}) türün içinde; {@code code()} = önyüzün
 * {@code FailureReasonSchema} değeri.
 */
public final class TransferRejectedException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final FailureReason reason;

    public TransferRejectedException(FailureReason reason, String message) {
        super(Objects.requireNonNull(reason, "reason").name(), message);
        this.reason = reason;
    }

    public FailureReason reason() {
        return reason;
    }
}
