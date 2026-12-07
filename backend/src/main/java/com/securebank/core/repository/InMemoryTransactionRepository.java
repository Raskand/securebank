package com.securebank.core.repository;

import com.securebank.core.model.Transaction;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class InMemoryTransactionRepository extends InMemoryRepository<Transaction, UUID> implements TransactionRepository {

    public InMemoryTransactionRepository() {
        super(Transaction::id);
    }

    @Override
    public List<Transaction> findByIban(String iban) {
        Objects.requireNonNull(iban, "iban");
        return store.values().stream()
                .filter(tx -> tx.fromIban().equals(iban) || tx.toIban().equals(iban))
                .sorted(NEWEST_FIRST)
                .toList();
    }

    /** Tüm işlemler de en yeniden eskiye. */
    @Override
    public List<Transaction> findAll() {
        return store.values().stream().sorted(NEWEST_FIRST).toList();
    }
}
