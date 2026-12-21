package com.securebank.persistence;

import com.securebank.core.model.TransactionStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

    /** Gün 11: sahibi de aynı sorguda (alan nesnesine çevirirken {@code owner}'a dokunuluyor; ayrı SELECT olmasın). */
    @EntityGraph(attributePaths = "owner")
    Optional<AccountEntity> findByIban(String iban);

    /** {@code owner.id} üzerinden: Spring Data {@code ownerId}'yi {@code owner_id} sütununa çevirir. */
    @EntityGraph(attributePaths = "owner")
    List<AccountEntity> findByOwnerIdOrderByCreatedAtAscIdAsc(UUID ownerId);

    /**
     * Gün 11: {@code SELECT ... FOR UPDATE}. Satır kilidi transaction bitene (commit/rollback) kadar tutulur; aynı satırı
     * kilitlemek ya da güncellemek isteyen başka transaction bekler. Okuma (düz SELECT) beklemez: PostgreSQL MVCC.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AccountEntity a where a.id = :id")
    Optional<AccountEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query("select a.id from AccountEntity a where a.iban in :ibans")
    List<UUID> findIdsByIbanIn(@Param("ibans") Collection<String> ibans);

    boolean existsByIbanAndIdNot(String iban, UUID id);

    /**
     * Gün 18: yönetici araması. LIKE özel karakterleri ({@code %}, {@code _}) çağıranda kaçışlanır: "%" aramak tüm
     * hesapları listelemesin. Sahip aynı sorguda (EntityGraph: N+1 yok); sonuç sayısı {@code Pageable} ile sınırlı.
     */
    @EntityGraph(attributePaths = "owner")
    @Query("""
            select a from AccountEntity a join a.owner u
            where a.iban like concat('%', :iban, '%') escape '!'
               or lower(u.username) like concat('%', :username, '%') escape '!'
            order by u.username, a.iban""")
    List<AccountEntity> search(@Param("iban") String iban, @Param("username") String username,
            org.springframework.data.domain.Pageable page);
}

interface TransactionJpaRepository extends JpaRepository<TransactionEntity, UUID> {

    /**
     * Gün 17: koşullu durum geçişi, tek UPDATE. {@code clearAutomatically}: toplu güncelleme persistence context'i
     * atlar; aynı transaction'da daha önce yüklenmiş entity eski durumu göstermesin.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update TransactionEntity t set t.status = :next, t.completedAt = :at
            where t.id = :id and t.status = :expected""")
    int transition(@Param("id") UUID id, @Param("expected") TransactionStatus expected,
            @Param("next") TransactionStatus next, @Param("at") Instant at);

    /**
     * Bir hesabın gönderen ya da alıcı olduğu işlemler, en yeniden eskiye (eşitlikte id: deterministik).
     * Gün 17 fix: alıcı yalnızca TAMAMLANMIŞ işlemleri görür. Onay bekleyen (PENDING_OTP) ya da iptal edilen bir
     * transferin alıcının hareketlerinde "+50.000" görünmesi "parayı yolladım" dolandırıcılığına malzeme olurdu.
     *
     * <p><b>Gün 11, N+1 düzeltmesi:</b> {@code join fetch} ile iki hesap AYNI sorguda gelir. Önceden (Gün 10) her işlem
     * alan nesnesine çevrilirken {@code fromAccount.getIban()} / {@code toAccount.getIban()} lazy proxy'leri ayrı ayrı
     * yüklüyordu: 1 (işlemler) + 1 (hesabın kendisi) + N (her farklı karşı hesap) sorgu. Ölçüm: {@code NPlusOneTest}.
     * Filtre IBAN'a göre değil hesap kimliğine göre: FK sütunları doğrudan, join'siz, index'li.
     */
    @Query("""
            select t from TransactionEntity t
            join fetch t.fromAccount
            join fetch t.toAccount
            where t.fromAccount.id = :accountId
               or (t.toAccount.id = :accountId and t.status = com.securebank.core.model.TransactionStatus.COMPLETED)
            order by t.createdAt desc, t.id""")
    List<TransactionEntity> findByAccountId(@Param("accountId") UUID accountId);

