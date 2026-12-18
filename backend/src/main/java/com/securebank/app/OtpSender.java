package com.securebank.app;

import com.securebank.core.model.IbanMask;
import com.securebank.core.model.Transaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Gün 17: SMS SİMÜLASYONU. Kod log'a yazılır; geliştirmede ve demoda kodu buradan okursun.
 *
 * <p><b>Gerçek sistemde ASLA</b>: tek kullanımlık kodu log'a yazmak, log'lara erişen herkese (destek, log toplama
 * servisi) onay yetkisi verir. Burada bir SMS sağlayıcısının (ör. HTTP API) istemcisi olur; log'a yalnızca "kod
 * gönderildi, işlem X, telefon ***1234" düşer. Ayrı bir {@code securebank.sms} logger'ı: üretimde kapatılabilir.
 */
@Component
public class OtpSender {

    private static final Logger sms = LoggerFactory.getLogger("securebank.sms");

    public void send(Transaction transfer, String code) {
        sms.info("SMS (simülasyon): {} → {} {} transferi için onay kodunuz {} (3 dk geçerli). İşlem {}",
                IbanMask.mask(transfer.fromIban()), IbanMask.mask(transfer.toIban()), transfer.amount(), code,
                transfer.id());
    }
}
