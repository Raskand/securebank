package com.securebank.api.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.securebank.api.ApiTestSupport;
import com.securebank.core.model.Account;
import com.securebank.core.model.IbanMask;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;

/**
 * Gün 18: transfer commit edildikten SONRA {@code transfers} topic'ine olay gider; reddedilen (rollback olan) transferde
 * gitmez. Gömülü (KRaft) Kafka broker'ı: Docker gerekmez, CI'daki {@code mvn verify} içinde koşar.
 */
@EmbeddedKafka(partitions = 1)
@TestPropertySource(properties = {
        "securebank.events.kafka.enabled=true",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"})
class TransferEventKafkaTest extends ApiTestSupport {

    @Autowired
    EmbeddedKafkaBroker broker;

    @Test
    void tamamlananTransferMaskeliOlayOlarakYayinlanir() throws Exception {
        Account from = myAccount(TRY, "1000.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        var response = post("/api/transfers", transfer(from, to, "250.00"), "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(response.statusCode()).isEqualTo(201);
        String id = json(response, "$.id");

        String payload = awaitEvent(record -> record.key().equals(id)).value();

        assertThat((String) JsonPath.read(payload, "$.transferId")).isEqualTo(id);
        assertThat((String) JsonPath.read(payload, "$.fromIban")).isEqualTo(IbanMask.mask(from.getIban()));
        assertThat((String) JsonPath.read(payload, "$.toIban")).isEqualTo(IbanMask.mask(to.getIban()));
        assertThat((String) JsonPath.read(payload, "$.amount")).isEqualTo("250.00");
        assertThat((String) JsonPath.read(payload, "$.currency")).isEqualTo("TRY");
        assertThat((String) JsonPath.read(payload, "$.completedAt")).matches("\\d{4}-\\d{2}-\\d{2}T.*Z");
        // Tam IBAN topic'e hiç çıkmaz
        assertThat(payload).doesNotContain(from.getIban()).doesNotContain(to.getIban());
        // Sözleşme: alan adları contract/events/transfer-completed.json ile aynı (notification-service de onu okuyor)
        Map<String, Object> contract = JsonPath.read(
                Files.readString(Path.of("../contract/events/transfer-completed.json")), "$");
        Map<String, Object> actual = JsonPath.read(payload, "$");
        assertThat(actual.keySet()).containsExactlyInAnyOrderElementsOf(contract.keySet());
    }

    @Test
    void reddedilenTransferdeOlayYok() throws Exception {
        Account from = myAccount(TRY, "10.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        var response = post("/api/transfers", transfer(from, to, "250.00"), "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(response.statusCode()).isEqualTo(409); // yetersiz bakiye: transaction geri alındı

        String fromMask = IbanMask.mask(from.getIban());
        assertThat(readAll(Duration.ofSeconds(3))).noneMatch(r -> r.value().contains(fromMask));
    }

    private static String transfer(Account from, Account to, String amount) {
        return """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"%s","currency":"TRY"}}"""
                .formatted(from.getIban(), to.getIban(), amount);
    }

    private ConsumerRecord<String, String> awaitEvent(java.util.function.Predicate<ConsumerRecord<String, String>> match) {
        return readAll(Duration.ofSeconds(15)).stream().filter(match).findFirst()
                .orElseThrow(() -> new AssertionError("transfers topic'inde beklenen olay yok"));
    }

    /** Topic'i baştan, verilen süre boyunca okur (her test kendi grubu: diğer testlerin offset'i etkilemez). */
    private List<ConsumerRecord<String, String>> readAll(Duration window) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (var consumer = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("transfers"));
            long end = System.nanoTime() + window.toNanos();
            while (System.nanoTime() < end) {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
            }
        }
        return records;
    }
}
