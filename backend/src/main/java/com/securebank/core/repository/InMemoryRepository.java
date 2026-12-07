package com.securebank.core.repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Bellek içi depoların ortak tabanı. Kimlik, verilen fonksiyonla varlıktan çıkarılır
 * ({@code Account::getIban}, {@code Transaction::id}): generic kod, somut tipi bilmeden çalışır.
 *
 * <p>{@link LinkedHashMap}: ekleme sırasını korur, {@code findAll} her seferinde aynı sırayı döner (HashMap'te sıra
 * tanımsızdır; testler ve ekranlar "bazen farklı sıra" ile şaşırmasın). Thread-safe DEĞİL: Gün 5'te concurrency.
 */
public abstract class InMemoryRepository<T, ID> implements Repository<T, ID> {

    protected final Map<ID, T> store = new LinkedHashMap<>();
    private final Function<? super T, ? extends ID> idOf;

    protected InMemoryRepository(Function<? super T, ? extends ID> idOf) {
        this.idOf = Objects.requireNonNull(idOf, "idOf");
    }

    @Override
    public T save(T entity) {
        Objects.requireNonNull(entity, "entity");
        beforeSave(entity);
        store.put(idOf.apply(entity), entity);
        return entity;
    }

    /** Alt sınıfın kayıttan önce kural koyabileceği kanca (ör. tekrar eden IBAN). */
    protected void beforeSave(T entity) {}

    @Override
    public Optional<T> findById(ID id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<T> findAll() {
        return List.copyOf(store.values());
    }

    @Override
    public boolean deleteById(ID id) {
        return store.remove(id) != null;
    }

    /** Alt sınıflar için: koşula uyanlar, değiştirilemez liste. */
    protected List<T> filter(java.util.function.Predicate<? super T> predicate) {
        List<T> result = new ArrayList<>();
        store.values().forEach(t -> {
            if (predicate.test(t)) {
                result.add(t);
            }
        });
        return List.copyOf(result);
    }
}
