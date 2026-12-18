package com.securebank.app;

import com.securebank.core.exception.BankingException;
import java.math.BigDecimal;

/**
 * Gün 17 fix (denetim): kullanıcının önizlemede onayladığı kur ile işlem anındaki kur farklı (önbellek arada
 * yenilendi). 409: transfer yapılmadı, yeni kur yanıtta ({@code currentRate}); kullanıcı yeni tutarı görüp tekrar onaylar.
 */
public final class FxRateChangedException extends BankingException {

    private static final long serialVersionUID = 1L;

    private final BigDecimal currentRate;

    public FxRateChangedException(BigDecimal currentRate) {
        super("FX_RATE_CHANGED", "Kur değişti. Yeni kurla karşı tutarı kontrol edip tekrar onaylayın.");
        this.currentRate = currentRate;
    }

    public BigDecimal currentRate() {
        return currentRate;
    }
}
