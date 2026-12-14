package com.securebank.app;

import com.securebank.core.model.Transaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Gün 11: sayfalı okuma portu. Çekirdeğin {@code TransactionRepository}'si sayfalama bilmiyor (Spring'siz); sayfalama
 * bir sorgu (okuma) ihtiyacı, uygulama katmanında Spring Data'nın {@link Pageable}/{@link Page} tipleriyle.
 */
public interface TransactionQueries {

    /** [from, to) aralığı; hesap yoksa boş sayfa. */
    Page<Transaction> pageByIban(String iban, Instant from, Instant to, Pageable pageable);

    /** Gün 12: hesaptan o gün (Türkiye saati) giden COMPLETED toplamı. DB fonksiyonu {@code fn_daily_transfer_total}. */
    BigDecimal dailyOutgoingTotal(String iban, LocalDate day);

    /** Gün 12: aylık özet. DB procedure'ü {@code sp_monthly_statement}. */
    MonthlySummary monthlySummary(String iban, YearMonth month);

    record MonthlySummary(BigDecimal totalIncoming, BigDecimal totalOutgoing, int transactionCount) {}
}
