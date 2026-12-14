package com.securebank.core.model;

import com.securebank.core.exception.AccountClosedException;
import com.securebank.core.exception.AccountFrozenException;
import com.securebank.core.exception.BankingException;
import com.securebank.core.exception.InsufficientBalanceException;
import com.securebank.core.money.Money;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Banka hesabı.
 *
 * <p>Gün 2: bakiye artık {@link Money} (tutar + para birimi), durum {@link AccountStatus}.
 * Kapsülleme: bakiye ve durum sadece metotlarla, kurallar kontrol edilerek değişir. Negatif bakiye mümkün değildir
 * (Money negatif değeri zaten kabul etmez; {@link #withdraw} ayrıca açıkça kontrol eder).
 *
 * <p><b>equals/hashCode sadece IBAN üzerinden.</b> Hesabın kimliği IBAN'dır; bakiye ve durum değişse de aynı hesaptır.
 * Değişen alanlar (bakiye) hashCode'a girseydi, HashSet/HashMap'e konduktan sonra bakiye değişince nesne
 * "kaybolurdu" (yanlış bucket'ta kalırdı).
 *
 * <p>{@code final}: alt sınıf {@code withdraw}'ı override edip bakiye kontrolünü atlayamaz (Gün 1 denetimi).
 * Log ve mesajlarda IBAN maskelenir ({@link IbanMask}).
 */
public final class Account {

    private final UUID id;
    private final String iban;
    private final User owner;
    private Money balance;
    private AccountStatus status;

    public Account(UUID id, String iban, User owner, Currency currency) {
        this.id = Objects.requireNonNull(id, "id");
        this.iban = normalizeIban(iban);
        this.owner = Objects.requireNonNull(owner, "owner");
        this.balance = Money.zero(Objects.requireNonNull(currency, "currency"));
        this.status = AccountStatus.ACTIVE;
    }

    public static Account open(String iban, User owner, Currency currency) {
        return new Account(UUID.randomUUID(), iban, owner, currency);
    }

    /**
     * Gün 10: kalıcı depodan (DB) okunan hesabı yeniden kurar. {@link #open} "yeni hesap" demektir (bakiye 0, ACTIVE);
     * bu ise "var olan hesabı olduğu gibi" getirir. Kurallar yine geçerli: bakiyenin para birimi hesabınkiyle aynı olmalı.
     */
    public static Account restore(UUID id, String iban, User owner, Currency currency, Money balance,
                                  AccountStatus status) {
        Account account = new Account(id, iban, owner, currency);
        Objects.requireNonNull(balance, "balance");
        if (!balance.currency().equals(currency)) {
            throw new IllegalArgumentException("Bakiye para birimi hesapla uyuşmuyor: " + balance.currency());
        }
        account.balance = balance;
        account.status = Objects.requireNonNull(status, "status");
        return account;
    }

    public void deposit(Money amount) {
        requireValid(amount);
        balance = balance.add(amount); // Money immutable: yeni nesne geri atanır
    }

    /** Para çeker. Bakiye yetersizse {@link InsufficientBalanceException} ve bakiye DEĞİŞMEZ. */
    public void withdraw(Money amount) {
        requireValid(amount);
        if (!balance.isGreaterThanOrEqual(amount)) {
            throw new InsufficientBalanceException(iban);
        }
        balance = balance.subtract(amount);
    }

    public boolean canWithdraw(Money amount) {
        return status.allowsTransactions() && amount.hasSameCurrency(balance) && balance.isGreaterThanOrEqual(amount);
    }

    public void freeze() {
        requireNotClosed();
        status = AccountStatus.FROZEN;
    }

    public void activate() {
        requireNotClosed();
        status = AccountStatus.ACTIVE;
    }

    /**
     * Kapatma geri alınamaz; bakiye sıfır olmalı. Bloke (FROZEN) hesap kapatılamaz: bloke genelde hukuki bir karardır
     * (mahkeme, şüpheli işlem) ve önce kaldırılması gerekir (Gün 2 denetimi).
     */
    public void close() {
        if (status == AccountStatus.FROZEN) {
            throw new AccountFrozenException(iban);
        }
        if (balance.isPositive()) {
            throw new IllegalStateException("Bakiyesi olan hesap kapatılamaz: " + IbanMask.mask(iban));
        }
        status = AccountStatus.CLOSED;
    }

    private void requireNotClosed() {
        if (status == AccountStatus.CLOSED) {
            throw new AccountClosedException(iban);
        }
    }

    private void requireValid(Money amount) {
        Objects.requireNonNull(amount, "amount");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Tutar pozitif olmalı: " + amount);
        }
        if (!amount.hasSameCurrency(balance)) {
            throw new IllegalArgumentException("Para birimi uyuşmuyor: hesap " + getCurrency() + ", tutar " + amount.currency());
        }
        requireActive();
    }

    /**
     * Hesap işleme kapalıysa durumuna uygun alan exception'ı (FIRLATMADAN döner); açıksa boş.
     *
     * <p>Switch EXPRESSION: tüm sabitleri karşılamak zorunlu, yeni bir {@link AccountStatus} eklenirse derlenmez.
     * Gün 7 fix: önceki sürüm switch STATEMENT'tı ({@code switch (status) { case … -> … }}). Java 21'de pattern'sız,
     * enum üzerindeki switch statement için exhaustiveness zorunlu DEĞİL (JLS 14.11.2): yeni durum sessizce derlenir ve
     * hiçbir şey fırlatmazdı. Javadoc'taki "derleyici kırar" iddiası yanlıştı.
     */
    public Optional<BankingException> inactivity() {
        return switch (status) {
            case ACTIVE -> Optional.empty();
            case FROZEN -> Optional.of(new AccountFrozenException(iban));
            case CLOSED -> Optional.of(new AccountClosedException(iban));
        };
    }

    /** Hesap işleme kapalıysa durumuna uygun alan exception'ını fırlatır. */
    public void requireActive() {
        inactivity().ifPresent(e -> {
            throw e;
        });
    }

    /**
     * IBAN'ın kanonik biçimi: boşluksuz, büyük harf (Locale.ROOT: Türkçe 'i' → 'İ' tuzağına düşmemek için).
     * Biçim DOĞRULAMAZ: sorgu tarafında (repository, Gün 6'da path değişkeni) kullanılır; "tr33 0006 ..." ile arama da bulsun.
     * Tek normalizasyon noktası burası; hesap açılışı da bunu kullanır.
     */
    public static String canonicalIban(String raw) {
        Objects.requireNonNull(raw, "iban");
        return raw.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /** Kanonik biçim + TR IBAN biçim doğrulaması (hesap açılışı). */
    static String normalizeIban(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("IBAN boş olamaz");
        }
        String iban = canonicalIban(raw);
        if (!iban.matches("TR\\d{24}")) {
            throw new IllegalArgumentException("Geçersiz TR IBAN biçimi");
        }
        return iban;
    }

    public UUID getId() {
        return id;
    }

    public String getIban() {
        return iban;
    }

    public User getOwner() {
        return owner;
    }

    public Currency getCurrency() {
        return balance.currency();
    }

    public Money getBalance() {
        return balance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    /** Kimlik = IBAN. {@code instanceof} pattern (Java 16): cast satırı gerekmez. */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof Account other && iban.equals(other.iban);
    }

    @Override
    public int hashCode() {
        return iban.hashCode();
    }

    @Override
    public String toString() {
        return "Account{iban=" + IbanMask.mask(iban) + ", balance=" + balance + ", status=" + status + "}";
    }
}
