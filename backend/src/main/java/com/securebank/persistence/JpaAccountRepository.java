package com.securebank.persistence;

import com.securebank.core.exception.DuplicateAccountException;
import com.securebank.core.model.Account;
import com.securebank.core.repository.AccountRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gün 10: çekirdeğin {@link AccountRepository} portunun JPA adaptörü (hexagonal: "driven adapter").
 *
 * <p>{@code @Transactional(readOnly = true)} sınıf seviyesinde: entity → alan nesnesi çevirisi lazy {@code owner}'a
 * dokunur; persistence context açıkken yapılmalı ({@code open-in-view: false}, Gün 8). Yazan metotlar ayrıca
 * {@code @Transactional}. Çağıran bir transaction içindeyse (ör. transfer) ona katılırlar (propagation REQUIRED).
 */
@Repository
@Transactional(readOnly = true)
class JpaAccountRepository implements AccountRepository {

    private final AccountJpaRepository accounts;
    private final UserJpaRepository users;

    JpaAccountRepository(AccountJpaRepository accounts, UserJpaRepository users) {
        this.accounts = accounts;
        this.users = users;
    }

    @Override
    @Transactional
    public Account save(Account account) {
        Optional<AccountEntity> existing = accounts.findById(account.getId());
        if (existing.isPresent()) {
            // Yönetilen (managed) entity: alanı değiştirmek yeter, commit'te Hibernate UPDATE üretir (dirty checking)
            existing.get().copyStateFrom(account);
            return account;
        }
        if (accounts.existsByIbanAndIdNot(account.getIban(), account.getId())) {
            throw new DuplicateAccountException(account.getIban()); // son savunma: uq_accounts_iban
        }
        // getReferenceById: kullanıcıyı SELECT etmeden proxy; INSERT'te sadece owner_id gerekir
        accounts.save(AccountEntity.create(account, users.getReferenceById(account.getOwner().getId())));
        return account;
    }

    @Override
    public Optional<Account> findById(String iban) {
        return accounts.findByIban(Account.canonicalIban(iban)).map(AccountEntity::toDomain);
    }

    @Override
    public List<Account> findAll() {
        return accounts.findAll().stream().map(AccountEntity::toDomain).toList();
    }

    /**
     * Gün 11: kimlik sırasıyla {@code FOR UPDATE}. {@code MANDATORY}: transaction dışında çağrılırsa hata. Kilit
     * transaction'ın ömrü kadar yaşar; transaction yoksa kilit anında bırakılır ve hiçbir şeyi korumaz (sessiz bir
     * hata olurdu).
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForUpdate(Collection<String> ibans) {
        List<String> canonical = ibans.stream().map(Account::canonicalIban).distinct().toList();
        accounts.findIdsByIbanIn(canonical).stream()
                .sorted()
                .forEach(accounts::findByIdForUpdate);
    }

    @Override
    public List<Account> search(String ibanPart, String usernamePart, int limit) {
        return accounts.search(escapeLike(ibanPart), escapeLike(usernamePart), PageRequest.of(0, limit)).stream()
                .map(AccountEntity::toDomain).toList();
    }

    /** LIKE kaçışı ('!' kaçış karakteri: ters bölü JPQL/SQL/Java'da ayrı ayrı kaçış ister, okunmaz olur). */
    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    @Override
    public List<Account> findByOwner(UUID userId) {
        return accounts.findByOwnerIdOrderByCreatedAtAscIdAsc(userId).stream().map(AccountEntity::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean deleteById(String iban) {
        return accounts.findByIban(Account.canonicalIban(iban)).map(entity -> {
            accounts.delete(entity);
            return true;
        }).orElse(false);
    }
}
