package com.securebank.persistence;

import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Gün 10: {@code users} tablosu. JPA entity'si ile alan nesnesi ({@link User}) AYRI: çekirdek paket JPA'yı bilmiyor
 * (Gün 8'deki karar). Entity'nin JPA'nın istediği şeyleri var (argümansız constructor, değiştirilebilir alanlar);
 * alan nesnesinin kuralları var. Çeviri {@code toDomain()} / {@code from()} ile bu pakette.
 */
@Entity
@Table(name = "users")
class UserEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING) // ORDINAL asla: enum'a sabit eklenince/sıra değişince DB'deki sayıların anlamı kayar
    @Column(nullable = false, length = 20)
    private Role role;

    /**
     * Gün 12 (Gün 10–11 denetimi): kayıt zamanını veritabanı yazar ({@code DEFAULT now()}), uygulama değil
     * ({@code insertable = false}): tek saat kaynağı, uygulama sunucularının saat farkı sıralamayı bozmaz.
     */
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    /** JPA için (reflection ile örnek oluşturur); uygulama kodu kullanmaz. */
    protected UserEntity() {}

    static UserEntity from(User user) {
        var entity = new UserEntity();
        entity.id = user.getId();
        entity.username = user.getUsername();
        entity.passwordHash = user.getPasswordHash();
        entity.role = user.getRole();
        return entity;
    }

    void copyCredentialsFrom(User user) {
        this.passwordHash = user.getPasswordHash();
        this.role = user.getRole();
    }

    User toDomain() {
        return new User(id, username, passwordHash, role);
    }

    UUID getId() {
        return id;
    }
}
