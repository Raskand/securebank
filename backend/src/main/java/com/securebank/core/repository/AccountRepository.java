package com.securebank.core.repository;

import com.securebank.core.model.Account;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Hesap deposu. Kimlik = IBAN (Account.equals da IBAN'a bakar). */
public interface AccountRepository extends Repository<Account, String> {

    /** Bir kullanıcının hesapları, açılış (ekleme) sırasıyla. */
    List<Account> findByOwner(UUID userId);

    /**
     * Gün 11: verilen hesapların satırlarını transaction sonuna kadar yazmaya karşı kilitler ({@code SELECT ... FOR
     * UPDATE}). Kilit sırası çağıranın verdiği sıraya DEĞİL, hesap kimliğine göre: A→B ve B→A aynı anda gelse de iki
     * transaction da önce aynı satırı ister, döngüsel bekleme (deadlock) oluşamaz (Gün 5'teki IBAN sırası fikrinin DB
     * karşılığı). Olmayan IBAN sessizce atlanır (404'ü alan servisi verir).
     *
     * <p>Varsayılan: hiçbir şey yapmaz (bellek içi depo; kilidi çağıran yönetir).
     */
    default void lockForUpdate(Collection<String> ibans) {}

    /**
     * Gün 18: yönetici araması. IBAN parçası ({@code ibanPart}, boşluksuz büyük harf) ya da kullanıcı adı parçası
     * ({@code usernamePart}, küçük harf) içeren hesaplar, en fazla {@code limit} tane. Varsayılan: bellek içi tarama
     * (çekirdek testleri); JPA adaptörü tek sorguyla yapar.
     */
    default List<Account> search(String ibanPart, String usernamePart, int limit) {
        return findAll().stream()
                .filter(a -> a.getIban().contains(ibanPart)
                        || a.getOwner().getUsername().toLowerCase(java.util.Locale.ROOT).contains(usernamePart))
                .limit(limit)
                .toList();
    }
}
