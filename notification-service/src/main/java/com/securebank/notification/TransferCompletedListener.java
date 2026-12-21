package com.securebank.notification;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gün 18: {@code transfers} topic'inin tüketicisi.
 *
 * <p><b>Teslim garantisi: en az bir kez.</b> Offset, metot başarıyla döndükten sonra commit edilir. Servis bildirimi
 * gönderip offset'i commit edemeden çökerse aynı olay tekrar gelir; {@code eventId} ile tekrar tanınır.
 * Bu Gün 18 sürümünde tanıma bellekte (son 10.000 olay): yeniden başlatmada sıfırlanır. Kalıcı çözüm: işlenen
 * eventId'leri bildirim servisinin KENDİ veritabanında UNIQUE kısıtla tutmak (database-per-service).
 *
 * <p><b>Bozuk mesaj ("poison pill"):</b> JSON okunamıyorsa ya da alanlar eksikse log'lanıp atlanır. Fırlatılsaydı
 * hata işleyici aynı mesajı tekrar tekrar dener, arkasındaki geçerli olaylar da beklerdi (partition tıkanırdı).
 * Gönderim hatası ise fırlatılır: o geçici olabilir, tekrar denenmeli.
 */
@Component
class TransferCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(TransferCompletedListener.class);
    private static final int REMEMBERED = 10_000;

    private final NotificationSender sender;
    private final JsonMapper json;
    private final Set<UUID> processed = Collections.newSetFromMap(new LinkedHashMap<>(256, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
            return size() > REMEMBERED;
        }
    });

    TransferCompletedListener(NotificationSender sender, JsonMapper json) {
        this.sender = sender;
        this.json = json;
    }

    @KafkaListener(topics = "${notification.topic}")
    void onMessage(ConsumerRecord<String, String> record) {
        TransferCompleted event = parse(record);
        if (event == null) {
            return;
        }
        synchronized (processed) {
            if (processed.contains(event.eventId())) {
                log.debug("Tekrar gelen olay atlandı: event={}", event.eventId());
                return;
            }
        }
        sender.send(event);
        synchronized (processed) {
            processed.add(event.eventId());
        }
    }

    private TransferCompleted parse(ConsumerRecord<String, String> record) {
        try {
            TransferCompleted event = json.readValue(record.value(), TransferCompleted.class);
            if (event != null && event.isComplete()) {
                return event;
            }
        } catch (JacksonException e) {
            // içerik log'a yazılmaz (kişisel veri olabilir); konum yeterli
        }
        log.warn("Okunamayan olay atlandı: partition={} offset={}", record.partition(), record.offset());
        return null;
    }
}
