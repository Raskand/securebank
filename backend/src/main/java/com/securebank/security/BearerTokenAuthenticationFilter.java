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
 * Gün 13: {@code Authorization: Bearer <token>} → Redis'te karşılığı varsa kullanıcıyı yükleyip istek boyunca
 * {@code SecurityContext}'e koyar. Token yok ya da geçersizse hiçbir şey yapmaz ve zinciri BOZMADAN devam eder:
 * korumalı bir uç noktaysa sonraki filtre 401 döner, açık bir uç noktaysa (login) istek işlenir.
 *
 * <p>{@code OncePerRequestFilter}: forward/include/error dispatch'lerinde ikinci kez çalışmaz. Bean DEĞİL
 * ({@code SecurityConfig} içinde {@code new}'leniyor): {@code @Component} olsaydı Spring Boot onu güvenlik zincirinin
 * DIŞINDA, servlet filtresi olarak da kaydederdi (iki kez çalışırdı).
 */
public class BearerTokenAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final AccessTokenService tokens;
    private final UserRepository users;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

    public BearerTokenAuthenticationFilter(AccessTokenService tokens, UserRepository users) {
        this.tokens = tokens;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIX)) {
            tokens.resolve(header.substring(PREFIX.length()).trim())
                    .flatMap(users::findById)
                    .map(SecureBankUserDetails::new)
                    .ifPresent(details -> {
                        SecurityContext context = contextHolder.createEmptyContext();
                        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                                details, null, details.getAuthorities()));
                        contextHolder.setContext(context);
                    });
        }
        chain.doFilter(request, response);
    }
}
