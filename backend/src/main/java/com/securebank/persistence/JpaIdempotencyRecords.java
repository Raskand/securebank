package com.securebank.persistence;

import com.securebank.app.IdempotencyRecords;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 10: başarılı transferin Idempotency-Key'i {@code transactions.idempotency_key} (UNIQUE) sütununda. Bellek içi
 * depo uygulama yeniden başlayınca boşalır; DB kaydı kalır: aynı anahtarla gelen istek yeniden başlatmadan sonra da
 * ikinci kez para göndermez.
 */
@Repository
class JpaIdempotencyRecords implements IdempotencyRecords {

    private final TransactionJpaRepository transactions;

    JpaIdempotencyRecords(TransactionJpaRepository transactions) {
        this.transactions = transactions;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Stored> find(String key) {
        return transactions.findByIdempotencyKey(key)
                .map(entity -> new Stored(entity.toDomain(), entity.getRequestHash()));
    }

    @Override
    @Transactional
    public void attach(UUID transactionId, String key, String requestHash, String description) {
        transactions.findById(transactionId).orElseThrow().markIdempotent(key, requestHash, description);
    }
}
