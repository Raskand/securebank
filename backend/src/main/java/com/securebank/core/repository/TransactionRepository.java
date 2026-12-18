package com.securebank.core.repository;

import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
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

    /**
     * Gün 17: koşullu durum geçişi ({@code expected} → {@code next}). İşlem kaydı dışında hiçbir alan değişmez.
     * Koşul veritabanında ({@code UPDATE ... WHERE status = expected}): aynı OTP'yi iki istek birden onaylasa bile
     * yalnızca biri geçişi yapar.
     *
     * @return geçiş yapıldıysa {@code true}; işlem yok ya da durumu {@code expected} değilse {@code false}
     */
    boolean transition(UUID id, TransactionStatus expected, TransactionStatus next);
}
