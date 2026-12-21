package com.securebank.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.app.IbanGenerator;
import com.securebank.app.TransactionQueries;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gün 12: veritabanı fonksiyonu, procedure ve index, gerçek PostgreSQL'de. İşlemler JDBC ile, istenen zaman damgası ve
 * durumla eklenir: gün sınırı (Türkiye saati) ve COMPLETED kuralı doğrudan sınanır.
 */
@SpringBootTest
class SqlRoutinesTest {

    private static final Logger log = LoggerFactory.getLogger(SqlRoutinesTest.class);
    private static final Currency TRY = Currency.getInstance("TRY");
    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

    @Autowired
    TransactionQueries queries;
    @Autowired
    AccountRepository accounts;
    @Autowired
    UserRepository users;
    @Autowired
    IbanGenerator ibans;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionTemplate tx;

    private Account newAccount() {
        User owner = users.save(User.create("sql-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x",
                Role.CUSTOMER));
        return accounts.save(Account.open(ibans.next(), owner, TRY));
    }

    private void insert(Account from, Account to, String amount, String status, LocalDateTime istanbulTime) {
        jdbc.update("""
                insert into transactions (id, from_account_id, to_account_id, amount, currency, status, created_at)
                values (?, ?, ?, ?::numeric, 'TRY', ?, ?)""",
                UUID.randomUUID(), from.getId(), to.getId(), amount, status,
                OffsetDateTime.of(istanbulTime, ISTANBUL.getRules().getOffset(istanbulTime)));
    }

    @Test
    void gunlukToplamTurkiyeSaatineGoreVeSadeceGidenCompleted() {
        Account mine = newAccount();
        Account other = newAccount();
        LocalDate day = LocalDate.of(2026, 12, 10);
        insert(mine, other, "100.00", "COMPLETED", day.atTime(0, 10));        // gün içinde (00:10)
        insert(mine, other, "250.50", "COMPLETED", day.atTime(23, 59));       // gün içinde (23:59)
        insert(mine, other, "999.00", "COMPLETED", day.minusDays(1).atTime(23, 50)); // önceki gün (UTC'de aynı gün!)
        insert(mine, other, "77.00", "FAILED", day.atTime(12, 0));            // gerçekleşmemiş
        insert(other, mine, "40.00", "COMPLETED", day.atTime(12, 0));         // gelen, sayılmaz

        assertThat(queries.dailyOutgoingTotal(mine.getIban(), day)).isEqualByComparingTo("350.50");
        assertThat(queries.dailyOutgoingTotal(mine.getIban(), day.minusDays(1))).isEqualByComparingTo("999.00");
        assertThat(queries.dailyOutgoingTotal(newAccount().getIban(), day)).isEqualByComparingTo("0");
    }

    @Test
    void aylikOzetProcedureu() {
        Account mine = newAccount();
        Account other = newAccount();
        insert(mine, other, "100.00", "COMPLETED", LocalDateTime.of(2026, 12, 1, 0, 5));
        insert(other, mine, "60.25", "COMPLETED", LocalDateTime.of(2026, 12, 31, 23, 55));
        insert(mine, other, "1.00", "FAILED", LocalDateTime.of(2026, 12, 15, 12, 0));
        insert(mine, other, "500.00", "COMPLETED", LocalDateTime.of(2026, 11, 30, 23, 59)); // önceki ay

        TransactionQueries.MonthlySummary december = queries.monthlySummary(mine.getIban(), YearMonth.of(2026, 12));

        assertThat(december.totalOutgoing()).isEqualByComparingTo("100.00");
        assertThat(december.totalIncoming()).isEqualByComparingTo("60.25");
        assertThat(december.transactionCount()).isEqualTo(2);
        assertThat(queries.monthlySummary(mine.getIban(), YearMonth.of(2026, 11)).totalOutgoing())
                .isEqualByComparingTo("500.00");
    }

    /**
     * EXPLAIN: fonksiyonun sorgusu bileşik index'i kullanıyor mu? Test tablosu küçük; planlayıcı küçük tabloda sıralı
     * taramayı (Seq Scan) daha ucuz bulur, bu doğru bir karardır. Index'in KULLANILABİLİR olduğunu görmek için bu
     * transaction'da sıralı tarama kapatılır ({@code SET LOCAL}: sadece bu transaction). Çıktı CI log'unda ve README'de.
     */
    @Test
    void gunlukToplamSorgusuBilesikIndexiKullanir() {
        Account mine = newAccount();
        List<String> plan = tx.execute(status -> {
            jdbc.execute("SET LOCAL enable_seqscan = off");
            return jdbc.queryForList("""
                    EXPLAIN SELECT COALESCE(SUM(t.amount), 0) FROM transactions t
                    WHERE t.from_account_id = ? AND t.status = 'COMPLETED'
                      AND COALESCE(t.completed_at, t.created_at)
                          >= ('2026-12-10'::timestamp AT TIME ZONE 'Europe/Istanbul')
                      AND COALESCE(t.completed_at, t.created_at)
                          < ('2026-12-11'::timestamp AT TIME ZONE 'Europe/Istanbul')""",
                    String.class, mine.getId());
        });

        log.info("EXPLAIN fn_daily_transfer_total sorgusu:\n{}", String.join("\n", plan));
        // Gün 18: V7'den beri fonksiyonun gerçek sorgusu (COALESCE) ve onun index'i (V8)
        assertThat(String.join("\n", plan)).contains("ix_transactions_daily_total");
    }

    @Test
    void fonksiyonDogrudanSqlIleCagrilabilir() {
        Account mine = newAccount();
        Account other = newAccount();
        insert(mine, other, "12.34", "COMPLETED", LocalDateTime.now(ISTANBUL));

        var total = jdbc.queryForObject("select fn_daily_transfer_total(?, ?)", java.math.BigDecimal.class,
                mine.getId(), LocalDate.now(ISTANBUL));
        assertThat(total).isEqualByComparingTo("12.34");
        assertThat(Money.of(total.toPlainString(), TRY).amount().scale()).isEqualTo(2);
    }

    /** Gün 12 (Gün 11 denetimi): ekstre toplamları ve en yüksek 5 işlem DB'de; sadece COMPLETED, aralık İstanbul günü. */
    @Test
    void ekstreToplamlariVeEnYuksekBesVeritabanindan() {
        Account mine = newAccount();
        Account other = newAccount();
        LocalDate day = LocalDate.of(2026, 12, 10);
        for (String amount : List.of("10.00", "70.00", "30.00", "50.00", "20.00", "60.00")) {
            insert(mine, other, amount, "COMPLETED", day.atTime(9, 0));
        }
        insert(other, mine, "5.25", "COMPLETED", day.atTime(10, 0));
        insert(mine, other, "999.00", "FAILED", day.atTime(11, 0));
        var from = day.atStartOfDay(ISTANBUL).toInstant();
        var to = day.plusDays(1).atStartOfDay(ISTANBUL).toInstant();

        var totals = queries.statementTotals(mine.getIban(), from, to);
        var top = queries.topTransactions(mine.getIban(), from, to, 5);

        assertThat(totals.totalOutgoing()).isEqualByComparingTo("240.00");
        assertThat(totals.totalIncoming()).isEqualByComparingTo("5.25");
        assertThat(top).extracting(t -> t.amount().amount().toPlainString())
                .containsExactly("70.00", "60.00", "50.00", "30.00", "20.00");
    }
}
