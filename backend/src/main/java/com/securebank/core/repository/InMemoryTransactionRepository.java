package com.securebank.core.repository;

import com.securebank.core.model.Transaction;
import java.util.ArrayList;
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
        List<Transaction> list = new ArrayList<>(filter(tx -> tx.fromIban().equals(iban) || tx.toIban().equals(iban)));
        list.sort(NEWEST_FIRST); // List.sort + Comparator (Gün 4'te aynı iş Stream ile)
        return List.copyOf(list);
    }

    /** Tüm işlemler de en yeniden eskiye. */
    @Override
    public List<Transaction> findAll() {
        List<Transaction> list = new ArrayList<>(super.findAll());
        list.sort(NEWEST_FIRST);
        return List.copyOf(list);
    }
}
