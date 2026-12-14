package com.securebank.app;

import com.securebank.core.concurrency.AccountLocks;
import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.service.AccountTransferService;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Gün 9: transfer uç noktasının uygulama servisi: sahiplik → idempotency → kilit → alan servisi.
 *
 * <p>Kilit: Gün 9'da hesaplar bellekte, iki HTTP isteği aynı {@link Account} nesnesini aynı anda değiştirebilir.
 * Gün 5'teki {@link AccountLocks} (IBAN sırasına göre, deadlock'suz) kullanılıyor. Gün 11'de yerini DB'de
 * {@code SELECT ... FOR UPDATE} (PESSIMISTIC_WRITE) alacak; bellek içi kilit birden çok sunucuda işe yaramaz.
 */
@Service
public class TransferApplicationService {

    private final AccountTransferService transfers;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final AccountApplicationService accountService;
    private final IdempotencyStore idempotency;
    private final AccountLocks locks;

    public TransferApplicationService(AccountTransferService transfers, AccountRepository accounts,
            TransactionRepository transactions, AccountApplicationService accountService,
            IdempotencyStore idempotency, AccountLocks locks) {
        this.transfers = transfers;
        this.accounts = accounts;
        this.transactions = transactions;
        this.accountService = accountService;
        this.idempotency = idempotency;
        this.locks = locks;
    }

    public Transaction transfer(String idempotencyKey, TransferCommand command) {
        return idempotency.execute(idempotencyKey, command.fingerprint(), Transaction.class, () -> {
            // Gönderen hesap OTURUMDAKİ kullanıcının olmalı; değilse 404 (IDOR). Alıcı bankadaki herhangi bir hesap.
            Account from = accountService.ownedAccount(command.fromIban());
            Optional<Account> to = accounts.findById(Account.canonicalIban(command.toIban()));
            if (to.isEmpty()) {
                // Alan servisi de 404 fırlatır; kilit almaya gerek yok
                return transfers.transfer(from.getIban(), command.toIban(), command.amount());
            }
            return locks.withBothLocks(from, to.get(),
                    () -> transfers.transfer(from.getIban(), to.get().getIban(), command.amount()));
        });
    }

    /** Transfer detayı: sadece taraflardan biri kullanıcının hesabıysa. */
    public Transaction get(UUID id) {
        return transactions.findById(id)
                .filter(tx -> isMine(tx.fromIban()) || isMine(tx.toIban()))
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
