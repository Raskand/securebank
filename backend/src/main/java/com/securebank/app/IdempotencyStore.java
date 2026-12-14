package com.securebank.app;

import com.securebank.api.common.ApiException;
import com.securebank.core.exception.BankingException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Gün 9: Idempotency-Key deposu (bellekte). Aynı anahtarla gelen ikinci istek işlemi TEKRAR YAPMAZ, ilk sonucu döner.
 * İş hatası (yetersiz bakiye vb.) da sonuçtur ve saklanır: ağ hatası sonrası yeniden gönderim aynı 409'u alır.
 *
 * <p><b>Eşzamanlılık:</b> {@link ConcurrentHashMap#compute} aynı anahtar için atomiktir: çift tıklamayla aynı anda
 * gelen iki istekten ikincisi, birincisi bitene kadar bekler ve onun sonucunu alır. Farklı anahtarlar birbirini
 * beklemez (kilit anahtarın kovasında).
 *
 * <p><b>Sınırlar (bilinçli, sonraki günler):</b> bellek içi olduğu için yeniden başlatmada kaybolur ve birden çok
 * sunucu örneği arasında paylaşılmaz; Gün 10'da {@code transactions.idempotency_key UNIQUE} kısıtı, sonra Redis
 * (TTL'li) bunu kalıcı yapacak. Teknik hatalar (5xx) saklanmaz: istemci aynı anahtarla güvenle tekrar deneyebilir.
 */
@Component
public class IdempotencyStore {

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public <T> T execute(String key, String fingerprint, Class<T> type, Supplier<T> action) {
        Entry entry = entries.compute(key, (k, previous) -> {
            if (previous != null) {
                return previous;
            }
            try {
                return new Entry(fingerprint, action.get(), null);
            } catch (BankingException e) {
                return new Entry(fingerprint, null, e);
            }
        });
        if (!entry.fingerprint().equals(fingerprint)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "IDEMPOTENCY_KEY_REUSED",
                    "Bu Idempotency-Key farklı bir istekle kullanılmış.");
        }
        if (entry.failure() != null) {
            throw entry.failure();
        }
        return type.cast(entry.result());
    }

    private record Entry(String fingerprint, Object result, BankingException failure) {}
}
