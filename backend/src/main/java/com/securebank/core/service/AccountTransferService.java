package com.securebank.core.service;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.exception.TransferRejectedException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.transfer.TransferValidator;
import com.securebank.core.transfer.TransferViolation;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * Uygulama servisi: IBAN'larla gelen transfer isteğini depolardan hesapları bularak yürütür, sonucu kaydeder ve denetim
 * kaydı düşer. Gün 9'da {@code @Service}, Gün 10'da {@code @Transactional} olacak.
 *
 * <p>Neden {@link TransferService} gibi {@code TransferResult} dönmüyor da exception fırlatıyor? Bu katman controller'a
 * en yakın katman; Gün 9'da {@code @RestControllerAdvice} {@link com.securebank.core.exception.BankingException}'ları
 * ProblemDetail'e çevirecek ({@code code()} → {@code ProblemDetail.code}). Ayrıca Spring {@code @Transactional}
 * unchecked exception'da rollback yapar: hata = geri al.
 *
 * <p>Bağımlılıklar constructor'dan (field injection değil): test kodu mock'ları açıkça verir, alanlar {@code final}.
 */
public class AccountTransferService {

    private final TransferValidator validator;
    private final Clock clock;

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final AuditService audit;

    public AccountTransferService(AccountRepository accounts, TransactionRepository transactions, AuditService audit) {
        this(accounts, transactions, audit, new TransferValidator());
    }

    /** Validator da constructor'dan: Gün 9'da {@code @Component} olarak enjekte edilecek, testte değiştirilebilir. */
    public AccountTransferService(AccountRepository accounts, TransactionRepository transactions, AuditService audit,
                                  TransferValidator validator) {
        this(accounts, transactions, audit, validator, Clock.systemUTC());
    }

