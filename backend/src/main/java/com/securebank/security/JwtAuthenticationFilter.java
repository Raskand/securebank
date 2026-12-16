package com.securebank.security;

import com.securebank.core.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gün 15: {@code Authorization: Bearer <JWT>} → imza, süre, issuer ({@link JwtService}) → kara listede değilse
 * ({@link TokenBlacklist}) kullanıcıyı yükleyip istek boyunca {@code SecurityContext}'e koyar.
 *
 * <p><b>Geçersiz token'da zinciri BOZMADAN devam eder:</b> burada 401 yazılmaz. Korumalı bir uç noktaysa sonraki
 * {@code ExceptionTranslationFilter} 401 ProblemDetail döner; açık bir uç noktaysa (login, refresh) istek işlenir. Süresi
 * dolmuş bir token'la refresh çağrısı da böylece çalışır.
 *
 * <p><b>Kullanıcı neden yine DB'den?</b> Token'daki rolle yetinmek mümkündü (sorgusuz). Ama silinen ya da rolü değişen
 * kullanıcı token süresince eski yetkiyle kalırdı; PK sorgusu ucuz, güncel rol ve sahiplik kontrolü için {@code User}
 * nesnesi zaten gerekli. JWT'nin kazancı burada imzanın yerelde doğrulanması, DB'siz olmak değil.
 *
 * <p>{@code OncePerRequestFilter}: forward/error dispatch'lerinde ikinci kez çalışmaz. Bean DEĞİL ({@code new} ile
 * {@code SecurityConfig}'te): {@code @Component} olsaydı Spring Boot onu bir de servlet filtresi olarak kaydederdi.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final JwtService jwt;
    private final TokenBlacklist blacklist;
    private final UserRepository users;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

    public JwtAuthenticationFilter(JwtService jwt, TokenBlacklist blacklist, UserRepository users) {
        this.jwt = jwt;
        this.blacklist = blacklist;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIX)) {
            jwt.verify(header.substring(PREFIX.length()).trim())
                    .filter(claims -> !blacklist.isRevoked(claims.jti()))
                    .ifPresent(claims -> users.findById(claims.userId()).ifPresent(user -> {
                        var details = new SecureBankUserDetails(user);
                        var authentication = UsernamePasswordAuthenticationToken.authenticated(details, null,
                                details.getAuthorities());
                        authentication.setDetails(claims); // logout jti'yi buradan okur
                        SecurityContext context = contextHolder.createEmptyContext();
                        context.setAuthentication(authentication);
                        contextHolder.setContext(context);
                    }));
        }
        chain.doFilter(request, response);
    }
}
