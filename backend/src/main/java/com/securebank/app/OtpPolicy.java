package com.securebank.app;

import com.securebank.core.money.Money;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Gün 17: hangi transfer SMS onayı (OTP) ister? TL karşılığı 10.000 TL'nin ÜSTÜNDEKİLER (tam 10.000 istemez).
 * Döviz hesaplarında tutar TL'ye çevrilir (kur servisinden, önbellekli).
 *
 * <p><b>Kur alınamazsa OTP istenir</b> (fail-safe): eşik bir güvenlik kontrolü; kur servisi kesintide diye büyük
 * bir transferin onaysız geçmesi, kullanıcıya fazladan bir SMS sordurmaktan çok daha kötü.
 */
@Component
public class OtpPolicy {

    private final FxRateService fxRates;
    private final BigDecimal thresholdTry;

    public OtpPolicy(FxRateService fxRates,
            @Value("${securebank.transfers.otp-threshold-try:10000.00}") BigDecimal thresholdTry) {
        this.fxRates = fxRates;
        this.thresholdTry = thresholdTry;
    }

    public boolean requiresOtp(Money amount) {
        String currency = amount.currency().getCurrencyCode();
        if ("TRY".equals(currency)) {
            return amount.amount().compareTo(thresholdTry) > 0;
        }
        try {
            return fxRates.rate(currency, "TRY").convert(amount).amount().compareTo(thresholdTry) > 0;
        } catch (FxRateUnavailableException e) {
            return true;
        }
    }
}
