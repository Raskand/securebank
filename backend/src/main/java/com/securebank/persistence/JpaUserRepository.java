package com.securebank.persistence;

import com.securebank.core.model.User;
import com.securebank.core.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Gün 10: çekirdeğin {@link UserRepository} portunun JPA adaptörü. */
@Repository
@Transactional(readOnly = true)
class JpaUserRepository implements UserRepository {

    private final UserJpaRepository users;

    JpaUserRepository(UserJpaRepository users) {
        this.users = users;
    }

    @Override
    @Transactional
    public User save(User user) {
        users.findById(user.getId()).ifPresentOrElse(
                existing -> existing.copyCredentialsFrom(user), // Gün 13: şifre/rol değişikliği (dirty checking)
                () -> users.save(UserEntity.from(user)));
        return user;
    }

    @Override
    public Optional<User> findById(UUID id) {
        return users.findById(id).map(UserEntity::toDomain);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return users.findByUsername(username).map(UserEntity::toDomain);
    }

    @Override
    public List<User> findAll() {
        return users.findAll().stream().map(UserEntity::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean deleteById(UUID id) {
        if (!users.existsById(id)) {
            return false;
        }
        users.deleteById(id);
        return true;
    }
}
