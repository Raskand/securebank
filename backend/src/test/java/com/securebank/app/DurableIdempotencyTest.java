package com.securebank.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.repository.UserRepository;
import java.util.Currency;
import java.util.UUID;
import com.securebank.security.SecureBankUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Gün 11 (Gün 10 denetimi): kalıcı idempotency yolu. "Yeniden başlatma" taklidi: bellekteki {@link IdempotencyStore}
 * boş yeni bir servis örneği, aynı veritabanı. Bellek anahtarı bilmiyor; DB'deki {@code transactions.idempotency_key}
 * ikinci transferi engellemeli.
 */
@SpringBootTest
class DurableIdempotencyTest {

    private static final Currency TRY = Currency.getInstance("TRY");

    @Autowired
    TransferApplicationService service;
    @Autowired
    TransferExecutor executor;
    @Autowired
    TransactionRepository transactions;
    @Autowired
    AccountApplicationService accountService;
    @Autowired
    IdempotencyRecords records;
    @Autowired
    AccountRepository accounts;
    @Autowired
    UserRepository users;
    @Autowired
    IbanGenerator ibans;
    @Autowired
    CurrentUserProvider currentUser;

    /** Uygulama yeniden başlamış gibi: boş bellek deposu, aynı DB. */
    private TransferApplicationService restarted() {
        return new TransferApplicationService(executor, transactions, accountService, new IdempotencyStore(), records,
                currentUser);
    }

    private User me;

    /** Gün 13: servisler oturumdaki kullanıcıyı SecurityContext'ten alıyor; HTTP olmadan testte elle konur. */
    @BeforeEach
    void authenticate() {
        me = users.save(User.create("di-me-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x",
                Role.CUSTOMER));
        var details = new SecureBankUserDetails(me);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static TransferCommand command(Account from, Account to, String amount) {
        return new TransferCommand(from.getIban(), to.getIban(), Money.of(amount, TRY), "kira");
    }

    private Account account(User owner, String balance) {
        Account a = Account.open(ibans.next(), owner, TRY);
        if (Money.of(balance, TRY).isPositive()) {
            a.deposit(Money.of(balance, TRY));
        }
        return accounts.save(a);
    }

    private User stranger() {
        return users.save(User.create("di-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x", Role.CUSTOMER));
    }

    @Test
    void yenidenBaslatmaSonrasiAyniAnahtarIkinciTransferYapmaz() {
        Account from = account(me, "100.00");
        Account to = account(stranger(), "0");
        String key = UUID.randomUUID().toString();

        Transaction first = service.transfer(key, command(from, to, "30.00"));
        Transaction again = restarted().transfer(key, command(from, to, "30.00"));

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(accounts.findById(from.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("70");
    }

    @Test
    void yenidenBaslatmaSonrasiAyniAnahtarFarkliIstekReddedilir() {
        Account from = account(me, "100.00");
        Account to = account(stranger(), "0");
        String key = UUID.randomUUID().toString();
        service.transfer(key, command(from, to, "30.00"));

        assertThatThrownBy(() -> restarted().transfer(key, command(from, to, "31.00")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertThat(accounts.findById(from.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("70");
    }
}
