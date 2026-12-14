package com.securebank.app;

import com.securebank.config.CoreConfig;
import com.securebank.config.TransferLimitsProperties;
import com.securebank.core.exception.DailyLimitExceededException;
import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Gün 12: günlük transfer limiti. Bugün gönderilen toplamı veritabanındaki {@code fn_daily_transfer_total} hesaplar
 * (tek SUM, bileşik index ile); Java tarafı limitle karşılaştırır.
 *
 * <p><b>Neden kilit altında?</b> {@link #check} {@code TransferExecutor}'da gönderen hesabın satır kilidi alındıktan
 * SONRA çağrılır. Kilitsiz olsaydı aynı hesaptan aynı anda gelen iki transfer ikisi de "bugün 40.000 gönderilmiş, 10.000
 * daha olur" görüp birlikte limiti aşardı (check-then-act). Kilit, aynı hesabın transferlerini sıraya sokar.
 */
@Service
public class DailyLimitPolicy {

    private final TransactionQueries queries;
    private final TransferLimitsProperties limits;
    private final Clock clock;

    public DailyLimitPolicy(TransactionQueries queries, TransferLimitsProperties limits, Clock clock) {
        this.queries = queries;
        this.limits = limits;
        this.clock = clock;
    }

    public record DailyLimit(LocalDate day, Money limit, Money used, Money remaining) {}

    /** Bankacılık günü: Türkiye saatine göre bugün. */
    public LocalDate today() {
        return LocalDate.now(clock.withZone(CoreConfig.BANK_ZONE));
    }

    public DailyLimit limitFor(Account account) {
        LocalDate day = today();
        String currency = account.getCurrency().getCurrencyCode();
        BigDecimal limit = limits.dailyFor(currency)
                .orElseThrow(() -> new IllegalStateException("Günlük limit tanımlı değil: " + currency));
        BigDecimal used = queries.dailyOutgoingTotal(account.getIban(), day);
        BigDecimal remaining = limit.subtract(used).max(BigDecimal.ZERO);
        return new DailyLimit(day, money(limit, account), money(used, account), money(remaining, account));
    }

    /** @throws DailyLimitExceededException bugün gönderilen + bu tutar limiti aşıyorsa */
    public void check(Account from, Money amount) {
        DailyLimit daily = limitFor(from);
        if (amount.amount().compareTo(daily.remaining().amount()) > 0) {
            throw new DailyLimitExceededException(from.getIban(), daily.limit(), daily.remaining());
        }
    }

    private static Money money(BigDecimal value, Account account) {
        return Money.of(value.setScale(2).toPlainString(), account.getCurrency());
    }
}
