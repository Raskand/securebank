package com.securebank.security;

import com.securebank.app.CurrentUserProvider;
import com.securebank.core.model.User;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Gün 13: oturumdaki kullanıcı artık Spring Security'den. Gün 9–12'deki sabit demo kullanıcı
 * ({@code DemoCurrentUserProvider}) kaldırıldı; servisler bu değişikliği fark etmedi (aynı arayüz).
 */
@Component
class SecurityCurrentUserProvider implements CurrentUserProvider {

    @Override
    public User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SecureBankUserDetails details) {
            return details.user();
        }
        // Güvenlik zinciri korumalı uç noktaya kimliksiz isteği zaten almaz; buraya gelmek bir programlama hatası
        throw new AuthenticationCredentialsNotFoundException("Kimlik doğrulanmamış");
    }
}