    /**
     * Gün 12 (Gün 10–11 denetimi): işlem zamanı {@link Clock}'tan. {@code Instant.now()} testte sabitlenemez; işlemler
     * {@code createdAt}'e göre sıralandığı için (sayfalama, ekstre) sabit saatli testte sıra deterministik olmalı.
     */
    public AccountTransferService(AccountRepository accounts, TransactionRepository transactions, AuditService audit,
                                  TransferValidator validator, Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    /**
     * @throws TransferRejectedException tutar sıfır, aynı hesap ya da para birimi uyuşmazlığı (Gün 9'a kadar
     *         {@code IllegalArgumentException})
     * @throws AccountNotFoundException hesaplardan biri yok
     * @throws com.securebank.core.exception.AccountFrozenException hesaplardan biri bloke
     * @throws com.securebank.core.exception.AccountClosedException hesaplardan biri kapalı
     * @throws com.securebank.core.exception.InsufficientBalanceException bakiye yetersiz
     */
    public Transaction transfer(String fromIban, String toIban, Money amount) {
        return transfer(fromIban, toIban, amount, null);
    }

    /** Gün 10: açıklamalı transfer (işlem kaydına yazılır, ekstrede görünür). */
    public Transaction transfer(String fromIban, String toIban, Money amount, String description) {
        // Ucuz kurallar önce: geçersiz istek için depoya hiç gidilmez (test: verifyNoInteractions)
        // (bu aşamada sadece SAME_ACCOUNT / INVALID_AMOUNT çıkabilir: ikisi de girdi hatası)
        validator.validateRequest(fromIban, toIban, amount).ifPresent(v -> {
            throw new TransferRejectedException(v.reason(), v.message());
        });
        Account from = accounts.findById(fromIban).orElseThrow(() -> new AccountNotFoundException(fromIban));
        Account to = accounts.findById(toIban).orElseThrow(() -> new AccountNotFoundException(toIban));
        // Tüm kurallar (para birimi, hesap durumu, bakiye) para hareket etmeden ÖNCE: alıcı bloke ise gönderenden de
        // para çekilmez. Gün 10'da @Transactional DB'yi geri alırdı ama bellekteki nesneleri geri almaz.
        validator.validate(from, to, amount).ifPresent(v -> {
            throw toException(v, from, to);
        });

        from.withdraw(amount); // gönderen bloke/kapalı ya da bakiye yetersizse burada fırlar, hiçbir şey değişmez
        to.deposit(amount);

        accounts.save(from);
        accounts.save(to);
        Transaction tx = Transaction.completed(from.getIban(), to.getIban(), amount, description, clock.instant());
        transactions.save(tx);
        audit.record("TRANSFER", tx);
        return tx;
    }

    /**
     * Gün 17: dövizli transfer. Gönderenden {@code debited} (onun para biriminde) çekilir, alıcıya {@code credited}
     * (alıcının para biriminde) yatar. Kur ve karşı tutar dışarıdan gelir: bu katman kur servisini bilmez, uygulama
     * katmanı kuru DB kilitlerinden ÖNCE alır (dış servis çağrısı satır kilidi tutarken yapılmaz).
     */
    public Transaction transferConverted(String fromIban, String toIban, Money debited, Money credited,
                                         BigDecimal fxRate, String description) {
        validator.validateRequest(fromIban, toIban, debited).ifPresent(v -> {
            throw new TransferRejectedException(v.reason(), v.message());
        });
        Account from = accounts.findById(fromIban).orElseThrow(() -> new AccountNotFoundException(fromIban));
        Account to = accounts.findById(toIban).orElseThrow(() -> new AccountNotFoundException(toIban));
        validator.validateConversion(from, to, debited, credited).ifPresent(v -> {
            throw toException(v, from, to);
        });

        from.withdraw(debited);
        to.deposit(credited);

        accounts.save(from);
        accounts.save(to);
        Transaction tx = Transaction.completedConverted(from.getIban(), to.getIban(), debited, credited, fxRate,
                description, clock.instant());
        transactions.save(tx);
        audit.record("TRANSFER", tx);
        return tx;
    }

    /**
     * Gün 17: OTP gerektiren transferin İLK adımı. Bütün kurallar şimdi kontrol edilir (kullanıcı kodu boşuna
     * beklemesin) ama para HAREKET ETMEZ: işlem {@code PENDING_OTP} olarak kaydedilir. {@code credited}/{@code fxRate}
     * dövizli işlemde dolu (kur bu anda sabitlenir: kullanıcının önizlemede onayladığı kur), aksi halde {@code null}.
     */
    public Transaction prepare(String fromIban, String toIban, Money debited, Money credited, BigDecimal fxRate,
                               String description) {
        validator.validateRequest(fromIban, toIban, debited).ifPresent(v -> {
            throw new TransferRejectedException(v.reason(), v.message());
        });
        Account from = accounts.findById(fromIban).orElseThrow(() -> new AccountNotFoundException(fromIban));
        Account to = accounts.findById(toIban).orElseThrow(() -> new AccountNotFoundException(toIban));
        validate(from, to, debited, credited);
        Transaction pending = new Transaction(UUID.randomUUID(), from.getIban(), to.getIban(), debited,
                TransactionStatus.PENDING_OTP, clock.instant(), description, credited, fxRate);
        transactions.save(pending);
        audit.record("TRANSFER_PENDING_OTP", pending);
        return pending;
    }

    /**
     * Gün 17: OTP doğrulandı, para şimdi hareket eder. Kurallar YENİDEN kontrol edilir: kod beklenirken bakiye
     * harcanmış ya da hesap bloke edilmiş olabilir. Durum geçişi koşullu ({@code PENDING_OTP} → {@code COMPLETED}):
     * aynı işlem iki kez tamamlanamaz.
     */
    public Transaction complete(Transaction pending) {
        Account from = accounts.findById(pending.fromIban())
                .orElseThrow(() -> new AccountNotFoundException(pending.fromIban()));
        Account to = accounts.findById(pending.toIban())
                .orElseThrow(() -> new AccountNotFoundException(pending.toIban()));
        validate(from, to, pending.amount(), pending.credited());
        // Önce koşullu geçiş, SONRA para: ikinci bir onay geçişte durur, bakiyelere hiç dokunmaz (bellek içi depoda da
        // doğru; DB'de zaten tek transaction ve sonradan bir hata olursa geçiş de geri alınır).
        if (!transactions.transition(pending.id(), TransactionStatus.PENDING_OTP, TransactionStatus.COMPLETED)) {
            throw new IllegalStateException("İşlem onay beklemiyor: " + pending.id());
        }
        from.withdraw(pending.amount());
        to.deposit(pending.amountFor(to.getIban()));
        accounts.save(from);
        accounts.save(to);
        Transaction done = pending.withStatus(TransactionStatus.COMPLETED);
        audit.record("TRANSFER", done);
        return done;
    }

    /** Gün 17: onay bekleyen işlemi iptal et (para zaten hareket etmedi). Durum başka bir şeyse dokunmaz. */
    public boolean cancel(Transaction pending) {
        boolean cancelled = transactions.transition(pending.id(), TransactionStatus.PENDING_OTP,
                TransactionStatus.CANCELLED);
        if (cancelled) {
            audit.record("TRANSFER_CANCELLED", pending.withStatus(TransactionStatus.CANCELLED));
        }
        return cancelled;
    }

    private void validate(Account from, Account to, Money debited, Money credited) {
        var violation = credited == null
                ? validator.validate(from, to, debited)
                : validator.validateConversion(from, to, debited, credited);
        violation.ifPresent(v -> {
            throw toException(v, from, to);
        });
    }

    /**
     * Kural ihlalini bu katmanın diline çevirir: exception. Gün 9'da {@code @RestControllerAdvice}
     * {@code BankingException.code()} değerini ProblemDetail'e yazacak; girdi hataları 400 olacak.
     */
    private static RuntimeException toException(TransferViolation v, Account from, Account to) {
        return switch (v.reason()) {
            case SAME_ACCOUNT, INVALID_AMOUNT, CURRENCY_MISMATCH -> new TransferRejectedException(v.reason(), v.message());
            case INSUFFICIENT_BALANCE -> new InsufficientBalanceException(from.getIban());
            // Hangi hesabın neden kapalı olduğunu Account bilir: doğru tür (bloke/kapalı) ve maskeli IBAN.
            // Önce ALICI: refactor öncesi davranış (requireCanReceive(to) gönderenden önce çalışıyordu) korunur.
            // Doğrulayıcı bu nedeni üretmez: günlük limit uygulama katmanında, DB fonksiyonu ile (DailyLimitPolicy)
            case DAILY_LIMIT_EXCEEDED -> new IllegalStateException("Validator DAILY_LIMIT_EXCEEDED üretmez");
            case ACCOUNT_NOT_ACTIVE -> to.inactivity()
                    .or(from::inactivity)
                    .orElseThrow(() -> new IllegalStateException("ACCOUNT_NOT_ACTIVE ama iki hesap da aktif"));
        };
    }
}
