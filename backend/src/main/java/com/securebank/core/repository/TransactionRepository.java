package com.securebank.core.repository;

import com.securebank.core.model.Transaction;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** İşlem deposu. Kimlik = işlem id'si. */
public interface TransactionRepository extends Repository<Transaction, UUID> {

    /**
     * En yeniden eskiye sıralama. Aynı anda oluşan iki işlem için ikinci kriter id: sıralama her çalıştırmada
     * AYNI olsun (deterministik). Comparator'lar zincirlenebilir: {@code comparing → reversed → thenComparing}.
     */
    Comparator<Transaction> NEWEST_FIRST =
            Comparator.comparing(Transaction::createdAt).reversed().thenComparing(Transaction::id);

    /** Bir IBAN'ın gönderen ya da alıcı olduğu işlemler, en yeniden eskiye. */
    List<Transaction> findByIban(String iban);
}
