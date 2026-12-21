package com.securebank.app;

import com.securebank.app.event.TransferCompleted;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.service.AccountTransferService;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 11: para transferinin TEK transaction'ı.
 *
 * <ol>
 *   <li>İki hesap satırı hesap kimliği sırasıyla {@code SELECT ... FOR UPDATE} ile kilitlenir (deadlock'suz).</li>
 *   <li>Günlük limit (Gün 12, DB fonksiyonu) kilit altında kontrol edilir.</li>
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
    private final DailyLimitPolicy dailyLimit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public TransferExecutor(AccountTransferService transfers, AccountRepository accounts, IdempotencyRecords records,
            DailyLimitPolicy dailyLimit, ApplicationEventPublisher events, Clock clock) {
        this.transfers = transfers;
        this.accounts = accounts;
        this.records = records;
        this.dailyLimit = dailyLimit;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Gün 18: olay transaction İÇİNDE yayınlanır ama Kafka'ya gönderim {@code AFTER_COMMIT} dinleyicisinde
     * ({@code KafkaTransferEventPublisher}). Rollback olursa olay hiç gitmez.
     */
    private Transaction published(Transaction done) {
        if (done.status() == TransactionStatus.COMPLETED) {
            events.publishEvent(TransferCompleted.of(done, clock.instant()));
        }
        return done;
    }

    @Transactional
    public Transaction transfer(TransferCommand command, String idempotencyKey, String requestHash) {
        accounts.lockForUpdate(List.of(command.fromIban(), command.toIban()));
        // Gün 12: günlük limit KİLİT ALTINDA (aynı hesaptan eşzamanlı iki transfer birlikte limiti aşamasın).
        // Para birimi uyuşmuyorsa, hesap yoksa ya da taraflardan biri bloke/kapalıysa alan servisi zaten reddeder;
        // limit onlardan önce konuşmasın (Gün 12 denetimi: bloke hesaba "yarın dene" demek yanlış yönlendirme).
        boolean receiverActive = accounts.findById(command.toIban())
                .map(to -> to.inactivity().isEmpty()).orElse(false);
        accounts.findById(command.fromIban())
                .filter(from -> receiverActive && from.inactivity().isEmpty())
                .filter(from -> from.getCurrency().equals(command.amount().currency()))
                .ifPresent(from -> dailyLimit.check(from, command.amount()));
        Transaction done = transfers.transfer(command.fromIban(), command.toIban(), command.amount(),
                command.description());
        records.attach(done.id(), idempotencyKey, requestHash);
        return published(done);
    }

    /**
     * Gün 17: dövizli transfer, aynı transaction ve kilit düzeni. Kur ve karşı tutar çağıranda (kilitlerden ÖNCE)
     * hesaplandı. Günlük limit gönderilen tutar üzerinden (gönderenin para biriminde).
     */
    @Transactional
    public Transaction transferConverted(TransferCommand command, Money credited, BigDecimal fxRate,
            String idempotencyKey, String requestHash) {
        accounts.lockForUpdate(List.of(command.fromIban(), command.toIban()));
        boolean receiverActive = accounts.findById(command.toIban())
                .map(to -> to.inactivity().isEmpty()).orElse(false);
        accounts.findById(command.fromIban())
                .filter(from -> receiverActive && from.inactivity().isEmpty())
                .filter(from -> from.getCurrency().equals(command.amount().currency()))
                .ifPresent(from -> dailyLimit.check(from, command.amount()));
        Transaction done = transfers.transferConverted(command.fromIban(), command.toIban(), command.amount(),
                credited, fxRate, command.description());
        records.attach(done.id(), idempotencyKey, requestHash);
        return published(done);
    }

    /**
     * Gün 17: OTP gerektiren transferin ilk adımı: aynı kilit ve kurallar (günlük limit dahil), ama para hareket
     * etmez; işlem {@code PENDING_OTP}. Kilit burada da alınıyor: kuralların okunduğu bakiye ile aynı anda gelen
     * başka bir transferin yazdığı bakiye çakışmasın (aynı READ COMMITTED gerekçesi).
     */
    @Transactional
    public Transaction prepareOtp(TransferCommand command, Money credited, BigDecimal fxRate, String idempotencyKey,
            String requestHash) {
        accounts.lockForUpdate(List.of(command.fromIban(), command.toIban()));
        checkDailyLimit(command);
        Transaction pending = transfers.prepare(command.fromIban(), command.toIban(), command.amount(), credited,
                fxRate, command.description());
        records.attach(pending.id(), idempotencyKey, requestHash);
        return pending;
    }

    /**
     * Gün 17: OTP doğrulandı. Kilit + günlük limit + kurallar yeniden (kod beklenirken durum değişmiş olabilir),
     * para hareketi ve koşullu {@code PENDING_OTP → COMPLETED} geçişi tek transaction'da.
     */
    @Transactional
    public Transaction completePending(Transaction pending) {
        accounts.lockForUpdate(List.of(pending.fromIban(), pending.toIban()));
        checkDailyLimit(new TransferCommand(pending.fromIban(), pending.toIban(), pending.amount(),
                pending.description()));
        return published(transfers.complete(pending));
    }

    @Transactional
    public boolean cancelPending(Transaction pending) {
        return transfers.cancel(pending);
    }

    private void checkDailyLimit(TransferCommand command) {
        boolean receiverActive = accounts.findById(command.toIban())
                .map(to -> to.inactivity().isEmpty()).orElse(false);
        accounts.findById(command.fromIban())
                .filter(from -> receiverActive && from.inactivity().isEmpty())
                .filter(from -> from.getCurrency().equals(command.amount().currency()))
                .ifPresent(from -> dailyLimit.check(from, command.amount()));
    }
}
