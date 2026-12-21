package com.securebank.api.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.api.ApiTestSupport;
import com.securebank.core.model.Account;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * Gün 18 ("Kendine sor: bildirim servisi çökerse transfer başarısız olur mu?"): Kafka'nın KENDİSİ erişilemese bile
 * transfer başarılı ve beklemeden döner. Olay gönderimi commit'ten sonra; hata log'lanır, kullanıcıya yansımaz.
 */
@TestPropertySource(properties = {
        "securebank.events.kafka.enabled=true",
        "spring.kafka.bootstrap-servers=localhost:1",
        "spring.kafka.producer.properties.max.block.ms=500",
        // topic oluşturma denemesi de (KafkaAdmin) açılışı 30 sn bekletmesin
        "spring.kafka.admin.operation-timeout=2s",
        "spring.kafka.admin.close-timeout=1s"})
class TransferWithoutKafkaTest extends ApiTestSupport {

    @Test
    void kafkaYokkenTransferYineBasarili() throws Exception {
        Account from = myAccount(TRY, "1000.00");
        Account to = someoneElsesAccount(TRY, "0.00");
        Instant start = Instant.now();

        var response = post("/api/transfers", """
                {"fromIban":"%s","toIban":"%s","amount":{"amount":"100.00","currency":"TRY"}}"""
                .formatted(from.getIban(), to.getIban()), "Idempotency-Key", UUID.randomUUID().toString());

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(5));
        assertThat((String) json(get("/api/accounts/" + from.getIban()), "$.balance.amount")).isEqualTo("900.00");
    }
}
