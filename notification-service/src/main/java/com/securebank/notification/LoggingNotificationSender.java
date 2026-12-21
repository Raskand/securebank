package com.securebank.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Gün 18: bildirim simülasyonu. IBAN'lar olayda zaten maskeli; bu servis tam IBAN'ı hiç görmez. */
@Component
class LoggingNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger("securebank.notification");

    @Override
    public void send(TransferCompleted event) {
        if (event.isConverted()) {
            log.info("Bildirim gönderildi: transfer={} {} -> {} {} {} (hesaba geçen {} {})", event.transferId(),
                    event.fromIban(), event.toIban(), event.amount(), event.currency(), event.creditedAmount(),
                    event.creditedCurrency());
            return;
        }
        log.info("Bildirim gönderildi: transfer={} {} -> {} {} {}", event.transferId(), event.fromIban(),
                event.toIban(), event.amount(), event.currency());
    }
}
