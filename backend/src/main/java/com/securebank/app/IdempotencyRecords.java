package com.securebank.app;

import com.securebank.core.model.Transaction;
import java.util.Optional;
import java.util.UUID;

/** Gün 10: Idempotency-Key'in kalıcı kaydı (port; gerçekleştirmesi persistence paketinde, DB). */
public interface IdempotencyRecords {

    record Stored(Transaction transaction, String requestHash) {}

    Optional<Stored> find(String key);

    /** Transfer kaydına anahtarı ve istek özetini yazar; çağıranın transaction'ına katılır. */
    void attach(UUID transactionId, String key, String requestHash, String description);
}
