package com.securebank.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Gün 18: servis KAPALIYKEN gelen olaylar kaybolmaz; açılınca işlenir. Dinleyici otomatik başlamaz
 * ({@code auto-startup=false}: servis kapalı), olaylar gönderilir, sonra dinleyici başlatılır (servis açıldı).
 * Aynı senaryoda: bozuk mesaj atlanır ve arkasındakileri tıkamaz, aynı olay iki kez gelirse bir kez bildirilir.
 */
@SpringBootTest(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.listener.auto-startup=false"})
@EmbeddedKafka(topics = "transfers", partitions = 1)
class NotificationFlowTest {

    @Autowired
    KafkaTemplate<String, String> kafka;
    @Autowired
    KafkaListenerEndpointRegistry listeners;
    @MockitoBean
    NotificationSender sender;

    @Test
    void kapaliykenGelenOlaylarAcilincaIslenir() throws Exception {
        String example = Files.readString(Path.of("../contract/events/transfer-completed.json"));
        UUID first = UUID.fromString("8f14e45f-ceea-467a-9575-6a1f2c3b4d5e");
        UUID second = UUID.randomUUID();
        String another = example.replace(first.toString(), second.toString());

        // Servis kapalı: olaylar Kafka'da birikir
        kafka.send("transfers", "k", "{bozuk json").get();
        kafka.send("transfers", "k", example).get();
        kafka.send("transfers", "k", example).get(); // en az bir kez teslim: tekrar
        kafka.send("transfers", "k", another).get();
        verify(sender, after(1000).never()).send(any());

        listeners.start(); // servis açıldı

        verify(sender, timeout(20_000)).send(argThat(e -> e.eventId().equals(first)));
        verify(sender, timeout(20_000)).send(argThat(e -> e.eventId().equals(second)));
        verify(sender, after(1000).times(2)).send(any());
    }
}
