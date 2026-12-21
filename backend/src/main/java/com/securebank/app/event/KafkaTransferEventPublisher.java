package com.securebank.app.event;

import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gün 18: transfer COMMIT EDİLDİKTEN SONRA olayı Kafka'ya gönderir.
 *
 * <p><b>Neden AFTER_COMMIT?</b> Olay transaction içinde gönderilseydi ve commit sonra başarısız olsaydı (ör. kısıt
 * ihlali), bildirim servisi hiç gerçekleşmemiş bir transfer için "para gönderildi" derdi. Rollback olan transferde
 * bu metot hiç çağrılmaz.
 *
 * <p><b>Neden hata yutulur?</b> Para zaten hareket etti ve commit edildi; bildirim gönderilemedi diye kullanıcıya
 * hata dönmek (ve onu tekrar denemeye itmek) yanlış olurdu. Bildirim servisi kapalıysa sorun yok: olay Kafka'da
 * bekler. Kafka'nın KENDİSİ erişilemezse olay kaybolur; bunun çözümü transactional outbox (README, "Bilinen
 * sınırlar").
 */
@Component
@ConditionalOnProperty(name = "securebank.events.kafka.enabled", havingValue = "true", matchIfMissing = true)
class KafkaTransferEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaTransferEventPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final TaskExecutor executor;

    /** API ile aynı JSON ayarları (Spring Boot'un JsonMapper'ı): tarih ISO-8601 metin. */
    KafkaTransferEventPublisher(KafkaTemplate<String, String> kafka, JsonMapper json,
            @Qualifier("transferEventExecutor") TaskExecutor executor) {
        this.kafka = kafka;
        this.json = json;
        this.executor = executor;
    }

    /**
     * Gün 19 (Gün 18 denetimi, Sorun 1): gönderim istek thread'inde DEĞİL. AFTER_COMMIT dinleyicisi, DB bağlantısı
     * havuza dönmeden aynı thread'de çalışır; Kafka yavaş/erişilemezken {@code send()} {@code max.block.ms} (3 sn)
     * bekleyince her transfer bir bağlantıyı 3 sn tutuyordu (10'luk havuz birkaç eşzamanlı transferle tükenir). Kuyruk
     * sınırlı (1000): dolarsa olay log'lanıp düşürülür; isteği bekletmekten iyidir (kalıcı çözüm outbox, README).
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onTransferCompleted(TransferCompleted event) {
        try {
            executor.execute(() -> send(event));
        } catch (TaskRejectedException e) {
            log.error("TransferCompleted kuyruğu dolu, olay gönderilmedi: transfer={}", event.transferId());
        }
    }

    private void send(TransferCompleted event) {
        try {
            // Anahtar = transferId: aynı transferin olayları aynı partition'a düşer (sıra korunur)
            kafka.send(TransferCompleted.TOPIC, event.transferId().toString(), json.writeValueAsString(event))
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            log.error("TransferCompleted gönderilemedi: transfer={}", event.transferId(), error);
                        }
                    });
        } catch (RuntimeException e) {
            // Broker'a hiç ulaşılamazsa send() max.block.ms sonunda burada patlar (async callback'e düşmez)
            log.error("TransferCompleted gönderilemedi: transfer={}", event.transferId(), e);
        }
    }

    /** Topic'i uygulama oluşturur (compose'da otomatik topic oluşturma kapalı). 3 partition: 3 tüketiciye kadar paralel. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "securebank.events.kafka.enabled", havingValue = "true", matchIfMissing = true)
    static class Topics {

        /** Olay gönderimi için sınırlı havuz: 2 thread, 1000'lik kuyruk; kapanışta kuyruktakiler gönderilmeye çalışılır. */
        @Bean
        ThreadPoolTaskExecutor transferEventExecutor() {
            ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
            executor.setCorePoolSize(2);
            executor.setMaxPoolSize(2);
            executor.setQueueCapacity(1000);
            executor.setThreadNamePrefix("transfer-events-");
            executor.setWaitForTasksToCompleteOnShutdown(true);
            executor.setAwaitTerminationSeconds(10);
            return executor;
        }

        @Bean
        NewTopic transfersTopic() {
            return TopicBuilder.name(TransferCompleted.TOPIC).partitions(3).replicas(1).build();
        }
    }
}
