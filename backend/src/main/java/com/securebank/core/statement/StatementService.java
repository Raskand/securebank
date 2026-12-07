package com.securebank.core.statement;

import static java.util.stream.Collectors.partitioningBy;
import static java.util.stream.Collectors.reducing;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.TransactionStatus;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Ekstre servisi. Kural: bu sınıfta {@code for} döngüsü yok, her şey Stream (Gün 4 kriteri).
 *
 * <p>Tarih aralığı GÜN bazında ve iki ucu dahil: {@code from=2026-11-01, to=2026-11-30} Kasım'ın tamamı.
 * İşlem zamanı {@code Instant} (UTC) olduğu için gün, bankanın saat diliminde (varsayılan Europe/Istanbul) hesaplanır:
 * 30 Kasım 23:30 TSİ = 30 Kasım 20:30 UTC; UTC ile gün hesaplasaydık gece yarısına yakın işlemler yanlış güne düşerdi.
 */
public class StatementService {

    /** En büyük tutar önce; eşit tutarlarda en yeni önce (deterministik). */
    static final Comparator<Transaction> LARGEST_FIRST =
            Comparator.comparing((Transaction tx) -> tx.amount().amount()).reversed()
                    .thenComparing(TransactionRepository.NEWEST_FIRST);

    private static final int TOP_LIMIT = 5;

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final ZoneId zone;

    public StatementService(AccountRepository accounts, TransactionRepository transactions) {
        this(accounts, transactions, ZoneId.of("Europe/Istanbul"));
    }

    public StatementService(AccountRepository accounts, TransactionRepository transactions, ZoneId zone) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.zone = Objects.requireNonNull(zone, "zone");
    }

    public Statement getStatement(String iban, LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Başlangıç tarihi bitişten sonra olamaz: " + from + " > " + to);
        }
        // Kanonik IBAN ile: "tr33 0006 …" girdisi log'a tutarlı maskeyle (TR33****1326) düşer
        Account account = accounts.findById(iban)
                .orElseThrow(() -> new AccountNotFoundException(Account.canonicalIban(iban)));

        List<Transaction> inRange = transactions.findByIban(account.getIban()).stream()
                .filter(tx -> isWithin(tx, from, to))
                .toList(); // findByIban zaten en yeniden eskiye

        // Toplamlar ve top 5 sadece GERÇEKLEŞMİŞ (COMPLETED) hareketlerden. FAILED/PENDING işlem listede durumuyla
        // görünür ama "Giden" toplamına girerse müşteri hesabından çıkmamış parayı çıkmış sanar (Gün 4 denetimi).
        List<Transaction> posted = inRange.stream()
                .filter(tx -> tx.status() == TransactionStatus.COMPLETED)
                .toList();

        // true → gelen (alıcı bu hesap), false → giden. Her grubun tutarları Money::add ile toplanır.
        Money zero = Money.zero(account.getCurrency());
        Map<Boolean, Money> totals = posted.stream()
                .collect(partitioningBy(tx -> tx.toIban().equals(account.getIban()),
                        reducing(zero, Transaction::amount, Money::add)));

        List<Transaction> top = posted.stream().sorted(LARGEST_FIRST).limit(TOP_LIMIT).toList();

        return new Statement(account.getIban(), from, to, inRange, totals.get(true), totals.get(false), top);
    }

    private boolean isWithin(Transaction tx, LocalDate from, LocalDate to) {
        LocalDate day = LocalDate.ofInstant(tx.createdAt(), zone);
        return !day.isBefore(from) && !day.isAfter(to);
    }
}
