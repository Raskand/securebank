package com.securebank.core.repository;

import com.securebank.core.exception.DuplicateAccountException;
import com.securebank.core.model.Account;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * {@code Map<String, Account>}, anahtar = IBAN.
 *
 * <p><b>Aynı IBAN ile ikinci kayıt engellenir:</b> map'te bu IBAN varsa ve kayıtlı hesabın {@code id}'si farklıysa bu
 * yeni bir hesaptır ve {@link DuplicateAccountException} ile reddedilir. Aynı id ile tekrar {@code save} = güncelleme (upsert), izinlidir.
 * Anahtar IBAN olduğu için {@code put} sessizce üzerine yazardı; kontrol olmasa ikinci hesap ilkini YOK EDERDİ.
 */
public class InMemoryAccountRepository extends InMemoryRepository<Account, String> implements AccountRepository {

    public InMemoryAccountRepository() {
        super(Account::getIban);
    }

    @Override
    protected void beforeSave(Account account) {
        findById(account.getIban())
                .filter(existing -> !existing.getId().equals(account.getId()))
                .ifPresent(existing -> {
                    throw new DuplicateAccountException(account.getIban());
                });
    }

    /** "tr33 0006 ..." ile arama da kayıtlı "TR330006..." hesabını bulur. */
    @Override
    protected String canonicalId(String iban) {
        return Account.canonicalIban(iban);
    }

    @Override
    public List<Account> findByOwner(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        return filter(account -> account.getOwner().getId().equals(userId));
    }
}
