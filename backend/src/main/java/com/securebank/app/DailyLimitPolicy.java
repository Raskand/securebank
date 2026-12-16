package com.securebank.app;

import com.securebank.config.TransferLimitsProperties;
import com.securebank.core.exception.DailyLimitExceededException;
import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
import java.math.BigDecimal;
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
    private final BankCalendar calendar;

    public DailyLimitPolicy(TransactionQueries queries, TransferLimitsProperties limits, BankCalendar calendar) {
        this.queries = queries;
        this.limits = limits;
        this.calendar = calendar;
    }

    public record DailyLimit(LocalDate day, Money limit, Money used, Money remaining) {}

    public DailyLimit limitFor(Account account) {
        LocalDate day = calendar.today();
        String code = account.getCurrency().getCurrencyCode();
        BigDecimal limit = limits.dailyFor(code)
                .orElseThrow(() -> new IllegalStateException("Günlük limit tanımlı değil: " + code));
        BigDecimal used = queries.dailyOutgoingTotal(account.getIban(), day);
        BigDecimal remaining = limit.subtract(used).max(BigDecimal.ZERO);
        var currency = account.getCurrency();
        return new DailyLimit(day, Amounts.money(limit, currency), Amounts.money(used, currency),
                Amounts.money(remaining, currency));
    }

    /** @throws DailyLimitExceededException bugün gönderilen + bu tutar limiti aşıyorsa */
    public void check(Account from, Money amount) {
        DailyLimit daily = limitFor(from);
        if (amount.amount().compareTo(daily.remaining().amount()) > 0) {
            throw new DailyLimitExceededException(from.getIban(), daily.limit(), daily.remaining());
        }
    }
}
