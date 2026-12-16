package com.securebank.config;

import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.UserRepository;
import com.securebank.core.service.AccountTransferService;
import java.util.Currency;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Gün 9: SADECE dev profilinde örnek veri (önyüz gerçek backend'e bağlanınca boş ekran görmesin). IBAN'lar
 * önyüzdeki MSW seed'iyle aynı: iki sahte backend arasında geçişte ekranlar tanıdık kalsın. Testlerde ve prod'da
 * çalışmaz ({@code @Profile("dev")}). Gün 10: veriler artık PostgreSQL'de; tablo doluysa tekrar yüklenmez.
 */
@Component
@Profile("dev")
class DevDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);
    private static final Currency TRY = Currency.getInstance("TRY");
    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency EUR = Currency.getInstance("EUR");

    private final AccountRepository accounts;
    private final UserRepository users;
    private final AccountTransferService transfers;
    private final PasswordEncoder encoder;
    private final String demoPassword;

    DevDataSeeder(AccountRepository accounts, UserRepository users, AccountTransferService transfers,
            PasswordEncoder encoder, @Value("${securebank.dev.demo-password}") String demoPassword) {
        this.accounts = accounts;
        this.users = users;
        this.transfers = transfers;
        this.encoder = encoder;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        // Gün 13: kullanıcılar HER açılışta (eski dev veritabanında demo kullanıcı kullanılamaz şifreyle duruyor olabilir)
        User me = ensureUser("aras", Role.CUSTOMER);
        User elif = ensureUser("elif", Role.CUSTOMER);
        ensureUser("admin", Role.ADMIN); // Gün 15: yönetici ekranı ve /api/admin için
        log.info("dev: giriş için kullanıcılar 'aras' ve 'admin' (şifre: securebank.dev.demo-password)");
        if (accounts.findAll().isEmpty()) {
            seed(me, elif);
        }
    }

    /** Demo kullanıcı (db/demo/V1_1) kullanılamaz bir şifreyle geliyor; dev şifresi BCrypt ile yazılır. */
    private User ensureUser(String username, Role role) {
        String hash = encoder.encode(demoPassword);
        return users.save(users.findByUsername(username)
                .map(u -> new User(u.getId(), u.getUsername(), hash, role))
                .orElseGet(() -> User.create(username, hash, role)));
    }

    private void seed(User me, User elif) {
        Account vadesiz = save(Account.open("TR330006100519786457841326", me, TRY), "125430.75");
        save(Account.open("TR560001001234567890123456", me, USD), "3200.00");
        Account euro = save(Account.open("TR120004600011888000012345", me, EUR), "0.00");
        euro.freeze(); // önyüzde "Bloke" durumu görünsün
        accounts.save(euro); // Gün 10: nesne değişikliği DB'ye ancak save ile gider
        Account karsiTaraf = save(Account.open("TR640006200000000012345678", elif, TRY), "500.00");

        transfers.transfer(vadesiz.getIban(), karsiTaraf.getIban(), Money.of("1250.00", TRY));
        transfers.transfer(karsiTaraf.getIban(), vadesiz.getIban(), Money.of("300.50", TRY));
        log.info("dev: örnek hesaplar ve işlemler yüklendi");
    }

    private Account save(Account account, String balance) {
        Money amount = Money.of(balance, account.getCurrency());
        if (amount.isPositive()) {
            account.deposit(amount);
        }
        return accounts.save(account);
    }
}
