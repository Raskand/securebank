package com.securebank.core.concurrency;

import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
import com.securebank.core.service.TransferService;
import com.securebank.core.transfer.TransferResult;
import java.util.Objects;

/**
 * Çok thread'li ortamda güvenli transfer: {@link TransferService} iş kurallarını değiştirmeden, hesap kilitleri altında çağırır.
 *
 * <p>Kilit, kontrol ile değişikliği (check-then-act) TEK atomik adım yapar: "bakiye yeterli mi?" kontrolü ile
 * "bakiyeyi düş" arasına başka bir thread giremez. Ayrıca kilidin bırakılması, sonraki alanın kilidi alması ile
 * <i>happens-before</i> ilişkisi kurar: bir thread'in yazdığı bakiye, sonraki thread tarafından görülür
 * ({@code balance} alanı {@code volatile} olmasa bile).
 */
public final class ConcurrentTransferService {

    private final TransferService delegate;
    private final AccountLocks locks;

    public ConcurrentTransferService(TransferService delegate, AccountLocks locks) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.locks = Objects.requireNonNull(locks, "locks");
    }

    public TransferResult transfer(Account from, Account to, Money amount) {
        return locks.withBothLocks(from, to, () -> delegate.transfer(from, to, amount));
    }

    /** Para çekme. Yetersiz bakiyede {@code InsufficientBalanceException}; bakiye değişmez. */
    public void withdraw(Account account, Money amount) {
        locks.withLock(account, () -> {
            account.withdraw(amount);
            return null;
        });
    }

    /** Okuma da kilit altında: yarım kalmış bir yazmayı değil, son tutarlı değeri görmek için. */
    public Money balanceOf(Account account) {
        return locks.withLock(account, account::getBalance);
    }
}
