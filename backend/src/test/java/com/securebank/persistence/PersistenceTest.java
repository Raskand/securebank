package com.securebank.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.securebank.app.IbanGenerator;
import com.securebank.core.exception.DuplicateAccountException;
import com.securebank.core.model.Account;
import com.securebank.core.model.AccountStatus;
import com.securebank.core.model.IbanMask;
import com.securebank.core.model.Role;
import com.securebank.core.model.Transaction;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.repository.UserRepository;
import com.securebank.core.service.AccountTransferService;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gün 10: JPA eşlemesi ve şema kısıtları gerçek PostgreSQL'de (CI: service container, yerelde docker compose).
 * Uygulamanın açılması da bir test: {@code ddl-auto: validate} entity ↔ şema uyumsuzluğunda context'i kırar.
 */
@SpringBootTest
class PersistenceTest {

    private static final Currency TRY = Currency.getInstance("TRY");

    @Autowired
    AccountRepository accounts;
    @Autowired
    TransactionRepository transactions;
    @Autowired
    UserRepository users;
    @Autowired
    AccountTransferService transfers;
    @Autowired
    IbanGenerator ibans;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionJpaRepository transactionJpa;

    private User newUser() {
        return users.save(User.create("u-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x", Role.CUSTOMER));
    }

    private Account newAccount(User owner, String balance) {
        Account account = Account.open(ibans.next(), owner, TRY);
        Money amount = Money.of(balance, TRY);
        if (amount.isPositive()) {
            account.deposit(amount);
        }
        return accounts.save(account);
    }

    @Test
    void hesapKaydedilipOkununcaAyniDurumdaVeKurusHassasiyetiKorunur() {
        User owner = newUser();
        Account saved = newAccount(owner, "0.10");
        saved.deposit(Money.of("0.20", TRY)); // double'da 0.30000000000000004
        saved.freeze();
        accounts.save(saved);

        Account loaded = accounts.findById(saved.getIban()).orElseThrow();

        assertThat(loaded.getBalance().amount()).isEqualByComparingTo("0.30");
        assertThat(loaded.getBalance().amount().toPlainString()).isEqualTo("0.30");
        assertThat(loaded.getStatus()).isEqualTo(AccountStatus.FROZEN);
        assertThat(loaded.getOwner().getId()).isEqualTo(owner.getId());
        // findByOwnerId (Spring Data türetilmiş sorgu)
        assertThat(accounts.findByOwner(owner.getId())).extracting(Account::getIban).containsExactly(saved.getIban());
    }

    @Test
    void ayniIbanIkinciHesapReddedilir() {
        Account first = newAccount(newUser(), "0");

        assertThatThrownBy(() -> accounts.save(Account.open(first.getIban(), newUser(), TRY)))
                .isInstanceOf(DuplicateAccountException.class);
    }

    @Test
    void idempotencyKeyVeritabanindaUnique() {
        User owner = newUser();
        Account a = newAccount(owner, "100.00");
        Account b = newAccount(owner, "0");
        Transaction t1 = transfers.transfer(a.getIban(), b.getIban(), Money.of("1.00", TRY));
        Transaction t2 = transfers.transfer(a.getIban(), b.getIban(), Money.of("1.00", TRY));
        String key = UUID.randomUUID().toString();
        tx.executeWithoutResult(s -> transactionJpa.findById(t1.id()).orElseThrow().markIdempotent(key, "h"));

        // Uygulama kontrolünü atlatan bir yarış olsa bile DB ikinci kaydı reddeder
        assertThatThrownBy(() -> tx.executeWithoutResult(
                s -> transactionJpa.saveAndFlush(withKey(transactionJpa.findById(t2.id()).orElseThrow(), key))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static TransactionEntity withKey(TransactionEntity entity, String key) {
        entity.markIdempotent(key, "h");
        return entity;
    }

    @Test
    void sifirVeNegatifTutarDbKisitiylaReddedilir() {
        User owner = newUser();
        Account a = newAccount(owner, "0");
        Account b = newAccount(owner, "0");

        assertThatThrownBy(() -> jdbc.update("""
                insert into transactions (id, from_account_id, to_account_id, amount, currency, status)
                values (?, ?, ?, 0, 'TRY', 'COMPLETED')""", UUID.randomUUID(), a.getId(), b.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void transferIcindeHataOlursaHerSeyGeriAlinir() {
        User owner = newUser();
        Account from = newAccount(owner, "100.00");
        Account to = newAccount(owner, "0");
        String auditMatch = "%" + IbanMask.mask(from.getIban()) + " → " + IbanMask.mask(to.getIban()) + "%";

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            transfers.transfer(from.getIban(), to.getIban(), Money.of("40.00", TRY));
            throw new IllegalStateException("transfer sonrası, commit öncesi beklenmeyen hata");
        })).isInstanceOf(IllegalStateException.class);

        // İki bakiye, işlem kaydı ve audit kaydı birlikte geri alındı
        assertThat(accounts.findById(from.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("100");
        assertThat(accounts.findById(to.getIban()).orElseThrow().getBalance().amount()).isEqualByComparingTo("0");
        assertThat(transactions.findByIban(from.getIban())).isEmpty();
        // Gün 11 (Gün 10 denetimi): audit kaydı da aynı transaction'daydı, o da geri alındı
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where detail like ?", Long.class, auditMatch))
                .isZero();
    }

    @Test
    void auditKaydiVeritabanindaVeIbanMaskeli() {
        User owner = newUser();
        Account a = newAccount(owner, "10.00");
        Account b = newAccount(owner, "0");

        Transaction t = transfers.transfer(a.getIban(), b.getIban(), Money.of("2.50", TRY));

        String detail = jdbc.queryForObject("select detail from audit_logs where detail like ?", String.class,
                "%" + t.id() + "%");
        assertThat(detail).doesNotContain(a.getIban()).contains("****");
    }
}
