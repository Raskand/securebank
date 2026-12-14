package com.securebank.app;

import com.securebank.api.common.ApiException;
import com.securebank.core.concurrency.AccountLocks;
import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.service.AccountTransferService;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Transfer uç noktasının uygulama servisi: sahiplik → idempotency → kilit → transaction → alan servisi.
 *
 * <p><b>Gün 10: transaction.</b> Para hareketi artık DB'de: iki bakiye güncellemesi, işlem kaydı, idempotency anahtarı
 * ve audit kaydı TEK transaction'da. Biri başarısız olursa hepsi geri alınır (gönderenden düşüp alıcıya eklenmeyen
 * para olmaz).
 *
 * <p><b>Kilidin kapsamı commit'i içermeli.</b> Sıra: kilit al → transaction başlat → oku/yaz → COMMIT → kilidi bırak.
 * Tersi ({@code @Transactional} metodun içinde kilit) yanlış olurdu: kilit metot dönmeden bırakılır, commit ise metot
 * döndükten sonra olur; aradaki boşlukta ikinci istek kilidi alıp henüz commit edilmemiş (eski) bakiyeyi okur → lost
 * update. Bu yüzden burada {@code @Transactional} yerine kilidin İÇİNDE {@link TransactionTemplate}.
 *
 * <p>Sınır: {@link AccountLocks} tek JVM'de geçerli. İki sunucu örneği aynı hesabı aynı anda değiştirebilir; Gün 11'de
 * kilit veritabanına taşınıyor ({@code SELECT ... FOR UPDATE}).
 */
@Service
public class TransferApplicationService {

    private final AccountTransferService transfers;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final AccountApplicationService accountService;
    private final IdempotencyStore idempotency;
    private final IdempotencyRecords records;
    private final AccountLocks locks;
    private final TransactionTemplate tx;

    public TransferApplicationService(AccountTransferService transfers, AccountRepository accounts,
            TransactionRepository transactions, AccountApplicationService accountService,
            IdempotencyStore idempotency, IdempotencyRecords records, AccountLocks locks, TransactionTemplate tx) {
        this.transfers = transfers;
        this.accounts = accounts;
        this.transactions = transactions;
        this.accountService = accountService;
        this.idempotency = idempotency;
        this.records = records;
        this.locks = locks;
        this.tx = tx;
    }

    public Transaction transfer(String idempotencyKey, TransferCommand command) {
        String requestHash = command.fingerprint();
        return idempotency.execute(idempotencyKey, requestHash, Transaction.class, () -> {
            // Kalıcı kayıt: uygulama yeniden başladıysa bellek boş, ama anahtar DB'de olabilir
            Optional<IdempotencyRecords.Stored> stored = records.find(idempotencyKey);
            if (stored.isPresent()) {
                if (!stored.get().requestHash().equals(requestHash)) {
                    throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "IDEMPOTENCY_KEY_REUSED",
                            "Bu Idempotency-Key farklı bir istekle kullanılmış.");
                }
                return stored.get().transaction();
            }
            // Gönderen hesap OTURUMDAKİ kullanıcının olmalı; değilse 404 (IDOR). Alıcı bankadaki herhangi bir hesap.
            Account from = accountService.ownedAccount(command.fromIban());
            Optional<Account> to = accounts.findById(Account.canonicalIban(command.toIban()));
            if (to.isEmpty()) {
                return transfers.transfer(from.getIban(), command.toIban(), command.amount()); // 404 fırlatır
            }
            return locks.withBothLocks(from, to.get(), () -> tx.execute(status -> {
                Transaction done = transfers.transfer(from.getIban(), to.get().getIban(), command.amount());
                records.attach(done.id(), idempotencyKey, requestHash, command.description());
                return done;
            }));
        });
    }

    /** Transfer detayı: sadece taraflardan biri kullanıcının hesabıysa. */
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
