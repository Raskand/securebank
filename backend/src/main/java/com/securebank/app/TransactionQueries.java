package com.securebank.app;

import com.securebank.core.model.Transaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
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

    /**
     * Gün 12 (Gün 11 denetimi): ekstre toplamları VERİTABANINDA ({@code SUM … FILTER}, tek tarama, bileşik index).
     * Önceden ekstre aralıktaki tüm işlemleri belleğe çekip Java'da topluyordu; 10.000 işlemlik hesapta sunucu tarafı
     * sayfalamanın kazancını siliyordu.
     */
    StatementTotals statementTotals(String iban, Instant from, Instant to);

    /** En yüksek {@code limit} gerçekleşmiş işlem (tutar büyükten küçüğe, eşitlikte en yeni önce). */
    List<Transaction> topTransactions(String iban, Instant from, Instant to, int limit);

    record StatementTotals(BigDecimal totalIncoming, BigDecimal totalOutgoing) {}
}
