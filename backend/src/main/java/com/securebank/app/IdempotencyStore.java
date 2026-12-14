package com.securebank.app;

import com.securebank.core.exception.BankingException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Idempotency-Key deposu (bellek; kalıcı kayıt {@link IdempotencyRecords}, DB). Aynı anahtarla gelen ikinci istek
 * işlemi TEKRAR YAPMAZ, ilk sonucu döner. İş hatası (yetersiz bakiye vb.) da sonuçtur ve saklanır.
 *
 * <p><b>Gün 10 (Gün 9 denetimi):</b> önceden iş {@code ConcurrentHashMap.compute} içinde çalışıyordu. {@code compute},
 * anahtarın kovasını (bin) {@code synchronized} ile işlev bitene kadar kilitler: aynı kovaya düşen BAŞKA anahtarlar da
 * transferin bitmesini bekliyordu ve Java 21'de sanal thread {@code synchronized} içinde beklerken taşıyıcı thread'i
 * bloklar (pinning). Şimdi: anahtar başına bir {@link FutureTask} {@code putIfAbsent} ile yerleşir (atomik, anlık),
 * iş map'in DIŞINDA çalışır; aynı anahtarla eşzamanlı gelen ikinci istek {@code get()}'te bekler (park eder, pin'lemez).
 *
 * <p>Teknik hatalar (5xx) saklanmaz: kayıt silinir, istemci aynı anahtarla güvenle tekrar dener.
 * Sınır: anahtarlar TTL'siz ve global; Gün 13'te kullanıcıyla kapsamlanacak, Redis'e geçince TTL alacak.
 */
@Component
public class IdempotencyStore {

    private final ConcurrentMap<String, FutureTask<Entry>> entries = new ConcurrentHashMap<>();

    public <T> T execute(String key, String fingerprint, Class<T> type, Supplier<T> action) {
        FutureTask<Entry> mine = new FutureTask<>(() -> run(fingerprint, action));
        FutureTask<Entry> existing = entries.putIfAbsent(key, mine);
        FutureTask<Entry> task = existing != null ? existing : mine;
        if (existing == null) {
            mine.run(); // bu thread'de, kilitsiz
        }
        Entry entry = await(key, task);
        if (!entry.fingerprint().equals(fingerprint)) {
            throw new IdempotencyKeyReusedException();
        }
        if (entry.failure() != null) {
            throw entry.failure();
        }
        return type.cast(entry.result());
    }

    private Entry await(String key, FutureTask<Entry> task) {
        try {
            return task.get();
        } catch (ExecutionException e) {
            entries.remove(key, task); // beklenmeyen hata: sonuç değil, saklanmaz
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Idempotency beklemesi kesildi", e);
        }
    }

    private static Entry run(String fingerprint, Supplier<?> action) {
        try {
            return new Entry(fingerprint, action.get(), null);
        } catch (BankingException e) {
            return new Entry(fingerprint, null, e);
        }
    }

    private record Entry(String fingerprint, Object result, BankingException failure) {}
}
