package com.securebank.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Gün 19 (Gün 18 denetimi, Sorun 4): gönderim hatası geçiciyse beklemeli tekrarla atlatılır; kalıcıysa olay
 * kaybolmaz, {@code transfers.DLT}'ye düşer. Bekleme süreleri test için kısa.
 */
@SpringBootTest(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "notification.retry.initial-interval=100ms",
        "notification.retry.max-interval=200ms",
        "notification.retry.max-elapsed=1s"})
@EmbeddedKafka(topics = {"transfers", "transfers.DLT"}, partitions = 1)
class NotificationRetryTest {

    @Autowired
    KafkaTemplate<String, String> kafka;
    @Autowired
    EmbeddedKafkaBroker broker;
    @MockitoBean
    NotificationSender sender;

    private final Map<UUID, AtomicInteger> attempts = new ConcurrentHashMap<>();

    @Test
    void geciciHataTekrarlaAtlatilirKaliciHataDltyeDuser() throws Exception {
        String example = Files.readString(Path.of("../contract/events/transfer-completed.json"));
        UUID temporary = UUID.randomUUID();
        UUID permanent = UUID.randomUUID();
        doAnswer(invocation -> {
            TransferCompleted event = invocation.getArgument(0);
            int attempt = attempts.computeIfAbsent(event.eventId(), k -> new AtomicInteger()).incrementAndGet();
            if (event.eventId().equals(permanent) || attempt <= 2) {
                throw new IllegalStateException("SMS sağlayıcısı yanıt vermiyor");
            }
            return null;
        }).when(sender).send(any());

        kafka.send("transfers", "k", example.replace("8f14e45f-ceea-467a-9575-6a1f2c3b4d5e", temporary.toString()))
                .get();
        kafka.send("transfers", "k", example.replace("8f14e45f-ceea-467a-9575-6a1f2c3b4d5e", permanent.toString()))
                .get();

        // Geçici: 2 hata + 1 başarı
        verify(sender, timeout(15_000).times(3)).send(org.mockito.ArgumentMatchers.argThat(
                e -> e.eventId().equals(temporary)));
        // Kalıcı: tekrarlar tükenince DLT'de, içerik aynı
        List<ConsumerRecord<String, String>> dead = readDlt(Duration.ofSeconds(15));
        assertThat(dead).anySatisfy(r -> assertThat(r.value()).contains(permanent.toString()));
        assertThat(attempts.get(permanent).get()).isGreaterThan(1);
    }

    private List<ConsumerRecord<String, String>> readDlt(Duration window) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString(),
                ConsumerConfig.GROUP_ID_CONFIG, "dlt-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(KafkaErrorHandlingConfig.DLT));
            long end = System.nanoTime() + window.toNanos();
            List<ConsumerRecord<String, String>> records = new java.util.ArrayList<>();
            while (System.nanoTime() < end && records.isEmpty()) {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
            }
            return records;
        }
    }
}
