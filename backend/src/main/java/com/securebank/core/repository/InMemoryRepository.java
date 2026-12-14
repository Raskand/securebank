package com.securebank.core.repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.Predicate;

/**
 * Bellek içi depoların ortak tabanı. Kimlik, verilen fonksiyonla varlıktan çıkarılır
 * ({@code Account::getIban}, {@code Transaction::id}): generic kod, somut tipi bilmeden çalışır.
 *
 * <p>{@link LinkedHashMap}: ekleme sırasını korur, {@code findAll} her seferinde aynı sırayı döner (HashMap'te sıra
 * tanımsızdır; testler ve ekranlar "bazen farklı sıra" ile şaşırmasın).
 *
 * <p><b>Thread-safety (Gün 9, Gün 8 denetimi):</b> Gün 8'de bu depolar Spring singleton'ı oldu; Tomcat istekleri
 * (sanal) thread'lerde paralel işliyor. {@code LinkedHashMap} eşzamanlı yazmada iç yapısını bozabilir, ayrıca
 * {@link #beforeSave} kontrolü ile {@code put} arasında başka bir thread aynı IBAN'ı ekleyebilir (check-then-act).
 * {@link ReentrantReadWriteLock}: okumalar birbirini beklemez, yazma tek başına; kontrol + yazma tek kilit altında.
 * {@code synchronized} değil: Java 21'de sanal thread {@code synchronized} blokta beklerken taşıyıcı thread'i bloklar
 * ("pinning", JEP 491 ile Java 24'te düzeldi). Gün 10'da yerini veritabanı (UNIQUE kısıtı, transaction) alacak.
 */
public abstract class InMemoryRepository<T, ID> implements Repository<T, ID> {

    /**
     * {@code private}: alt sınıf {@code store.put} ile {@link #beforeSave} kuralını (ör. aynı IBAN engeli) atlayamasın.
     * Template method'un amacı kuralı tek noktadan zorlamak (Gün 3 denetimi). Alt sınıflar okuma için {@link #findById}
     * ve {@link #filter} kullanır.
     */
    private final Map<ID, T> store = new LinkedHashMap<>();
    private final Function<? super T, ? extends ID> idOf;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    protected InMemoryRepository(Function<? super T, ? extends ID> idOf) {
        this.idOf = Objects.requireNonNull(idOf, "idOf");
    }

    @Override
    public T save(T entity) {
        Objects.requireNonNull(entity, "entity");
        lock.writeLock().lock();
        try {
            beforeSave(entity); // kural kontrolü ve yazma aynı kilit altında: arada başka thread giremez
            store.put(idOf.apply(entity), entity);
            return entity;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** Alt sınıfın kayıttan önce kural koyabileceği kanca (ör. tekrar eden IBAN). */
    protected void beforeSave(T entity) {}

    /** Sorgu anahtarını kanonik biçime çeviren kanca (ör. IBAN'da boşluk/küçük harf). Varsayılan: olduğu gibi. */
    protected ID canonicalId(ID id) {
        return id;
    }

    @Override
    public Optional<T> findById(ID id) {
        Objects.requireNonNull(id, "id");
        return read(() -> Optional.ofNullable(store.get(canonicalId(id))));
    }

    @Override
    public List<T> findAll() {
        return read(() -> List.copyOf(store.values()));
    }

    @Override
    public boolean deleteById(ID id) {
        Objects.requireNonNull(id, "id");
        lock.writeLock().lock();
        try {
            return store.remove(canonicalId(id)) != null;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** Alt sınıflar için: koşula uyanlar, değiştirilemez liste. (Gün 4: Stream ile; {@code toList()} zaten değiştirilemez.) */
    protected List<T> filter(Predicate<? super T> predicate) {
        return read(() -> store.values().stream().filter(predicate).toList());
    }

    private <R> R read(Supplier<R> action) {
        lock.readLock().lock();
        try {
            return action.get();
        } finally {
            lock.readLock().unlock();
        }
    }
}
