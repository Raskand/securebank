package com.securebank.core.repository;

import com.securebank.core.model.Account;
import java.util.List;
import java.util.UUID;

/** Hesap deposu. Kimlik = IBAN (Account.equals da IBAN'a bakar). */
public interface AccountRepository extends Repository<Account, String> {

    /** Bir kullanıcının hesapları, açılış (ekleme) sırasıyla. */
    List<Account> findByOwner(UUID userId);
}
