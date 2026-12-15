package com.securebank.security;

import com.securebank.core.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Gün 13: kendi {@link UserDetailsService}'imiz: kullanıcıyı {@code users} tablosundan (çekirdeğin
 * {@code UserRepository} portu üzerinden) yükler. {@code DaoAuthenticationProvider} bunu çağırır, sonra şifreyi
 * {@code PasswordEncoder.matches} ile karşılaştırır.
 *
 * <p>{@link UsernameNotFoundException} dışarı sızmaz: provider onu "kötü kimlik bilgisi" ile aynı istisnaya çevirir
 * ({@code hideUserNotFoundExceptions}) ve kullanıcı yokken de sahte bir şifre karşılaştırması yapar: yanıt süresi
 * "kullanıcı var mı" bilgisini sızdırmaz (timing attack).
 */
@Service
public class SecureBankUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    public SecureBankUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        return users.findByUsername(username)
                .map(SecureBankUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("Kullanıcı yok"));
    }
}
