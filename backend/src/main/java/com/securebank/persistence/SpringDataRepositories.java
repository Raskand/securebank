package com.securebank.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Gün 10: Spring Data JPA arayüzleri. Gerçekleştirmeyi Spring çalışma anında üretir; metot adından sorgu türetilir
 * ({@code findByIban} → {@code where iban = ?}). Paket-içi (package-private): dışarıdan sadece çekirdeğin
 * {@code AccountRepository} / {@code TransactionRepository} arayüzleri görünür.
 */
interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByUsername(String username);
}

interface AccountJpaRepository extends JpaRepository<AccountEntity, UUID> {

    Optional<AccountEntity> findByIban(String iban);

    /** {@code owner.id} üzerinden: Spring Data {@code ownerId}'yi {@code owner_id} sütununa çevirir (join YOK). */
    List<AccountEntity> findByOwnerIdOrderByCreatedAtAscIdAsc(UUID ownerId);

    boolean existsByIbanAndIdNot(String iban, UUID id);
}

interface TransactionJpaRepository extends JpaRepository<TransactionEntity, UUID> {

    /** Bir IBAN'ın gönderen ya da alıcı olduğu işlemler, en yeniden eskiye (eşitlikte id: deterministik). */
    @Query("""
            select t from TransactionEntity t
            where t.fromAccount.iban = :iban or t.toAccount.iban = :iban
            order by t.createdAt desc, t.id""")
    List<TransactionEntity> findByIban(@Param("iban") String iban);

    Optional<TransactionEntity> findByIdempotencyKey(String idempotencyKey);
}

interface AuditLogJpaRepository extends JpaRepository<AuditLogEntity, Long> {}
