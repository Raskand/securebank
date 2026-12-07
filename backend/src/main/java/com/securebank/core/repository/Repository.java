package com.securebank.core.repository;

import java.util.List;
import java.util.Optional;

/**
 * Genel depo sözleşmesi. {@code T}: varlık tipi, {@code ID}: kimlik tipi.
 *
 * <p>Generics sayesinde aynı sözleşme {@code Repository<Account, String>} (IBAN) ve
 * {@code Repository<Transaction, UUID>} için tekrar yazılmadan kullanılır; derleyici yanlış tipte kimlik vermeyi engeller.
 * Gün 9'da Spring Data'nın {@code JpaRepository<T, ID>}'si aynı fikrin hazır hâli olacak.
 *
 * <p>{@link #findById} {@code null} değil {@link Optional} döner: "bulunamadı" ihtimali tipin içinde, çağıran
 * unutamaz. ({@code Optional.get()} yerine {@code orElseThrow}, {@code map}, {@code ifPresent} kullan.)
 */
public interface Repository<T, ID> {

    /** Yeni kaydı ekler ya da aynı kimlikli kaydı günceller; kaydedilen nesneyi döner. */
    T save(T entity);

    Optional<T> findById(ID id);

    /** Değiştirilemez (unmodifiable) liste: çağıran depoyu dışarıdan bozamaz. */
    List<T> findAll();

    /** Kayıt varsa siler; silindiyse true. */
    boolean deleteById(ID id);

    default boolean existsById(ID id) {
        return findById(id).isPresent();
    }
}
