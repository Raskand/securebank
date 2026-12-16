package com.securebank.app;

import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 9: hesap uç noktalarının arkasındaki uygulama servisi (controller ile alan modeli arasında).
 *
 * <p><b>Sahiplik kontrolü (IDOR):</b> her IBAN'lı okuma {@link #ownedAccount(String)}'tan geçer. Başkasının hesabı
 * 403 değil 404 döner: 403 "böyle bir hesap var ama senin değil" bilgisini sızdırır (IBAN tarama). Gün 13'e kadar tek
 * kullanıcı var, ama kural bugünden yerinde.
 *
 * <p><b>{@code readOnly = true} ne kazandırır?</b> Hibernate oturumu FlushMode.MANUAL'a alınır: okunan entity'ler için
 * kirli kontrolü (dirty checking) ve anlık görüntü (snapshot) maliyeti yok, yanlışlıkla değişen bir alan da DB'ye
 * yazılmaz; JDBC bağlantısı salt-okunur işaretlenir (replica'ya yönlendirme için ipucu). Yazan metot ({@link #open})
 * ayrıca {@code @Transactional}.
 */
@Service
@Transactional(readOnly = true) // Gün 11: okuma metotları salt-okunur (aşağıdaki not)
public class AccountApplicationService {

    private static final int MAX_IBAN_ATTEMPTS = 5;
    private static final int TOP_LIMIT = 5;

    private final AccountRepository accounts;
    private final TransactionQueries transactionQueries;
    private final IbanGenerator ibanGenerator;
    private final CurrentUserProvider currentUser;
    private final DailyLimitPolicy dailyLimitPolicy;
    private final BankCalendar calendar;

    public AccountApplicationService(AccountRepository accounts, TransactionQueries transactionQueries,
            IbanGenerator ibanGenerator, CurrentUserProvider currentUser, DailyLimitPolicy dailyLimitPolicy,
            BankCalendar calendar) {
        this.accounts = accounts;
        this.transactionQueries = transactionQueries;
        this.ibanGenerator = ibanGenerator;
        this.currentUser = currentUser;
        this.dailyLimitPolicy = dailyLimitPolicy;
        this.calendar = calendar;
    }

    @Transactional
    public Account open(Currency currency) {
        String iban = ibanGenerator.next();
        // Çakışma olasılığı ~10^-16; yine de denetlenir (Gün 10'da DB'deki UNIQUE kısıt son savunma hattı)
        for (int attempt = 1; accounts.existsById(iban); attempt++) {
            if (attempt >= MAX_IBAN_ATTEMPTS) {
                throw new IllegalStateException("Benzersiz IBAN üretilemedi");
            }
            iban = ibanGenerator.next();
        }
        return accounts.save(Account.open(iban, currentUser.currentUser(), currency));
    }

    public List<Account> myAccounts() {
        return accounts.findByOwner(currentUser.currentUser().getId());
    }

    /** Para birimi bazında toplamlar; para birimi koduna göre sıralı (TreeMap): yanıt her seferinde aynı sırada. */
    public Map<Currency, Totals> summary() {
        Map<Currency, Totals> totals = new TreeMap<>(Comparator.comparing(Currency::getCurrencyCode));
        for (Account account : myAccounts()) {
            totals.merge(account.getCurrency(), new Totals(account.getBalance(), 1), Totals::plus);
        }
        return totals;
    }

    public Account get(String iban) {
        return ownedAccount(iban);
    }

    /**
     * Gün 11: sayfalı hareketler. Tarih verilmezse tüm zamanlar; verilirse [from, to] günleri (iki uç dahil, Türkiye
     * saatine göre) → [from 00:00, to+1 00:00) anları.
     */
    public Page<Transaction> transactions(String iban, LocalDate from, LocalDate to, Pageable pageable) {
        BankCalendar.InstantRange range = calendar.days(from, to);
        Account account = ownedAccount(iban);
        return transactionQueries.pageByIban(account.getIban(), range.start(), range.endExclusive(), pageable);
    }

    /** Gün 12: hesabın bugünkü limit durumu. */
    public DailyLimitPolicy.DailyLimit dailyLimit(String iban) {
        return dailyLimitPolicy.limitFor(ownedAccount(iban));
    }

    /** Gün 12: aylık özet (DB procedure'ü). Tutarlar hesabın para biriminde. */
    public MonthlySummary monthlySummary(String iban, YearMonth requested) {
        Account account = ownedAccount(iban);
        // Varsayılan ay bankacılık takviminden (Clock + Türkiye saati); controller saat dilimi bilmez
        YearMonth month = requested != null ? requested : calendar.currentMonth();
        TransactionQueries.MonthlySummary raw = transactionQueries.monthlySummary(account.getIban(), month);
        Currency currency = account.getCurrency();
        return new MonthlySummary(account.getIban(), month, Amounts.money(raw.totalIncoming(), currency),
                Amounts.money(raw.totalOutgoing(), currency), raw.transactionCount());
    }

    public record MonthlySummary(String iban, YearMonth month, Money totalIncoming, Money totalOutgoing,
            int transactionCount) {}

    /**
     * Ekstre: [from, to] günleri (Türkiye saati). Gün 12: toplamlar ve en yüksek 5 işlem VERİTABANINDA hesaplanır;
     * işlem listesi yanıtta yok (sayfalı {@link #transactions}). Kural aynı: sadece COMPLETED (Gün 4).
     */
    public StatementSummary statement(String iban, LocalDate from, LocalDate to) {
        BankCalendar.InstantRange range = calendar.days(from, to);
        Account account = ownedAccount(iban);
        TransactionQueries.StatementTotals totals = transactionQueries.statementTotals(account.getIban(),
                range.start(), range.endExclusive());
        Currency currency = account.getCurrency();
        return new StatementSummary(account.getIban(), from, to, Amounts.money(totals.totalIncoming(), currency),
                Amounts.money(totals.totalOutgoing(), currency),
                transactionQueries.topTransactions(account.getIban(), range.start(), range.endExclusive(), TOP_LIMIT));
    }

    public record StatementSummary(String iban, LocalDate from, LocalDate to, Money totalIncoming,
            Money totalOutgoing, List<Transaction> topTransactions) {}

    Account ownedAccount(String iban) {
        return accounts.findById(Account.canonicalIban(iban))
                .filter(a -> a.getOwner().getId().equals(currentUser.currentUser().getId()))
                .orElseThrow(() -> new AccountNotFoundException(Account.canonicalIban(iban)));
    }

    public record Totals(Money total, int accountCount) {
        Totals plus(Totals other) {
            return new Totals(total.add(other.total), accountCount + other.accountCount);
        }
    }
}
