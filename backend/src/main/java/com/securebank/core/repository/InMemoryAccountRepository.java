package com.securebank.core.repository;

import com.securebank.core.model.Account;
import com.securebank.core.model.IbanMask;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * {@code Map<String, Account>}, anahtar = IBAN.
 *
 * <p><b>Aynı IBAN ile ikinci kayıt engellenir:</b> map'te bu IBAN varsa ve kayıtlı hesabın {@code id}'si farklıysa bu
 * yeni bir hesaptır ve reddedilir. Aynı id ile tekrar {@code save} = güncelleme (upsert), izinlidir.
 * Anahtar IBAN olduğu için {@code put} sessizce üzerine yazardı; kontrol olmasa ikinci hesap ilkini YOK EDERDİ.
 */
public class InMemoryAccountRepository extends InMemoryRepository<Account, String> implements AccountRepository {

    public InMemoryAccountRepository() {
        super(Account::getIban);
    }

    @Override
    protected void beforeSave(Account account) {
        Account existing = store.get(account.getIban());
        if (existing != null && !existing.getId().equals(account.getId())) {
            throw new IllegalStateException("Bu IBAN ile kayıtlı bir hesap zaten var: " + IbanMask.mask(account.getIban()));
        }
    }

    @Override
    public List<Account> findByOwner(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        return filter(account -> account.getOwner().getId().equals(userId));
    }
}
