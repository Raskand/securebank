package com.securebank.app.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.securebank.core.model.IbanMask;
import com.securebank.core.model.Transaction;
import java.time.Instant;
import java.util.UUID;

/**
 * Gün 18: "para el değiştirdi" olayı. Bank-service'in yayınladığı, başka servislerin (bildirim) dinlediği SÖZLEŞME:
 * alan adları {@code contract/events/transfer-completed.json} ile aynı (iki serviste de test edilir).
 *
 * <p><b>Neden IBAN'lar maskeli?</b> Olay Kafka'da günlerce saklanır ve topic'i okuyabilen her servis görür. Bildirim için
 * tam IBAN gerekmez; veri, ihtiyacı olmayan sınıra hiç çıkmaz (KVKK: veri minimizasyonu).
 * <b>Neden tutar string?</b> JSON sayısı tüketicide {@code double}'a düşebilir (JS, bazı JSON kütüphaneleri).
 *
 * @param eventId tüketicinin tekrarı tanıması için (Kafka en az bir kez teslim eder)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransferCompleted(UUID eventId, UUID transferId, String fromIban, String toIban, String amount,
        String currency, Instant completedAt, String creditedAmount, String creditedCurrency) {

    public static final String TOPIC = "transfers";

    public static TransferCompleted of(Transaction done, Instant completedAt) {
        // Gün 19 (Gün 18 denetimi önerisi): dövizli transferde alıcıya geçen tutar da olayda (isteğe bağlı alanlar;
        // aynı para biriminde yok, eski tüketiciler bilinmeyen alanı yok sayar)
        return new TransferCompleted(UUID.randomUUID(), done.id(), IbanMask.mask(done.fromIban()),
                IbanMask.mask(done.toIban()), done.amount().amount().toPlainString(),
                done.amount().currency().getCurrencyCode(), completedAt,
                done.credited() == null ? null : done.credited().amount().toPlainString(),
                done.credited() == null ? null : done.credited().currency().getCurrencyCode());
    }
}
