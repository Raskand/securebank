package com.securebank.app;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.repository.TransactionRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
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
    private final CurrentUserProvider currentUser;
    private final TransferRateLimiter rateLimiter;
    private final FxRateService fxRates;

    public TransferApplicationService(TransferExecutor executor, TransactionRepository transactions,
            AccountApplicationService accountService, IdempotencyStore idempotency, IdempotencyRecords records,
            CurrentUserProvider currentUser, TransferRateLimiter rateLimiter, FxRateService fxRates) {
        this.currentUser = currentUser;
        this.fxRates = fxRates;
        this.rateLimiter = rateLimiter;
        this.executor = executor;
        this.transactions = transactions;
        this.accountService = accountService;
        this.idempotency = idempotency;
        this.records = records;
    }

    public Transaction transfer(String clientKey, TransferCommand command) {
        UUID userId = currentUser.currentUser().getId();
        // Gün 17: dakikalık deneme sınırı idempotency'den ÖNCE: aynı anahtarla tekrarlar da deneme sayılır (çift
        // tıklama sınırı zorlamaz: 10/dk), sınır kaba kuvvetle anahtar denemeyi de kapsar.
        rateLimiter.check(userId);
        String requestHash = command.fingerprint();
        // Gün 13 (Gün 9 denetimi önerisi): anahtar kullanıcıyla kapsamlanır. İki kullanıcı tesadüfen (ya da kasten)
        // aynı anahtarı gönderirse birinin sonucu diğerine dönmez / diğerini 422'ye düşürmez.
        String idempotencyKey = userId + ":" + clientKey;
        return idempotency.execute(idempotencyKey, requestHash,
                () -> executeOnce(idempotencyKey, requestHash, command),
                id -> transactions.findById(id));
    }

    /** Redis anahtarı bu isteğe verdi; yine de DB'ye bak (Redis anahtarı TTL'le düşmüş ya da Redis kesintisi). */
    private Transaction executeOnce(String idempotencyKey, String requestHash, TransferCommand command) {
        Optional<Transaction> stored = storedResult(idempotencyKey, requestHash);
        if (stored.isPresent()) {
            return stored.get();
        }
        // Gönderen hesap OTURUMDAKİ kullanıcının olmalı; değilse 404 (IDOR). Alıcı bankadaki herhangi bir hesap.
        Account from = accountService.ownedAccount(command.fromIban());
        TransferCommand owned = new TransferCommand(from.getIban(), command.toIban(), command.amount(),
                command.description());
        try {
            // Gün 17: kendi hesaplarım arasında farklı para birimi → döviz. Kur DB kilitlerinden ÖNCE alınır (dış
            // servis çağrısı satır kilidi tutarken yapılmaz). Başkasının farklı para birimli hesabına transfer yine
            // 422 CURRENCY_MISMATCH (yalnızca hesaplar arası döviz bozdurma destekleniyor).
            Optional<Account> myTarget = ownedOrEmpty(command.toIban())
                    .filter(to -> !to.getCurrency().equals(from.getCurrency())
                            && command.amount().currency().equals(from.getCurrency()));
            if (myTarget.isPresent()) {
                FxQuote quote = fxRates.rate(from.getCurrency().getCurrencyCode(),
                        myTarget.get().getCurrency().getCurrencyCode());
                return executor.transferConverted(owned, quote.convert(command.amount()), quote.rate(),
                        idempotencyKey, requestHash);
            }
            return executor.transfer(owned, idempotencyKey, requestHash);
        } catch (DataIntegrityViolationException e) {
            // İkinci savunma hattı (Gün 17): Redis devre dışıyken aynı anahtarla eşzamanlı iki istek ikisi de buraya
            // gelebilir. İkincinin commit'i uq_transactions_idempotency_key'e takıldı ve GERİ ALINDI (para hareket
            // etmedi); kazananın sonucu döner.
            return storedResult(idempotencyKey, requestHash).orElseThrow(() -> e);
        }
    }

    private Optional<Transaction> storedResult(String idempotencyKey, String requestHash) {
        Optional<IdempotencyRecords.Stored> stored = records.find(idempotencyKey);
        if (stored.isPresent() && !stored.get().requestHash().equals(requestHash)) {
            throw new IdempotencyKeyReusedException();
        }
        return stored.map(IdempotencyRecords.Stored::transaction);
    }

    /** Transfer detayı: sadece taraflardan biri kullanıcının hesabıysa. */
    @Transactional(readOnly = true)
    public Transaction get(UUID id) {
        return transactions.findById(id)
                .filter(t -> isMine(t.fromIban()) || isMine(t.toIban()))
                .orElseThrow(() -> new TransferNotFoundException(id));
    }

    private Optional<Account> ownedOrEmpty(String iban) {
        try {
            return Optional.of(accountService.ownedAccount(iban));
        } catch (AccountNotFoundException e) {
            return Optional.empty();
        }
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
