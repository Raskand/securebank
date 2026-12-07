package com.securebank.core.repository;

import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import java.util.List;
import java.util.UUID;

public class InMemoryTransactionRepository extends InMemoryRepository<Transaction, UUID> implements TransactionRepository {

    public InMemoryTransactionRepository() {
        super(Transaction::id);
    }

    @Override
    public List<Transaction> findByIban(String iban) {
        String key = Account.canonicalIban(iban); // null → NPE; boşluklu/küçük harf girdi de eşleşir
        return filter(tx -> tx.fromIban().equals(key) || tx.toIban().equals(key)).stream()
                .sorted(NEWEST_FIRST)
                .toList();
    }

    /** Tüm işlemler de en yeniden eskiye. */
    @Override
    public List<Transaction> findAll() {
        return super.findAll().stream().sorted(NEWEST_FIRST).toList();
    }
}
