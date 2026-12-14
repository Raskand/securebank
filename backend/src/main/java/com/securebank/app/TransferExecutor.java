package com.securebank.app;

import com.securebank.core.model.Transaction;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.service.AccountTransferService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 11: para transferinin TEK transaction'ı.
 *
 * <ol>
 *   <li>İki hesap satırı hesap kimliği sırasıyla {@code SELECT ... FOR UPDATE} ile kilitlenir (deadlock'suz).</li>
 *   <li>Alan servisi kuralları kontrol eder, bakiyeleri değiştirir, işlem kaydını ve audit'i yazar.</li>
 *   <li>Idempotency anahtarı işlem kaydına yazılır.</li>
 *   <li>Commit: satır kilitleri burada bırakılır. Herhangi bir adımda RuntimeException → rollback, hiçbir şey yazılmaz.</li>
 * </ol>
 *
 * <p><b>Neden ayrı bir bean?</b> {@code @Transactional} Spring proxy'si ile çalışır; aynı sınıfın içinden
 * {@code this.transfer(...)} çağrısı proxy'den geçmez ve transaction AÇILMAZ (self-invocation). Idempotency sarmalayıcısı
 * {@code TransferApplicationService}'te, transaction burada: çağrı bean'ler arasında.
 *
 * <p><b>İzolasyon:</b> varsayılan (PostgreSQL: READ COMMITTED). Satır kilidi sayesinde yeterli: kilidi alan transaction
 * satırın en son commit edilmiş hâlini okur; kilit bırakılana kadar kimse onu değiştiremez. SERIALIZABLE, aynı garantiyi
 * kilitsiz ama "serialization failure" ile yeniden deneme gerektirerek verirdi.
 *
 * <p>Gün 10'daki bellek içi kilit + {@code TransactionTemplate} kaldırıldı: tek JVM'de geçerliydi; DB kilidi birden çok
 * sunucu örneğinde de geçerli.
 */
@Service
public class TransferExecutor {

    private final AccountTransferService transfers;
    private final AccountRepository accounts;
    private final IdempotencyRecords records;

    public TransferExecutor(AccountTransferService transfers, AccountRepository accounts, IdempotencyRecords records) {
        this.transfers = transfers;
        this.accounts = accounts;
        this.records = records;
    }

    @Transactional
    public Transaction transfer(TransferCommand command, String idempotencyKey, String requestHash) {
        accounts.lockForUpdate(List.of(command.fromIban(), command.toIban()));
        Transaction done = transfers.transfer(command.fromIban(), command.toIban(), command.amount(),
                command.description());
        records.attach(done.id(), idempotencyKey, requestHash);
        return done;
    }
}
