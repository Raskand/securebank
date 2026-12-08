package com.securebank.core.concurrency;

import com.securebank.core.model.Account;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Hesap başına bir {@link ReentrantLock}. Anahtar IBAN.
 *
 * <p><b>Neden kilit {@code Account} içinde değil?</b> {@code Account} bir alan (domain) nesnesi; kilit ise bu süreçteki
 * eşzamanlılık detayı. Gün 10'da hesaplar veritabanından her istekte YENİ nesne olarak gelecek; nesnenin içindeki kilit
 * iki isteği birbirinden korumaz. Orada kilidin yerini DB alacak ({@code SELECT ... FOR UPDATE} / {@code @Version}).
 *
 * <p><b>Neden {@code computeIfAbsent}?</b> "yoksa oluştur ve koy" iki adımdır; düz {@code HashMap} ile iki thread aynı IBAN
 * için İKİ farklı kilit oluşturabilir ve kilit hiçbir şeyi korumaz. {@link ConcurrentHashMap#computeIfAbsent} bunu atomik yapar.
 *
 * <p><b>Bilinen sınır:</b> map hiç küçülmez; görülen her IBAN için kilit süreç boyunca kalır. Deney ve testler için sorun
 * değil. Kilit Gün 10'da veritabanına ({@code FOR UPDATE}) taşınınca bu sınıf kalkacak; kalsaydı {@code Striped} kilit
 * (sabit sayıda kilit, IBAN hash'ine göre) ya da zayıf referanslı bir map gerekirdi.
 */
public final class AccountLocks {

    private final ConcurrentMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    ReentrantLock lockFor(Account account) {
        return locks.computeIfAbsent(account.getIban(), iban -> new ReentrantLock());
    }

    /** Tek hesap üzerinde kritik bölge. */
    public <T> T withLock(Account account, Supplier<T> action) {
        ReentrantLock lock = lockFor(Objects.requireNonNull(account, "account"));
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock(); // finally: action exception fırlatsa da kilit bırakılır
        }
    }

    /**
     * İki hesabı birden kilitler. <b>Sıra her zaman IBAN'a göre</b> (küçük önce), çağıranın from/to sırasına göre DEĞİL.
     * A→B ve B→A aynı anda gelse de ikisi de önce A'yı ister: döngüsel bekleme oluşamaz, deadlock imkânsız.
     */
    public <T> T withBothLocks(Account a, Account b, Supplier<T> action) {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        if (a.getIban().equals(b.getIban())) {
            return withLock(a, action); // aynı hesap: tek kilit (iki kez unlock'u önler)
        }
        Account first = a.getIban().compareTo(b.getIban()) < 0 ? a : b;
        Account second = first == a ? b : a;

        ReentrantLock firstLock = lockFor(first);
        ReentrantLock secondLock = lockFor(second);
        firstLock.lock();
        try {
            secondLock.lock();
            try {
                return action.get();
            } finally {
                secondLock.unlock();
            }
        } finally {
            firstLock.unlock(); // ters sırada bırakılır
        }
    }
}
