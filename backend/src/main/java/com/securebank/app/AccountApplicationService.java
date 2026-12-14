package com.securebank.app;

import com.securebank.api.common.ApiException;
import com.securebank.core.exception.AccountNotFoundException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Transaction;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.statement.Statement;
import com.securebank.core.statement.StatementService;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Gün 9: hesap uç noktalarının arkasındaki uygulama servisi (controller ile alan modeli arasında).
 *
 * <p><b>Sahiplik kontrolü (IDOR):</b> her IBAN'lı okuma {@link #ownedAccount(String)}'tan geçer. Başkasının hesabı
 * 403 değil 404 döner: 403 "böyle bir hesap var ama senin değil" bilgisini sızdırır (IBAN tarama). Gün 13'e kadar tek
 * kullanıcı var, ama kural bugünden yerinde.
 */
@Service
public class AccountApplicationService {

    private static final int MAX_IBAN_ATTEMPTS = 5;

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final StatementService statements;
    private final IbanGenerator ibanGenerator;
    private final CurrentUserProvider currentUser;

    public AccountApplicationService(AccountRepository accounts, TransactionRepository transactions,
            StatementService statements, IbanGenerator ibanGenerator, CurrentUserProvider currentUser) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.statements = statements;
        this.ibanGenerator = ibanGenerator;
        this.currentUser = currentUser;
    }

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

    /** Tarih verilmezse tüm işlemler; verilirse [from, to] (iki uç dahil, Türkiye saatine göre gün). */
    public List<Transaction> transactions(String iban, LocalDate from, LocalDate to) {
        requireValidRange(from, to);
        Account account = ownedAccount(iban);
        if (from == null && to == null) {
            return transactions.findByIban(account.getIban());
        }
        LocalDate start = from != null ? from : LocalDate.of(1970, 1, 1);
        LocalDate end = to != null ? to : LocalDate.of(9999, 12, 31);
        return statements.getStatement(account.getIban(), start, end).transactions();
    }

    public Statement statement(String iban, LocalDate from, LocalDate to) {
        requireValidRange(from, to);
        Account account = ownedAccount(iban);
        return statements.getStatement(account.getIban(), from, to);
    }

    private static void requireValidRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                    "Başlangıç tarihi bitiş tarihinden sonra olamaz.");
        }
    }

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
