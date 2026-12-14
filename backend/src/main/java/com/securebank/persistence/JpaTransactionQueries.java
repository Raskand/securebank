package com.securebank.persistence;

import com.securebank.app.TransactionQueries;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.exception.AccountNotFoundException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
class JpaTransactionQueries implements TransactionQueries {

    private final TransactionJpaRepository transactions;
    private final AccountJpaRepository accounts;
    private final JdbcTemplate jdbc;

    JpaTransactionQueries(TransactionJpaRepository transactions, AccountJpaRepository accounts, JdbcTemplate jdbc) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.jdbc = jdbc;
    }

    @Override
    public StatementTotals statementTotals(String iban, Instant from, Instant to) {
        return accountId(iban)
                .map(id -> transactions.statementTotals(id, from, to))
                .map(v -> new StatementTotals(v.getTotalIncoming(), v.getTotalOutgoing()))
                .orElse(new StatementTotals(BigDecimal.ZERO, BigDecimal.ZERO));
    }

    @Override
    public List<Transaction> topTransactions(String iban, Instant from, Instant to, int limit) {
        return accountId(iban)
                .map(id -> transactions.findTopCompleted(id, from, to, PageRequest.of(0, limit)).stream()
                        .map(TransactionEntity::toDomain).toList())
                .orElse(List.of());
    }

    private Optional<UUID> accountId(String iban) {
        return accounts.findIdsByIbanIn(List.of(Account.canonicalIban(iban))).stream().findFirst();
    }

    @Override
    public BigDecimal dailyOutgoingTotal(String iban, LocalDate day) {
        return accounts.findIdsByIbanIn(List.of(Account.canonicalIban(iban))).stream().findFirst()
                .map(id -> transactions.dailyTransferTotal(id, day))
                .orElse(BigDecimal.ZERO);
    }

    /**
     * Procedure {@code CALL} ile; INOUT parametrelerinin değerleri tek satır olarak döner. JDBC'nin
     * {@code {call …}} kaçış sözdizimi PostgreSQL sürücüsünde varsayılan olarak {@code SELECT}'e çevrilir (function
     * içindir), procedure'de çalışmaz: düz {@code CALL}. JdbcTemplate, JPA transaction'ının bağlantısını kullanır.
     * (Spring Data {@code @Procedure} JPA {@code StoredProcedureQuery} ile çalışır; PostgreSQL procedure'lerinin
     * INOUT sonuçlarını sürücü/Hibernate sürümüne göre farklı ele alır, burada açık SQL tercih edildi.)
     */
    @Override
    public MonthlySummary monthlySummary(String iban, YearMonth month) {
        UUID accountId = accounts.findIdsByIbanIn(List.of(Account.canonicalIban(iban))).stream().findFirst()
                .orElseThrow(() -> new AccountNotFoundException(iban));
        return jdbc.queryForObject("CALL sp_monthly_statement(?, ?, NULL, NULL, NULL)",
                (rs, row) -> new MonthlySummary(rs.getBigDecimal("p_total_incoming"),
                        rs.getBigDecimal("p_total_outgoing"), rs.getInt("p_transaction_count")),
                accountId, month.atDay(1));
    }

    @Override
    public Page<Transaction> pageByIban(String iban, Instant from, Instant to, Pageable pageable) {
        return accounts.findByIban(Account.canonicalIban(iban))
                .map(account -> transactions.findPage(account.getId(), from, to, pageable)
                        .map(TransactionEntity::toDomain))
                .orElse(Page.empty(pageable));
    }
}
