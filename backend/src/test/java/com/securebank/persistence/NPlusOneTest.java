package com.securebank.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.securebank.app.IbanGenerator;
import com.securebank.app.TransactionQueries;
import com.securebank.core.model.Account;
import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import com.securebank.core.money.Money;
import com.securebank.core.repository.AccountRepository;
import com.securebank.core.repository.TransactionRepository;
import com.securebank.core.repository.UserRepository;
import com.securebank.core.service.AccountTransferService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gün 11: N+1 ölçümü. Bir hesabın 5 FARKLI karşı hesapla 5 işlemi var; işlem listesi alan nesnesine çevrilirken
 * her işlemin iki hesabının IBAN'ı okunuyor.
 *
 * <ul>
 *   <li>Önce (Gün 10'daki sorgu: fetch'siz): 1 (işlemler) + 1 (hesabın kendisi) + 5 (her karşı hesap) = <b>7 sorgu</b>.
 *       Karşı hesap sayısı arttıkça doğrusal artar: 1000 farklı alıcıya ödeme yapan bir şirket hesabında 1002 sorgu.</li>
 *   <li>Sonra ({@code join fetch}): <b>1 sorgu</b>, karşı hesap sayısından bağımsız.</li>
 * </ul>
 * Sayım Hibernate istatistiklerinden (hazırlanan JDBC ifadesi sayısı); sadece bu test için açık.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class NPlusOneTest {

    private static final Logger log = LoggerFactory.getLogger(NPlusOneTest.class);
    private static final Currency TRY = Currency.getInstance("TRY");
    private static final int COUNTERPARTIES = 5;

    @Autowired
    AccountRepository accounts;
    @Autowired
    UserRepository users;
    @Autowired
    TransactionRepository transactions;
    @Autowired
    AccountTransferService transfers;
    @Autowired
    IbanGenerator ibans;
    @Autowired
    EntityManagerFactory emf;
    @Autowired
    EntityManager em;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    TransactionQueries transactionQueries;

    private Statistics stats;
    private Account mine;

    @BeforeEach
    void setUp() {
        stats = emf.unwrap(SessionFactory.class).getStatistics();
        User owner = users.save(User.create("n1-" + UUID.randomUUID().toString().substring(0, 8), "{noop}x",
                Role.CUSTOMER));
        mine = Account.open(ibans.next(), owner, TRY);
        mine.deposit(Money.of("100.00", TRY));
        accounts.save(mine);
        for (int i = 0; i < COUNTERPARTIES; i++) {
            Account other = accounts.save(Account.open(ibans.next(), owner, TRY));
            transfers.transfer(mine.getIban(), other.getIban(), Money.of("1.00", TRY));
        }
    }

    private long countStatements(Runnable action) {
        stats.clear();
        tx.executeWithoutResult(status -> action.run());
        return stats.getPrepareStatementCount();
    }

    @Test
    void fetchJoinIleTekSorgu() {
        UUID accountId = em.createQuery("select a.id from AccountEntity a where a.iban = :iban", UUID.class)
                .setParameter("iban", mine.getIban()).getSingleResult();

        long before = countStatements(() -> {
            // Gün 10'daki sorgu: hesaplar LAZY, fetch yok
            List<TransactionEntity> rows = em.createQuery("""
                    select t from TransactionEntity t
                    where t.fromAccount.id = :id or t.toAccount.id = :id
                    order by t.createdAt desc, t.id""", TransactionEntity.class)
                    .setParameter("id", accountId).getResultList();
            assertThat(rows.stream().map(TransactionEntity::toDomain).toList()).hasSize(COUNTERPARTIES);
        });
        long after = countStatements(() -> assertThat(transactions.findByIban(mine.getIban())).hasSize(COUNTERPARTIES));

        log.info("N+1 ölçümü ({} karşı hesap): önce {} sorgu, sonra {} sorgu", COUNTERPARTIES, before, after);
        assertThat(before).isEqualTo(1 + 1 + COUNTERPARTIES);
        // findByIban: hesabın kimliği (1, sahibiyle birlikte) + işlemler ve iki hesap tek sorguda (1)
        assertThat(after).isEqualTo(2);
    }

    /**
     * Gün 12 (Gün 11 denetimi): kullanıcının gördüğü ekranın yolu sayfalı sorgu. {@code @EntityGraph} silinirse burası
     * kırılır (karşı hesap sayısı kadar ek sorgu). Sayılar:
     * <ul>
     *   <li>Sayfa dolu (size 2, 5 kayıt): 1 hesap + 1 sayfa (iki hesap fetch-join) + 1 count = <b>3</b>.</li>
     *   <li>Tek sayfa yetiyor (size 20): count sorgusu HİÇ çalışmaz = <b>2</b>. Spring Data'nın optimizasyonu
     *       ({@code PageableExecutionUtils}): ilk sayfa boyuttan az kayıt döndüyse toplam zaten bellidir.</li>
     * </ul>
     */
    @Test
    void sayfaliSorguDaSabitSayida() {
        Instant from = Instant.EPOCH;
        Instant to = Instant.parse("9999-01-01T00:00:00Z");
        long fullPage = countStatements(() -> assertThat(
                transactionQueries.pageByIban(mine.getIban(), from, to, PageRequest.of(0, 2)).getTotalElements())
                .isEqualTo(COUNTERPARTIES));
        long singlePage = countStatements(() -> assertThat(
                transactionQueries.pageByIban(mine.getIban(), from, to, PageRequest.of(0, 20)).getContent())
                .hasSize(COUNTERPARTIES));

        log.info("Sayfalı hareketler: dolu sayfa {} sorgu, tek sayfa {} sorgu", fullPage, singlePage);
        assertThat(fullPage).isEqualTo(3);
        assertThat(singlePage).isEqualTo(2);
    }
}
