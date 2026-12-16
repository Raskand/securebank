package com.securebank.security;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Gün 13: brute-force koruması (Redis). Anahtar: {@code login:fail:<kullanıcı adı>}, değer: deneme sayısı.
 *
 * <p><b>Fix (Gün 13 denetimi): hak, şifre kontrolünden ÖNCE ayrılır.</b> İlk sürümde önce sayaç okunuyor, sonra yavaş
 * BCrypt çalışıyor, sayaç ancak sonra artıyordu (check-then-act): aynı anda gelen 100 istek sayacı 0 görüp 100 şifreyi
 * birden deneyebiliyordu. Şimdi her deneme önce {@link #reserve} ile sayacı ATOMİK artırır ve sonucu karar verir:
 * {@value #MAX_FAILURES}'i aşan deneme şifreye hiç bakılmadan 423 alır. Başarıda sayaç silinir.
 *
 * <p><b>Lua betiği:</b> {@code INCR} ve (ilk artırmada) {@code EXPIRE} Redis'te TEK atomik adım. Ayrı iki komutta, aradaki
 * bir hata/kesinti TTL'siz (sonsuz) bir kilit bırakabilirdi; önceki {@code SET NX EX} + {@code INCR} çözümünde de
 * anahtarın ömrü ikisinin arasında biterse {@code INCR} TTL'siz anahtar yaratabiliyordu.
 *
 * <p><b>Kilit süresi:</b> sınıra ulaşan (5.) hatada TTL 15 dakikaya yenilenir; kilit her zaman tam 15 dk sürer (pencere
 * ilk hatadan başladığı için önceden 5. hata 14. dakikada gelirse kilit ~1 dk sürüyordu).
 *
 * <p>Olmayan kullanıcı adı da aynı şekilde sayılır/kilitlenir (varlık sızmasın). Bilinen sınır: kullanıcı adı bazlı kilit
 * başkasını kilitlemeye (DoS) izin verir; IP bazlı hız sınırı Gün 17'de.
 */
@Service
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return n""", Long.class);

    private static final DefaultRedisScript<Long> DECREMENT_IF_POSITIVE = new DefaultRedisScript<>("""
            local n = tonumber(redis.call('GET', KEYS[1]) or '0')
            if n > 0 then return redis.call('DECR', KEYS[1]) end
            return 0""", Long.class);

    private final StringRedisTemplate redis;

    public LoginAttemptService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    private static String key(String username) {
        return "login:fail:" + username.trim().toLowerCase(Locale.ROOT);
    }

    /** Bir deneme hakkı ayırır. @return bu denemenin sırası (1'den); {@value #MAX_FAILURES}'ten büyükse kilitli. */
    public long reserve(String username) {
        Long n = redis.execute(INCREMENT_WITH_TTL, List.of(key(username)), String.valueOf(WINDOW.toSeconds()));
        return n == null ? 1 : n;
    }

    public boolean isOverLimit(long attempt) {
        return attempt > MAX_FAILURES;
    }

    /** Başarısız deneme sınıra ulaştıysa kilit tam pencere kadar sürsün. */
    public void failed(String username, long attempt) {
        if (attempt == MAX_FAILURES) {
            redis.expire(key(username), WINDOW);
        }
    }

    public Duration lockRemaining(String username) {
        Long ttl = redis.getExpire(key(username));
        return ttl == null || ttl < 1 ? Duration.ofSeconds(1) : Duration.ofSeconds(ttl);
    }

    /**
     * Ayrılan hakkı geri ver (giriş altyapı hatası yüzünden yapılamadıysa). Sayaç 0'ın altına inmesin diye Lua: anahtar
     * yoksa ya da 0'sa dokunma.
     */
    public void release(String username) {
        redis.execute(DECREMENT_IF_POSITIVE, List.of(key(username)));
    }

    public void reset(String username) {
        redis.delete(key(username));
    }
}
