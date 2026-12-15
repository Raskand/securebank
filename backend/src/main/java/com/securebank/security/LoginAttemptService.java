package com.securebank.security;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Gün 13: brute-force koruması (Redis). Anahtar: {@code login:fail:<kullanıcı adı>}, değer: başarısız deneme sayısı,
 * ömür: ilk hatadan itibaren 15 dakika. 5 başarısız denemeden sonra 15 dakika boyunca giriş reddedilir (423), doğru
 * şifreyle bile. Başarılı girişte sayaç silinir.
 *
 * <ul>
 *   <li><b>Neden Redis?</b> Birden çok sunucu örneği aynı sayacı görür; TTL ile kendiliğinden temizlenir; DB'ye her
 *       hatalı denemede yazmak (ve kilitlemek) yük altında pahalı.</li>
 *   <li><b>Neden önce {@code SET NX EX}, sonra {@code INCR}?</b> Klasik "INCR, sonuç 1 ise EXPIRE" iki komuttur: arada
 *       süreç ölürse anahtar TTL'siz kalır ve kullanıcı sonsuza kadar kilitlenir. Önce TTL'li anahtarı yoksa oluşturmak
 *       ({@code SET key 0 NX EX 900}) sonra artırmak: {@code INCR} TTL'yi korur, kalıcı kilit oluşamaz.</li>
 *   <li><b>Kullanıcı var mı yok mu fark etmez:</b> olmayan bir kullanıcı adı da aynı şekilde kilitlenir; yoksa kilit
 *       davranışı kullanıcı adının varlığını sızdırırdı.</li>
 * </ul>
 * Bilinen sınır: kullanıcı adı bazlı kilit, saldırganın başkasını kilitlemesine (DoS) izin verir; IP bazlı hız sınırı
 * (Gün 17, rate limiting) ile birlikte düşünülmeli.
 */
@Service
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final StringRedisTemplate redis;

    public LoginAttemptService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    private static String key(String username) {
        return "login:fail:" + username.trim().toLowerCase(Locale.ROOT);
    }

    /** Kilitliyse kalan süre. */
    public Optional<Duration> lockRemaining(String username) {
        String value = redis.opsForValue().get(key(username));
        if (value == null || Long.parseLong(value) < MAX_FAILURES) {
            return Optional.empty();
        }
        Long ttl = redis.getExpire(key(username));
        return Optional.of(ttl == null || ttl < 1 ? Duration.ofSeconds(1) : Duration.ofSeconds(ttl));
    }

    /** @return bu hatayla birlikte deneme sayısı */
    public long recordFailure(String username) {
        String key = key(username);
        redis.opsForValue().setIfAbsent(key, "0", WINDOW);
        Long count = redis.opsForValue().increment(key);
        return count == null ? 1 : count;
    }

    public void reset(String username) {
        redis.delete(key(username));
    }
}
