package com.securebank.core.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Banka kullanıcısı.
 *
 * <p>Kapsülleme: tüm alanlar {@code private final}; nesne oluşturulduktan sonra değişmez
 * (immutable). Setter yok. Şifre ASLA düz metin tutulmaz; sadece hash'i (Gün 13'te BCrypt).
 */
public final class User {

    private final UUID id;
    private final String username;
    private final String passwordHash;
    private final Role role;

    public User(UUID id, String username, String passwordHash, Role role) {
        this.id = Objects.requireNonNull(id, "id");
        this.username = requireText(username, "username");
        this.passwordHash = requireText(passwordHash, "passwordHash");
        this.role = Objects.requireNonNull(role, "role");
    }

    /** Yeni kullanıcı için rastgele UUID üreten kısayol. */
    public static User create(String username, String passwordHash, Role role) {
        return new User(UUID.randomUUID(), username, passwordHash, role);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " boş olamaz");
        }
        return value;
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    /** passwordHash bilerek YAZDIRILMAZ: log'lara hash bile sızmamalı. */
    @Override
    public String toString() {
        return "User{id=" + id + ", username='" + username + "', role=" + role + "}";
    }
}
