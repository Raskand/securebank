package com.securebank.core.repository;

import com.securebank.core.model.User;
import java.util.Optional;
import java.util.UUID;

/** Gün 10: kullanıcılar (DB'de {@code users}). Gün 13'te login {@link #findByUsername} ile kullanıcıyı bulacak. */
public interface UserRepository extends Repository<User, UUID> {

    Optional<User> findByUsername(String username);
}