    /**
     * Gün 11: sayfalı hareketler. {@code @EntityGraph}: iki hesap fetch-join (N+1 yok). {@code @ManyToOne} fetch join'i
     * sayfalamayı bozmaz (satır çoğalmaz); koleksiyon fetch'i ({@code @OneToMany}) olsaydı Hibernate sayfalamayı
     * BELLEKTE yapardı (HHH90003004 uyarısı). Ayrı count sorgusu: join'siz, sadece sayar.
     */
    @EntityGraph(attributePaths = {"fromAccount", "toAccount"})
    @Query(value = """
            select t from TransactionEntity t
            where (t.fromAccount.id = :accountId
                   or (t.toAccount.id = :accountId and t.status = com.securebank.core.model.TransactionStatus.COMPLETED))
              and t.createdAt >= :from and t.createdAt < :to""",
            countQuery = """
            select count(t) from TransactionEntity t
            where (t.fromAccount.id = :accountId
                   or (t.toAccount.id = :accountId and t.status = com.securebank.core.model.TransactionStatus.COMPLETED))
              and t.createdAt >= :from and t.createdAt < :to""")
    Page<TransactionEntity> findPage(@Param("accountId") UUID accountId, @Param("from") Instant from,
            @Param("to") Instant to, Pageable pageable);

    Optional<TransactionEntity> findByIdempotencyKey(String idempotencyKey);

    /** Gün 12: ekstre toplamları; gelen ve giden tek taramada (PostgreSQL {@code FILTER}). */
    interface TotalsView {
        BigDecimal getTotalIncoming();

        BigDecimal getTotalOutgoing();
    }

    // Takma adlar tırnaklı: PostgreSQL tırnaksız adları küçük harfe çevirir, projeksiyon getter'ı eşleşmezdi.
    // Gün 17: alıcı için gelen tutar dövizli işlemde karşı tutar (hesabın kendi para birimi)
    @Query(value = """
            select coalesce(sum(coalesce(t.credited_amount, t.amount)) filter (where t.to_account_id = :accountId), 0)
                       as "totalIncoming",
                   coalesce(sum(t.amount) filter (where t.from_account_id = :accountId), 0) as "totalOutgoing"
            from transactions t
            where (t.from_account_id = :accountId or t.to_account_id = :accountId)
              and t.status = 'COMPLETED'
              and t.created_at >= :from and t.created_at < :to""", nativeQuery = true)
    TotalsView statementTotals(@Param("accountId") UUID accountId, @Param("from") Instant from,
            @Param("to") Instant to);

    /** Gün 12: en yüksek N gerçekleşmiş işlem. {@code List} + {@code Pageable}: LIMIT uygulanır, count sorgusu YOK. */
    @EntityGraph(attributePaths = {"fromAccount", "toAccount"})
    @Query("""
            select t from TransactionEntity t
            where (t.fromAccount.id = :accountId or t.toAccount.id = :accountId)
              and t.status = com.securebank.core.model.TransactionStatus.COMPLETED
              and t.createdAt >= :from and t.createdAt < :to
            order by case when t.toAccount.id = :accountId then coalesce(t.creditedAmount, t.amount)
                          else t.amount end desc, t.createdAt desc, t.id""")
    List<TransactionEntity> findTopCompleted(@Param("accountId") UUID accountId, @Param("from") Instant from,
            @Param("to") Instant to, Pageable pageable);

    /**
     * Gün 12: veritabanı fonksiyonu native query ile. JPQL kullanıcı tanımlı fonksiyonu tanımaz (HQL'in
     * {@code function('…')}'u da olurdu); native SQL'de doğrudan çağrılır. Dönüş NUMERIC → BigDecimal.
     */
    @Query(value = "select fn_daily_transfer_total(:accountId, :day)", nativeQuery = true)
    BigDecimal dailyTransferTotal(@Param("accountId") UUID accountId, @Param("day") LocalDate day);
}

interface AuditLogJpaRepository extends JpaRepository<AuditLogEntity, Long> {}
