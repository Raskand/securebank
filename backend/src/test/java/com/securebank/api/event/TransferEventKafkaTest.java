package com.securebank.api.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.securebank.api.ApiTestSupport;
import com.securebank.core.model.Account;
import com.securebank.app.TransferCommand;
import com.securebank.app.TransferExecutor;
import com.securebank.core.model.IbanMask;
import com.securebank.core.model.Transaction;
import com.securebank.core.money.Money;
import com.securebank.support.FxTestRates;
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
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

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
    @Autowired
    TransferExecutor executor;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    CacheManager caches;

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
        // Gün 19: döviz alanları isteğe bağlı (aynı para biriminde yok, NON_NULL)
        assertThat(contract.keySet()).containsAll(actual.keySet());
        assertThat(actual.keySet()).containsExactlyInAnyOrder("eventId", "transferId", "fromIban", "toIban", "amount",
                "currency", "completedAt");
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

    /**
     * Gün 19 (Gün 18 denetimi, Sorun 3): AFTER_COMMIT'i gerçekten koruyan test. Olay YAYINLANDIKTAN sonra transaction
     * geri alınıyor; düz {@code @EventListener} olsaydı olay giderdi (yetersiz bakiye testi bunu yakalamıyordu:
     * o hata publishEvent'ten önce fırlıyor).
     */
    @Test
    void olayYayinlandiktanSonraRollbackOlursaGonderilmez() {
        Account from = myAccount(TRY, "1000.00");
        Account to = someoneElsesAccount(TRY, "0.00");

        UUID id = tx.execute(status -> {
            Transaction done = executor.transfer(new TransferCommand(from.getIban(), to.getIban(),
                    Money.of("50.00", "TRY"), null), "rollback-" + UUID.randomUUID(), "hash");
            status.setRollbackOnly();
            return done.id();
        });

        assertThat(readAll(Duration.ofSeconds(3))).noneMatch(r -> r.key().equals(id.toString()));
        assertThat(accounts.findById(from.getIban()).orElseThrow().getBalance().amount())
                .isEqualByComparingTo("1000.00");
    }

    @Test
    void dovizliTransferOlayiAlicininTutariniDaTasir() throws Exception {
        FxTestRates.seed(jdbc, caches);
        try {
            Account usd = myAccount(USD, "100.00");
            Account tl = myAccount(TRY, "0.00");

            var response = post("/api/transfers", "{\"fromIban\":\"" + usd.getIban() + "\",\"toIban\":\""
                    + tl.getIban() + "\",\"amount\":{\"amount\":\"10.00\",\"currency\":\"USD\"}}",
                    "Idempotency-Key", UUID.randomUUID().toString());
            assertThat(response.statusCode()).isEqualTo(201);
            String id = json(response, "$.id");

            String payload = awaitEvent(record -> record.key().equals(id)).value();
            assertThat((String) JsonPath.read(payload, "$.amount")).isEqualTo("10.00");
            assertThat((String) JsonPath.read(payload, "$.currency")).isEqualTo("USD");
            assertThat((String) JsonPath.read(payload, "$.creditedAmount")).isEqualTo("345.00");
            assertThat((String) JsonPath.read(payload, "$.creditedCurrency")).isEqualTo("TRY");
        } finally {
            FxTestRates.clear(jdbc, caches);
        }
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
