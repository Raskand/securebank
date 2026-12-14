package com.securebank.security;

import com.securebank.core.model.User;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Gün 13: Spring Security'nin gördüğü kullanıcı. Alan nesnesini ({@link User}) sarar: kimlik doğrulandıktan sonra
 * uygulama aynı nesneden kullanıcının kimliğine (UUID) ulaşır, ikinci bir sorgu gerekmez. Rol → {@code ROLE_CUSTOMER}
 * yetkisi ({@code hasRole("CUSTOMER")} "ROLE_" önekini kendisi ekler).
 */
public record SecureBankUserDetails(User user) implements UserDetails {

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }

    @Override
    public String getPassword() {
        return user.getPasswordHash();
    }

    @Override
    public String getUsername() {
        return user.getUsername();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true; // kilit Redis'te (LoginAttemptService), kullanıcı kaydında değil
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
