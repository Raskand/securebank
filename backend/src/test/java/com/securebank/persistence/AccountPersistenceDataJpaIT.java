package com.securebank.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.securebank.core.exception.DuplicateAccountException;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Gün 16: JPA slice testi, gerçek PostgreSQL (Testcontainers) üzerinde.
 *
 * <p>{@code @DataJpaTest}: sadece JPA (entity'ler, Spring Data repository'leri, Flyway, transaction). Controller,
 * servis, Redis YOK. Her test kendi transaction'ında koşar ve sonunda ROLLBACK edilir: testler birbirinin verisini
 * görmez. Bu yüzden kilit/eşzamanlılık burada sınanmaz (iki transaction gerekir): o, {@code ConcurrentTransferIT}'in
 * konusu.
 *
 * <p>{@code replace = NONE}: varsayılan davranış DataSource'u gömülü bir veritabanıyla (H2) değiştirmektir. H2,
 * PostgreSQL'in {@code numeric(19,2)}'sini, kilitlerini, kısıt adlarını birebir taklit etmez; para kodu için "H2'de
 * geçti" bir şey kanıtlamaz. Adapterlarımız (Jpa*Repository) bean taramasına girmediği için {@code @Import} ile
 * eklendi: test, çekirdeğin gördüğü {@code AccountRepository} sözleşmesini sınıyor.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class) // şema Flyway'den (ddl-auto: validate)
@Import({TestcontainersConfiguration.class, JpaAccountRepository.class, JpaUserRepository.class})
class AccountPersistenceDataJpaIT {

    private static final Currency TRY = Currency.getInstance("TRY");
    private static final String IBAN = "TR330006100519786457841326";

    @Autowired
    JpaAccountRepository accounts;
    @Autowired
    JpaUserRepository users;
    @Autowired
    JdbcTemplate jdbc;
    @PersistenceContext
    EntityManager entityManager;

    private User newUser() {
        return users.save(User.create("dj-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x", Role.CUSTOMER));
    }

    @Test
    void bakiyeKurusuKaybetmedenGidipGelir() {
        Account account = Account.open("TR330006100519786457841326", newUser(), TRY);
        account.deposit(Money.of("12345678901234.57", TRY));
        accounts.save(account);
        entityManager.flush();
        entityManager.clear(); // birinci seviye önbellek temiz: okuma gerçekten DB'den

        Account loaded = accounts.findById("TR330006100519786457841326").orElseThrow();

        assertThat(loaded.getBalance()).isEqualTo(Money.of("12345678901234.57", TRY));
        // Sütun tipi numeric: double'a hiç uğramıyor
        assertThat(jdbc.queryForObject(
                "select balance::text from accounts where iban = ?", String.class, "TR330006100519786457841326"))
                .isEqualTo("12345678901234.57");
    }

    @Test
    void kullaniciSadeceKendiHesaplariniGorur() {
        User owner = newUser();
        Account first = accounts.save(Account.open("TR330006100519786457841326", owner, TRY));
        entityManager.flush();
        Account second = accounts.save(Account.open("TR320010009999901234567890", owner, Currency.getInstance("USD")));
        entityManager.flush();

        List<String> ibans = accounts.findByOwner(owner.getId()).stream().map(Account::getIban).toList();

        // Sıra created_at'e göre; ama DB varsayılanı now() TRANSACTION başlangıç zamanı, aynı test transaction'ında
        // iki hesap eşit zamanlı. Sıra burada değil, API testinde (ayrı transaction'lar) anlamlı.
        assertThat(ibans).containsExactlyInAnyOrder(first.getIban(), second.getIban());
        assertThat(accounts.findByOwner(newUser().getId())).isEmpty();
    }

    /**
     * Gün 17 (Gün 16 denetimi, Sorun 1): adapter kaydetmeden önce {@code existsByIbanAndIdNot} ile kontrol ediyor; ikinci
     * kayıt o kontrole takılır ve INSERT hiç gitmez. Kısıtın kendisini sınamak için uygulama kontrolü ATLANIYOR (doğrudan
     * SQL): iki eşzamanlı kayıt ikisi de "yok" görüp INSERT ettiğinde son savunma {@code uq_accounts_iban}.
     */
    @Test
    void ayniIbanUniqueKisitiIleReddedilir() {
        User owner = newUser();
        accounts.save(Account.open(IBAN, owner, TRY));
        entityManager.flush();

        assertThatThrownBy(() -> insertAccountRow(IBAN, newUser().getId()))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uq_accounts_iban");
    }

    /** Uygulama katmanı da aynı durumu kendi istisnasıyla yakalar (kullanıcıya anlamlı hata). */
    @Test
    void ayniIbanUygulamaKontroluneTakilir() {
        accounts.save(Account.open(IBAN, newUser(), TRY));
        entityManager.flush();

        assertThatThrownBy(() -> accounts.save(Account.open(IBAN, newUser(), TRY)))
                .isInstanceOf(DuplicateAccountException.class);
    }

    /**
     * Var olmayan kullanıcıya hesap: FK. V1'de kısıt isimsiz tanımlandı; PostgreSQL'in verdiği ad
     * {@code <tablo>_<sütun>_fkey}. Mesajda kısıt adı aranıyor: başka bir hata (NOT NULL, CHECK) testi geçirmesin.
     */
    @Test
    void sahibiOlmayanHesapFkIleReddedilir() {
        assertThatThrownBy(() -> insertAccountRow(IBAN, UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("accounts_owner_id_fkey");
    }

    private void insertAccountRow(String iban, UUID ownerId) {
        jdbc.update("""
                insert into accounts (id, iban, owner_id, currency, status)
                values (?, ?, ?, 'TRY', 'ACTIVE')""", UUID.randomUUID(), iban, ownerId);
    }
}
