package com.securebank.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gün 18: sözleşme testi (tüketici tarafı). Bank-service'in testi ÜRETTİĞİ olayın alanlarını aynı dosyayla
 * karşılaştırıyor; burada aynı dosyanın bu servisin modeline eksiksiz okunduğu sınanıyor. İki taraftan biri alanı
 * değiştirirse kendi CI'ı kırılır.
 */
class TransferCompletedContractTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void sozlesmeOrnegiEksiksizOkunur() throws Exception {
        String example = Files.readString(Path.of("../contract/events/transfer-completed.json"));

        TransferCompleted event = json.readValue(example, TransferCompleted.class);

        assertThat(event.isComplete()).isTrue();
        assertThat(event.fromIban()).isEqualTo("TR33****1326");
        assertThat(event.amount()).isEqualTo("1250.00");
        assertThat(event.completedAt()).isEqualTo(Instant.parse("2026-12-19T11:42:07.512Z"));
    }

    @Test
    void bilinmeyenAlanKirmaz() throws Exception {
        String withExtra = Files.readString(Path.of("../contract/events/transfer-completed.json"))
                .replace("\"currency\"", "\"channel\": \"MOBILE\", \"currency\"");

        assertThat(json.readValue(withExtra, TransferCompleted.class).isComplete()).isTrue();
    }
}
