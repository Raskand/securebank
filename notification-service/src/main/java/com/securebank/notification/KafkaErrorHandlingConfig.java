package com.securebank.notification;

import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Gün 19 (Gün 18 denetimi, Sorun 4): bildirim gönderilemezse ne olur?
 *
 * <p>Önceden Spring Kafka'nın varsayılanı geçerliydi: beklemesiz 9 tekrar, sonra log ve SONRAKİ kayda geçiş. Birkaç
 * saniyelik bir SMS sağlayıcı kesintisi bildirimi sessizce kaybettirirdi. Şimdi:
 * <ul>
 *   <li><b>Üstel bekleme:</b> 1 sn, 2 sn, 4 sn... en fazla 30 sn arayla, toplam en fazla {@code max-elapsed} (2 dk)
 *       tekrar. Geçici kesinti atlatılır.</li>
 *   <li><b>Dead letter topic:</b> yine olmazsa olay {@code transfers.DLT}'ye yazılır (aynı partition, hata başlıklarıyla).
 *       Kaybolmaz; incelenip yeniden işlenebilir. Ancak ondan sonra offset ilerler.</li>
 * </ul>
 * Spring Boot bu {@link DefaultErrorHandler} bean'ini dinleyici fabrikasına kendisi bağlar. Bekleme süresince aynı
 * partition'daki sonraki olaylar da bekler (sıra korunur).
 */
@Configuration(proxyBeanMethods = false)
class KafkaErrorHandlingConfig {

    static final String DLT = "transfers.DLT";

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaOperations<Object, Object> kafka,
            @Value("${notification.retry.initial-interval:1s}") Duration initial,
            @Value("${notification.retry.max-interval:30s}") Duration max,
            @Value("${notification.retry.max-elapsed:2m}") Duration maxElapsed) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, error) -> new TopicPartition(DLT, record.partition()));
        ExponentialBackOff backOff = new ExponentialBackOff(initial.toMillis(), 2.0);
        backOff.setMaxInterval(max.toMillis());
        backOff.setMaxElapsedTime(maxElapsed.toMillis());
        return new DefaultErrorHandler(recoverer, backOff);
    }

    /** DLT, ana topic'le aynı partition sayısında (kayıt aynı partition numarasına yazılıyor). */
    @Bean
    NewTopic transfersDeadLetterTopic() {
        return TopicBuilder.name(DLT).partitions(3).replicas(1).build();
    }
}
