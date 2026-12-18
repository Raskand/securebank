package com.securebank.app;

import com.securebank.core.model.Transaction;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Gün 17: Idempotency-Key deposu Redis'te. Aynı anahtarla gelen ikinci istek işlemi TEKRAR YAPMAZ, ilk sonucu döner.
 *
 * <p><b>Akış</b> (anahtar {@code idem:<kullanıcı>:<istemci anahtarı>}):
 * <ol>
 *   <li>{@code SET key "PENDING|<istek özeti>" NX EX 60}: atomik "ilk gelen kazanır". NX başarılıysa işi bu istek
 *   yapar; değer başarıdan sonra {@code DONE|<özet>|<işlem id>} olur, 24 saat ({@code EX 86400}).</li>
 *   <li>NX başarısızsa anahtar başka bir isteğin: özet farklıysa 422 (aynı anahtar, başka istek). {@code DONE} ise
 *   işlem DB'den okunup aynen döner. {@code PENDING} ise ilk istek hâlâ çalışıyordur: kısa aralıklarla beklenir
 *   (çift tıklama: ikinci yanıt birincinin sonucu olur), süre dolarsa 409 {@code IDEMPOTENCY_IN_PROGRESS}.</li>
 * </ol>
 *
 * <p><b>Neden önceki bellek deposu yetmedi?</b> {@code ConcurrentHashMap} tek JVM'de geçerliydi: iki sunucu örneği
 * aynı anahtarı ayrı ayrı "ilk" sayardı; yeniden başlatmada da boşalıyordu. Redis tüm örneklerin ortak belleği ve
 * TTL ile kendini temizliyor (bellek deposu sonsuza dek büyüyordu).
 *
 * <p><b>İş hatası</b> (yetersiz bakiye vb.): anahtar silinir. Hiçbir şey olmadı; aynı anahtarla tekrar deneme kuralları
 * yeniden değerlendirir (bakiye yüklendiyse transfer olur). Stripe hata yanıtlarını da saklar; burada "para hareket
 * etti mi" sorusu önemli ve başarısız istekte cevap hayır. <b>Teknik hata</b> da siler: istemci güvenle tekrar dener.
 *
 * <p><b>İkinci savunma hattı:</b> {@code transactions.idempotency_key} UNIQUE. Redis'e ulaşılamazsa istek Redis'siz
 * devam eder (para transferi Redis kesintisinde durmasın); aynı anahtarla eşzamanlı iki istek o zaman ikisi de
 * yürür, ama ikinci commit UNIQUE'e takılır ve geri alınır ({@link TransferApplicationService}).
 */
@Component
public class IdempotencyStore {

    static final String PREFIX = "idem:";
    private static final Logger log = LoggerFactory.getLogger(IdempotencyStore.class);
    private static final String PENDING = "PENDING";
    private static final String DONE = "DONE";

    private final StringRedisTemplate redis;
    private final Duration ttl;
    private final Duration pendingTtl;
    private final Duration waitForPending;

    /**
     * @param pendingTtl Gün 17 fix (denetim): {@code PENDING} kısa ömürlü (60 sn), {@code DONE} 24 saat. Önceden ikisi de
     *                   24 saatti: commit'ten sonra süreç çöker ya da DONE yazımı başarısız olursa anahtar bir gün boyunca
     *                   "işleniyor" (409) kalıyordu; önyüz 409'u kesin sayıp YENİ anahtarla tekrar gönderirse para ikinci
     *                   kez çıkıyordu. Kısa TTL dolunca tekrar gelen istek anahtarı alır ve önce DB'ye bakar (UNIQUE
     *                   sütundaki kayıt): ilk işlem bulunur, döner.
     */
    public IdempotencyStore(StringRedisTemplate redis,
            @Value("${securebank.transfers.idempotency-ttl:24h}") Duration ttl,
            @Value("${securebank.transfers.idempotency-pending-ttl:60s}") Duration pendingTtl,
            @Value("${securebank.transfers.idempotency-wait:10s}") Duration waitForPending) {
        this.redis = redis;
        this.ttl = ttl;
        this.pendingTtl = pendingTtl;
        this.waitForPending = waitForPending;
    }

    /**
     * @param action işi yapar (ör. transfer); sadece anahtarı ilk alan istekte çalışır
     * @param load   önceki sonucun kimliğinden sonucu okur (DB)
     */
    public Transaction execute(String key, String fingerprint, Supplier<Transaction> action,
            Function<UUID, Optional<Transaction>> load) {
        String redisKey = PREFIX + key;
        long deadline = System.nanoTime() + waitForPending.toNanos();
        while (true) {
            Boolean claimed;
            try {
                claimed = redis.opsForValue().setIfAbsent(redisKey, PENDING + "|" + fingerprint, pendingTtl);
            } catch (DataAccessException e) {
                log.warn("Idempotency: Redis'e ulaşılamadı, DB UNIQUE ile devam ediliyor ({})", e.getMessage());
                return action.get();
            }
            if (Boolean.TRUE.equals(claimed)) {
                return runAndRemember(redisKey, fingerprint, action);
            }
            Optional<Transaction> previous = previousResult(redisKey, fingerprint, load);
            if (previous.isPresent()) {
                return previous.get();
            }
            // PENDING ya da anahtar az önce silindi (ilk istek başarısız oldu): bekle, sonra tekrar dene
            if (System.nanoTime() > deadline) {
                throw new IdempotencyInProgressException();
            }
            sleep();
        }
    }

    private Transaction runAndRemember(String redisKey, String fingerprint, Supplier<Transaction> action) {
        Transaction result;
        try {
            result = action.get();
        } catch (RuntimeException e) {
            forget(redisKey); // iş ya da teknik hata: para hareket etmedi, anahtar serbest
            throw e;
        }
        try {
            redis.opsForValue().set(redisKey, DONE + "|" + fingerprint + "|" + result.id(), ttl);
        } catch (DataAccessException e) {
            // İşlem DB'de ve anahtarı UNIQUE sütunda. PENDING en geç pendingTtl'de düşer; sonra tekrar gelen istek
            // anahtarı alır ve önce DB'ye bakar: ilk işlem bulunur, ikinci transfer yapılmaz
            log.warn("Idempotency: sonuç Redis'e yazılamadı ({}), DB kaydı geçerli", e.getMessage());
        }
        return result;
    }

    /** Önceki sonuç: DONE ise işlem; farklı istek ise 422; PENDING ya da anahtar yoksa boş. */
    private Optional<Transaction> previousResult(String redisKey, String fingerprint,
            Function<UUID, Optional<Transaction>> load) {
        String value = redis.opsForValue().get(redisKey);
        if (value == null) {
            return Optional.empty();
        }
        String[] parts = value.split("\\|", 3);
        if (parts.length < 2 || !parts[1].equals(fingerprint)) {
            throw new IdempotencyKeyReusedException();
        }
        if (DONE.equals(parts[0]) && parts.length == 3) {
            UUID id = UUID.fromString(parts[2]);
            return Optional.of(load.apply(id).orElseThrow(
                    () -> new IllegalStateException("Idempotency kaydındaki işlem bulunamadı: " + id)));
        }
        return Optional.empty();
    }

    private void forget(String redisKey) {
        try {
            redis.delete(redisKey);
        } catch (DataAccessException e) {
            log.warn("Idempotency anahtarı silinemedi, TTL ile düşecek ({})", e.getMessage());
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Idempotency beklemesi kesildi", e);
        }
    }
}
