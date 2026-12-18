package com.securebank.core.transfer;

import com.securebank.core.model.Account;
import com.securebank.core.money.Money;
import java.util.Objects;
import java.util.Optional;

/**
 * Transfer iş kurallarının TEK kaynağı (Gün 7 refactor). Önceden kurallar iki serviste ayrı ayrı yazılmıştı:
 * {@code TransferService} sonuç ({@code TransferResult.Failed}) döndürüyor, {@code AccountTransferService} exception
 * fırlatıyordu. Bir kural değişince (ör. günlük limit) ikisinin de güncellenmesi gerekiyordu ve sıraları zaten
 * farklılaşmaya başlamıştı. Artık kurallar ve SIRALARI burada; servisler sadece ihlali kendi diline çevirir.
 *
 * <p>Sıra önemli: ilk ihlal döner. Ucuz ve girdiye bağlı kurallar önce ({@link #validateRequest}), hesap durumuna bağlı
 * olanlar sonra. Böylece depo kullanan servis, geçersiz istek için depoya hiç gitmeden reddedebilir.
 *
 * <p>Durumsuz (stateless) ve thread-safe: tek örnek paylaşılabilir; Gün 9'da {@code @Component} olacak.
 */
public final class TransferValidator {

    /**
     * Sadece istek verisine bakan kurallar (depo gerektirmez): aynı hesap, tutar pozitif.
     * IBAN'lar kanonik biçimde karşılaştırılır: "tr33 0006 …" ile "TR330006…" aynı hesaptır.
     */
    public Optional<TransferViolation> validateRequest(String fromIban, String toIban, Money amount) {
        Objects.requireNonNull(fromIban, "fromIban");
        Objects.requireNonNull(toIban, "toIban");
        Objects.requireNonNull(amount, "amount");

        if (Account.canonicalIban(fromIban).equals(Account.canonicalIban(toIban))) {
            return violation(FailureReason.SAME_ACCOUNT, "Aynı hesaba transfer yapılamaz");
        }
        if (!amount.isPositive()) {
            return violation(FailureReason.INVALID_AMOUNT, "Tutar sıfırdan büyük olmalı");
        }
        return Optional.empty();
    }

    /** Tüm kurallar: önce {@link #validateRequest}, sonra para birimi, hesap durumu ve bakiye. */
    public Optional<TransferViolation> validate(Account from, Account to, Money amount) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Optional<TransferViolation> request = validateRequest(from.getIban(), to.getIban(), amount);
        if (request.isPresent()) {
            return request;
        }
        if (!from.getCurrency().equals(to.getCurrency()) || !from.getCurrency().equals(amount.currency())) {
            return violation(FailureReason.CURRENCY_MISMATCH, "Para birimleri uyuşmuyor");
        }
        if (!from.getStatus().allowsTransactions() || !to.getStatus().allowsTransactions()) {
            return violation(FailureReason.ACCOUNT_NOT_ACTIVE, "Hesaplardan biri işleme kapalı");
        }
        if (!from.canWithdraw(amount)) {
            return violation(FailureReason.INSUFFICIENT_BALANCE, "Yetersiz bakiye");
        }
        return Optional.empty();
    }

    /**
     * Gün 17: dövizli transfer kuralları. Gönderilen tutar gönderenin, karşı tutar alıcının para biriminde olmalı;
     * diğer kurallar (aynı hesap, tutar, hesap durumu, bakiye) aynı ve aynı sırada.
     */
    public Optional<TransferViolation> validateConversion(Account from, Account to, Money debited, Money credited) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(credited, "credited");
        Optional<TransferViolation> request = validateRequest(from.getIban(), to.getIban(), debited);
        if (request.isPresent()) {
            return request;
        }
        if (!credited.isPositive()) {
            return violation(FailureReason.INVALID_AMOUNT, "Karşı tutar sıfırdan büyük olmalı");
        }
        if (!from.getCurrency().equals(debited.currency()) || !to.getCurrency().equals(credited.currency())
                || from.getCurrency().equals(to.getCurrency())) {
            return violation(FailureReason.CURRENCY_MISMATCH, "Para birimleri uyuşmuyor");
        }
        if (!from.getStatus().allowsTransactions() || !to.getStatus().allowsTransactions()) {
            return violation(FailureReason.ACCOUNT_NOT_ACTIVE, "Hesaplardan biri işleme kapalı");
        }
        if (!from.canWithdraw(debited)) {
            return violation(FailureReason.INSUFFICIENT_BALANCE, "Yetersiz bakiye");
        }
        return Optional.empty();
    }

    private static Optional<TransferViolation> violation(FailureReason reason, String message) {
        return Optional.of(new TransferViolation(reason, message));
    }
}
