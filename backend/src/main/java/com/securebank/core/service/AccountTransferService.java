package com.securebank.core.service;

import com.securebank.core.exception.AccountClosedException;
import com.securebank.core.exception.AccountFrozenException;
import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import java.util.Objects;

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

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final AuditService audit;

    public AccountTransferService(AccountRepository accounts, TransactionRepository transactions, AuditService audit) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    /**
     * @throws IllegalArgumentException tutar sıfır/negatif, aynı hesap ya da para birimi uyuşmazlığı
     * @throws AccountNotFoundException hesaplardan biri yok
     * @throws AccountFrozenException / {@link AccountClosedException} hesaplardan biri işleme kapalı
     * @throws com.securebank.core.exception.InsufficientBalanceException bakiye yetersiz
     */
    public Transaction transfer(String fromIban, String toIban, Money amount) {
        Objects.requireNonNull(amount, "amount");
        // Ucuz kontroller önce: geçersiz tutar için depoya hiç gidilmez (test: verifyNoInteractions)
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Tutar sıfırdan büyük olmalı");
        }
        Objects.requireNonNull(fromIban, "fromIban");
        Objects.requireNonNull(toIban, "toIban");
        // Aynı hesap da ucuz bir kontrol: depoya gitmeden (kanonik biçimde: "tr33 0006…" ile "TR330006…" aynı hesap)
        if (Account.canonicalIban(fromIban).equals(Account.canonicalIban(toIban))) {
            throw new IllegalArgumentException("Aynı hesaba transfer yapılamaz");
        }
        Account from = accounts.findById(fromIban).orElseThrow(() -> new AccountNotFoundException(fromIban));
        Account to = accounts.findById(toIban).orElseThrow(() -> new AccountNotFoundException(toIban));
        if (!from.getCurrency().equals(to.getCurrency())) {
            throw new IllegalArgumentException("Para birimleri uyuşmuyor");
        }
        // ALICI, gönderenden para çekilmeden ÖNCE kontrol edilir. Yoksa from.withdraw başarılı olur, to.deposit
        // exception fırlatır ve para havada kalır (gönderenden çıktı, alıcıya girmedi). Gün 10'da @Transactional
        // bunu geri alırdı; ama bellekteki nesneleri geri almaz, bu yüzden sıra yine önemli.
        requireCanReceive(to);

        from.withdraw(amount); // gönderen bloke/kapalı ya da bakiye yetersizse burada fırlar, hiçbir şey değişmez
        to.deposit(amount);

        accounts.save(from);
        accounts.save(to);
        Transaction tx = Transaction.completed(from.getIban(), to.getIban(), amount);
        transactions.save(tx);
        audit.record("TRANSFER", tx);
        return tx;
    }

    private static void requireCanReceive(Account account) {
        switch (account.getStatus()) {
            case ACTIVE -> { }
            case FROZEN -> throw new AccountFrozenException(account.getIban());
            case CLOSED -> throw new AccountClosedException(account.getIban());
        }
    }
}
