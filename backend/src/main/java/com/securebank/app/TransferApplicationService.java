package com.securebank.app;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.exception.BankingException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import com.securebank.core.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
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
    private final OtpPolicy otpPolicy;
    private final OtpService otp;
    private final Clock clock;
    private final Duration pendingMaxAge;

    public TransferApplicationService(TransferExecutor executor, TransactionRepository transactions,
            AccountApplicationService accountService, IdempotencyStore idempotency, IdempotencyRecords records,
            CurrentUserProvider currentUser, TransferRateLimiter rateLimiter, FxRateService fxRates,
            OtpPolicy otpPolicy, OtpService otp, Clock clock,
            @Value("${securebank.transfers.otp-pending-max-age:10m}") Duration pendingMaxAge) {
        this.clock = clock;
        this.pendingMaxAge = pendingMaxAge;
        this.otpPolicy = otpPolicy;
        this.otp = otp;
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
        return transfer(clientKey, command, null);
    }

    /**
     * @param expectedFxRate Gün 17 fix: dövizli transferde kullanıcının önizlemede gördüğü kur (isteğe bağlı). Verildiyse
     *                       ve işlem anındaki kurdan farklıysa 409 FX_RATE_CHANGED; kullanıcı habersiz başka kurla
     *                       işlem yapmaz.
     */
    public Transaction transfer(String clientKey, TransferCommand command, BigDecimal expectedFxRate) {
        UUID userId = currentUser.currentUser().getId();
        // Gün 17: dakikalık deneme sınırı idempotency'den ÖNCE: aynı anahtarla tekrarlar da deneme sayılır (çift
        // tıklama sınırı zorlamaz: 10/dk), sınır kaba kuvvetle anahtar denemeyi de kapsar.
        rateLimiter.check(userId);
        String requestHash = command.fingerprint();
        // Gün 13 (Gün 9 denetimi önerisi): anahtar kullanıcıyla kapsamlanır. İki kullanıcı tesadüfen (ya da kasten)
        // aynı anahtarı gönderirse birinin sonucu diğerine dönmez / diğerini 422'ye düşürmez.
        String idempotencyKey = userId + ":" + clientKey;
        return idempotency.execute(idempotencyKey, requestHash,
                () -> executeOnce(idempotencyKey, requestHash, command, expectedFxRate),
                id -> transactions.findById(id));
    }

    /** Redis anahtarı bu isteğe verdi; yine de DB'ye bak (Redis anahtarı TTL'le düşmüş ya da Redis kesintisi). */
    private Transaction executeOnce(String idempotencyKey, String requestHash, TransferCommand command,
            BigDecimal expectedFxRate) {
        Optional<Transaction> stored = storedResult(idempotencyKey, requestHash);
        if (stored.isPresent()) {
            return stored.get();
        }
        // Gönderen hesap OTURUMDAKİ kullanıcının olmalı; değilse 404 (IDOR). Alıcı bankadaki herhangi bir hesap.
        Account from = accountService.ownedAccount(command.fromIban());
        TransferCommand owned = new TransferCommand(from.getIban(), command.toIban(), command.amount(),
                command.description());
        // Gün 17: kendi hesaplarım arasında farklı para birimi → döviz. Kur DB kilitlerinden ÖNCE alınır (dış servis
        // çağrısı satır kilidi tutarken yapılmaz). Başkasının farklı para birimli hesabına transfer yine 422
        // CURRENCY_MISMATCH (yalnızca hesaplar arası döviz bozdurma destekleniyor).
        Optional<FxQuote> fx = ownedOrEmpty(command.toIban())
                .filter(to -> !to.getCurrency().equals(from.getCurrency())
                        && command.amount().currency().equals(from.getCurrency()))
                .map(to -> fxRates.rate(from.getCurrency().getCurrencyCode(), to.getCurrency().getCurrencyCode()));
        // Gün 20 (Gün 19 denetimi, Sorun 1): devre kesici açıkken gelen "son bilinen kur" yalnızca GÖSTERİM içindir.
        // Onunla para çevrilmez: piyasa bir saat içinde oynadıysa kullanıcı eski kurdan lehine bozdurabilir, kur riski
        // bankada kalır. Fiyat kaynağı düşünce döviz işlemi durur (503), önizleme "son bilinen kur" der.
        if (fx.isPresent() && fx.get().fallback()) {
            throw new FxRateUnavailableException(fx.get().from(), fx.get().to(), null, true);
        }
        if (fx.isPresent() && expectedFxRate != null && fx.get().rate().compareTo(expectedFxRate) != 0) {
            throw new FxRateChangedException(fx.get().rate());
        }
        Money credited = fx.map(q -> q.convert(command.amount())).orElse(null);
        BigDecimal rate = fx.map(FxQuote::rate).orElse(null);
        try {
            if (otpPolicy.requiresOtp(command.amount())) {
                return startOtp(owned, credited, rate, idempotencyKey, requestHash);
            }
            return fx.isPresent()
                    ? executor.transferConverted(owned, credited, rate, idempotencyKey, requestHash)
                    : executor.transfer(owned, idempotencyKey, requestHash);
        } catch (DataIntegrityViolationException e) {
            // İkinci savunma hattı (Gün 17): Redis devre dışıyken aynı anahtarla eşzamanlı iki istek ikisi de buraya
            // gelebilir. İkincinin commit'i uq_transactions_idempotency_key'e takıldı ve GERİ ALINDI (para hareket
            // etmedi); kazananın sonucu döner.
            return storedResult(idempotencyKey, requestHash).orElseThrow(() -> e);
        }
    }

    /**
     * Gün 17: 10.000 TL üstü. İşlem PENDING_OTP olarak commit edilir, SONRA kod gönderilir (Redis, DB
     * transaction'ının dışında). Kod gönderilemezse işlem iptal edilir: onaylanamayacak bir işlem açık kalmasın.
     */
    private Transaction startOtp(TransferCommand command, Money credited, BigDecimal rate, String idempotencyKey,
            String requestHash) {
        Transaction pending = executor.prepareOtp(command, credited, rate, idempotencyKey, requestHash);
        try {
            otp.issue(pending);
        } catch (RuntimeException e) {
            executor.cancelPending(pending);
            throw e;
        }
        return pending;
    }

    /**
     * Gün 17: {@code POST /api/transfers/{id}/confirm}. Yalnızca GÖNDEREN onaylar. Sıra: sahiplik → durum → kod
     * (Redis, atomik) → para hareketi (DB, kilitli). Tamamlanmış işlemin tekrar onayı aynı işlemi döner (çift tıklama).
     */
    public Transaction confirm(UUID id, String code) {
        Transaction pending = sentByMe(id);
        switch (pending.status()) {
            case COMPLETED -> {
                return pending;
            }
            case CANCELLED -> throw new TransferCancelledException(TransferCancelledException.Reason.ALREADY_CANCELLED);
            case PENDING_OTP -> { }
            default -> throw new TransferNotPendingException();
        }
        Optional<Transaction> raced = expireIfTooOld(pending);
        if (raced.isPresent()) {
            return finalState(raced.get());
        }
        OtpService.Verification check = otp.verify(id, code);
        switch (check.outcome()) {
            case EXPIRED -> throw new OtpExpiredException();
            case INVALID -> throw new OtpInvalidException(check.remainingAttempts());
            case LOCKED -> {
                executor.cancelPending(pending);
                throw new TransferCancelledException(TransferCancelledException.Reason.WRONG_CODE);
            }
            case VALID -> { }
        }
        try {
            return executor.completePending(pending);
        } catch (BankingException e) {
            // Kod doğru ama kurallar artık sağlanmıyor (bakiye harcandı, hesap bloke, günlük limit doldu): kod
            // tüketildi, işlem iptal; kullanıcı asıl nedeni görür.
            executor.cancelPending(pending);
            throw e;
        }
    }

    /** Gün 17: yeni kod (süre dolunca "Tekrar gönder"). En çok 3 gönderim; hatalı deneme sayacı sıfırlanmaz. */
    public OtpService.OtpStatus resendOtp(UUID id) {
        Transaction pending = sentByMe(id);
        if (pending.status() == TransactionStatus.CANCELLED) {
            throw new TransferCancelledException(TransferCancelledException.Reason.ALREADY_CANCELLED);
        }
        if (pending.status() != TransactionStatus.PENDING_OTP) {
            throw new TransferNotPendingException();
        }
        if (expireIfTooOld(pending).isPresent()) {
            throw new TransferNotPendingException(); // bu arada tamamlandı: yeni kod anlamsız
        }
        return otp.issue(pending);
    }

    /**
     * Gün 17 fix (denetim): İŞLEMİN ömrü. 3 dakika kodun ömrüydü; işlem ise sonsuza dek açık kalıyordu: günlerce sonra
     * yeni kod istenip onaylanabiliyor (hazırlık anındaki kurla döviz: bedava opsiyon), deneme sayaçları da Redis'te
     * süresi dolunca sıfırlanıyordu. Süresi geçen işlem iptal edilir; kullanıcı transferi yeniden başlatır.
     */
    private Optional<Transaction> expireIfTooOld(Transaction pending) {
        if (!pending.createdAt().plus(pendingMaxAge).isBefore(clock.instant())) {
            return Optional.empty();
        }
        if (executor.cancelPending(pending)) {
            throw new TransferCancelledException(TransferCancelledException.Reason.EXPIRED);
        }
        // Gün 18 (Gün 17 fix denetimi, Sorun 1): iptal 0 satır güncelledi: tam sınırda başlayan bir onay bizden önce
        // commit etti (koşullu UPDATE onun commit'ini bekledi). "Süresi doldu, para çıkmadı" demek yanlış olurdu;
        // güncel durum döner (büyük olasılıkla COMPLETED).
        return Optional.of(sentByMe(pending.id()));
    }

    /** Yarışta kazananın sonucu: tamamlandıysa işlem, iptal edildiyse 409. */
    private static Transaction finalState(Transaction current) {
        return switch (current.status()) {
            case COMPLETED -> current;
            case CANCELLED -> throw new TransferCancelledException(TransferCancelledException.Reason.ALREADY_CANCELLED);
            default -> throw new TransferNotPendingException();
        };
    }

    /** Onay bekleyen işlemin kalan süresi ve hakkı; değilse boş. */
    public Optional<OtpService.OtpStatus> otpStatus(Transaction transfer) {
        return transfer.status() == TransactionStatus.PENDING_OTP ? Optional.of(otp.status(transfer.id()))
                : Optional.empty();
    }

    /** Gönderen hesap kullanıcının değilse 404 (alıcı da göremez: onay gönderenin işi). */
    private Transaction sentByMe(UUID id) {
        return transactions.findById(id)
                .filter(t -> isMine(t.fromIban()))
                .orElseThrow(() -> new TransferNotFoundException(id));
    }

    private Optional<Transaction> storedResult(String idempotencyKey, String requestHash) {
        Optional<IdempotencyRecords.Stored> stored = records.find(idempotencyKey);
        if (stored.isPresent() && !stored.get().requestHash().equals(requestHash)) {
            throw new IdempotencyKeyReusedException();
        }
        return stored.map(IdempotencyRecords.Stored::transaction);
    }

    /**
     * Transfer detayı: gönderen her durumda, alıcı yalnızca TAMAMLANMIŞ işlemde görür (Gün 17 fix: onay bekleyen
     * transfer alıcıya "para geldi" gibi görünmesin).
     */
    @Transactional(readOnly = true)
    public Transaction get(UUID id) {
        return transactions.findById(id)
                .filter(t -> isMine(t.fromIban())
                        || (t.status() == TransactionStatus.COMPLETED && isMine(t.toIban())))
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
