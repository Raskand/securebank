package com.securebank.app;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

/**
 * Gün 17: tek kullanımlık SMS kodu (OTP), Redis'te.
 *
 * <ul>
 *   <li>{@code otp:<işlem>}: kodun SHA-256 özeti, 3 dk ömür. Kodun kendisi saklanmaz: Redis'i okuyabilen biri
 *   işlemi onaylayamasın. (6 hane = 10⁶ olasılık, özetten kaba kuvvetle bulunabilir; asıl koruma 3 deneme sınırı.)</li>
 *   <li>{@code otp:<işlem>:wrong}: hatalı deneme sayısı, kod yeniden gönderilse de birikir (yeniden gönderme 3 deneme
 *   sınırını sıfırlamasın). {@code otp:<işlem>:sends}: kaç kez kod gönderildi (en çok 3).</li>
 * </ul>
 *
 * <p><b>Doğrulama atomik (Lua):</b> "kodu oku → karşılaştır → sayacı artır / sil" Redis'te tek adım. Ayrı komutlarla
 * iki eşzamanlı istek aynı doğru kodu ikisi birden geçebilir ya da 3. ve 4. yanlış deneme sayacı aynı değerden
 * okuyabilirdi. Lua betiği çalışırken Redis başka komut işlemez.
 *
 * <p>Kod {@link SecureRandom} ile: {@code Random} tahmin edilebilir (doğrusal eşleşik üreteç), güvenlik kodu için olmaz.
 */
@Service
public class OtpService {

    public static final Duration TTL = Duration.ofMinutes(3);
    public static final int MAX_ATTEMPTS = 3;
    public static final int MAX_SENDS = 3;

    /** Dönüş: -1 doğru (kod silindi), -2 kod yok (süresi doldu), n ≥ 1 hatalı deneme sayısı (n ≥ 3: kod silindi). */
    private static final RedisScript<Long> VERIFY = new DefaultRedisScript<>("""
            local h = redis.call('GET', KEYS[1])
            if not h then return -2 end
            if h == ARGV[1] then
              redis.call('DEL', KEYS[1], KEYS[2])
              return -1
            end
            local n = redis.call('INCR', KEYS[2])
            redis.call('EXPIRE', KEYS[2], tonumber(ARGV[3]))
            if n >= tonumber(ARGV[2]) then redis.call('DEL', KEYS[1]) end
            return n
            """, Long.class);

    private final StringRedisTemplate redis;
    private final OtpSender sender;
    private final SecureRandom random = new SecureRandom();
    /**
     * Gün 17 fix: sayaçlar (hatalı deneme, gönderim) İŞLEMİN ömrü kadar yaşar. Önceden 30 dk'ydı ve işlem süresizdi:
     * iki yanlıştan sonra yarım saat bekleyen üç yeni hak alıyordu. Artık işlem de bu sürede iptal ediliyor
     * ({@code TransferApplicationService.expireIfTooOld}); sayaç işlemden önce silinemez.
     */
    private final Duration counterTtl;

    public OtpService(StringRedisTemplate redis, OtpSender sender,
            @Value("${securebank.transfers.otp-pending-max-age:10m}") Duration pendingMaxAge) {
        this.redis = redis;
        this.sender = sender;
        this.counterTtl = pendingMaxAge.plusMinutes(1);
    }

    /** Yeni kod üret, sakla, gönder. Önceki kod geçersiz olur. @throws OtpResendLimitException 3 gönderim aşıldı */
    public OtpStatus issue(com.securebank.core.model.Transaction transfer) {
        UUID id = transfer.id();
        try {
            Long sends = redis.opsForValue().increment(key(id) + ":sends");
            redis.expire(key(id) + ":sends", counterTtl);
            if (sends != null && sends > MAX_SENDS) {
                throw new OtpResendLimitException();
            }
            String code = "%06d".formatted(random.nextInt(1_000_000));
            redis.opsForValue().set(key(id), hash(id, code), TTL);
            sender.send(transfer, code);
            return status(id);
        } catch (DataAccessException e) {
            throw new OtpUnavailableException(e);
        }
    }

    /** Kodu doğrula. Doğruysa kod silinir (tekrar kullanılamaz). */
    public Verification verify(UUID id, String code) {
        Long result;
        try {
            result = redis.execute(VERIFY, List.of(key(id), key(id) + ":wrong"), hash(id, code),
                    String.valueOf(MAX_ATTEMPTS), String.valueOf(counterTtl.toSeconds()));
        } catch (DataAccessException e) {
            throw new OtpUnavailableException(e);
        }
        long n = result == null ? -2 : result;
        if (n == -1) {
            return new Verification(Outcome.VALID, MAX_ATTEMPTS);
        }
        if (n == -2) {
            return new Verification(Outcome.EXPIRED, remaining(id));
        }
        int left = (int) Math.max(0, MAX_ATTEMPTS - n);
        return new Verification(left == 0 ? Outcome.LOCKED : Outcome.INVALID, left);
    }

    /** Kalan süre ve deneme hakkı (ekran yenilenince geri sayım doğru yerden devam etsin). */
    public OtpStatus status(UUID id) {
        try {
            Long ttl = redis.getExpire(key(id));
            long seconds = ttl == null || ttl < 0 ? 0 : ttl;
            return new OtpStatus(seconds, remaining(id));
        } catch (DataAccessException e) {
            throw new OtpUnavailableException(e);
        }
    }

    private int remaining(UUID id) {
        String wrong = redis.opsForValue().get(key(id) + ":wrong");
        int used = wrong == null ? 0 : Integer.parseInt(wrong);
        return Math.max(0, MAX_ATTEMPTS - used);
    }

    private static String key(UUID id) {
        return "otp:" + id;
    }

    /** İşlem kimliğiyle tuzlanır: aynı kod iki işlemde farklı özet üretir. */
    private static String hash(UUID id, String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((id + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public enum Outcome { VALID, INVALID, EXPIRED, LOCKED }

    public record Verification(Outcome outcome, int remainingAttempts) {
    }

    /** @param expiresInSeconds 0: kod yok ya da süresi doldu */
    public record OtpStatus(long expiresInSeconds, int remainingAttempts) {
    }
}
