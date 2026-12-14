package com.securebank.persistence;

import com.securebank.app.TransactionQueries;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
class JpaTransactionQueries implements TransactionQueries {

    private final TransactionJpaRepository transactions;
    private final AccountJpaRepository accounts;

    JpaTransactionQueries(TransactionJpaRepository transactions, AccountJpaRepository accounts) {
        this.transactions = transactions;
        this.accounts = accounts;
    }

    @Override
    public Page<Transaction> pageByIban(String iban, Instant from, Instant to, Pageable pageable) {
        return accounts.findByIban(Account.canonicalIban(iban))
                .map(account -> transactions.findPage(account.getId(), from, to, pageable)
                        .map(TransactionEntity::toDomain))
                .orElse(Page.empty(pageable));
    }
}
