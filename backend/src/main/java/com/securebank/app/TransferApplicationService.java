package com.securebank.app;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.repository.TransactionRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transfer uç noktasının uygulama servisi: sahiplik → idempotency → {@link TransferExecutor} (tek transaction,
 * satır kilitleri). Bu sınıfın kendisi transaction açmaz: idempotency beklemesi (aynı anahtarla gelen ikinci istek)
 * bir DB bağlantısını ve kilidi boşuna tutmasın.
 */
@Service
public class TransferApplicationService {

    private final TransferExecutor executor;
    private final TransactionRepository transactions;
    private final AccountApplicationService accountService;
    private final IdempotencyStore idempotency;
    private final IdempotencyRecords records;

    public TransferApplicationService(TransferExecutor executor, TransactionRepository transactions,
            AccountApplicationService accountService, IdempotencyStore idempotency, IdempotencyRecords records) {
        this.executor = executor;
        this.transactions = transactions;
        this.accountService = accountService;
        this.idempotency = idempotency;
        this.records = records;
    }

    public Transaction transfer(String idempotencyKey, TransferCommand command) {
        String requestHash = command.fingerprint();
        return idempotency.execute(idempotencyKey, requestHash, Transaction.class, () -> {
            // Kalıcı kayıt: uygulama yeniden başladıysa bellek boş, ama anahtar DB'de olabilir
            Optional<IdempotencyRecords.Stored> stored = records.find(idempotencyKey);
            if (stored.isPresent()) {
                if (!stored.get().requestHash().equals(requestHash)) {
                    throw new IdempotencyKeyReusedException();
                }
                return stored.get().transaction();
            }
            // Gönderen hesap OTURUMDAKİ kullanıcının olmalı; değilse 404 (IDOR). Alıcı bankadaki herhangi bir hesap.
            Account from = accountService.ownedAccount(command.fromIban());
            return executor.transfer(
                    new TransferCommand(from.getIban(), command.toIban(), command.amount(), command.description()),
                    idempotencyKey, requestHash);
        });
    }

    /** Transfer detayı: sadece taraflardan biri kullanıcının hesabıysa. */
    @Transactional(readOnly = true)
    public Transaction get(UUID id) {
        return transactions.findById(id)
                .filter(t -> isMine(t.fromIban()) || isMine(t.toIban()))
                .orElseThrow(() -> new TransferNotFoundException(id));
    }

    private boolean isMine(String iban) {
        try {
            accountService.ownedAccount(iban);
            return true;
        } catch (AccountNotFoundException e) {
            return false;
        }
    }
}
