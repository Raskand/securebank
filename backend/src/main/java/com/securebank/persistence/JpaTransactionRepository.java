package com.securebank.persistence;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.repository.TransactionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Gün 10: {@link TransactionRepository} portunun JPA adaptörü. */
@Repository
@Transactional(readOnly = true)
class JpaTransactionRepository implements TransactionRepository {

    private final TransactionJpaRepository transactions;
    private final AccountJpaRepository accounts;
    /** Gün 18 (Gün 17 fix denetimi önerisi): completed_at uygulamanın saatinden; testte sabitlenebilir. */
    private final Clock clock;

    JpaTransactionRepository(TransactionJpaRepository transactions, AccountJpaRepository accounts, Clock clock) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Transaction save(Transaction tx) {
        // İşlem kaydı sadece eklenir (append-only); aynı kimlikle ikinci kayıt PK ihlali olur. Gün 11: önceden burada
        // existsById + merge = 2 gereksiz SELECT vardı; Persistable ile tek INSERT.
        var from = accounts.findByIban(tx.fromIban()).orElseThrow(() -> new AccountNotFoundException(tx.fromIban()));
        var to = accounts.findByIban(tx.toIban()).orElseThrow(() -> new AccountNotFoundException(tx.toIban()));
        transactions.save(TransactionEntity.create(tx, from, to));
        return tx;
    }

    @Override
    @Transactional
    public boolean transition(UUID id, TransactionStatus expected, TransactionStatus next) {
        // Gün 17 fix: tamamlanma anı kaydedilir; günlük limit onay gününe göre sayılır (V7)
        Instant completedAt = next == TransactionStatus.COMPLETED ? clock.instant() : null;
        return transactions.transition(id, expected, next, completedAt) == 1;
    }

    @Override
    public Optional<Transaction> findById(UUID id) {
        return transactions.findById(id).map(TransactionEntity::toDomain);
    }

    @Override
    public List<Transaction> findAll() {
        return transactions.findAll().stream().map(TransactionEntity::toDomain).toList();
    }

    @Override
    public List<Transaction> findByIban(String iban) {
        return accounts.findByIban(Account.canonicalIban(iban))
                .map(account -> transactions.findByAccountId(account.getId()).stream()
                        .map(TransactionEntity::toDomain).toList())
                .orElse(List.of());
    }

    @Override
    @Transactional
    public boolean deleteById(UUID id) {
        if (!transactions.existsById(id)) {
            return false;
        }
        transactions.deleteById(id);
        return true;
    }
}
