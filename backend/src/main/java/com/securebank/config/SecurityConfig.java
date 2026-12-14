package com.securebank.config;

import com.securebank.core.repository.UserRepository;
import com.securebank.security.AccessTokenService;
import com.securebank.security.BearerTokenAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Gün 13: güvenlik zinciri. Gün 8'deki geçici {@code permitAll()} KALDIRILDI: açık olanlar sadece kayıt, giriş,
 * sağlık kontrolü ve API belgesi; geri kalan her istek kimlik ister.
 *
 * <p>Filtre zinciri (sırayla, özet): ... → {@link BearerTokenAuthenticationFilter} (token → SecurityContext) →
 * {@code UsernamePasswordAuthenticationFilter} (form login, kapalı) → ... → {@code ExceptionTranslationFilter}
 * (kimliksiz → 401, yetkisiz → 403) → {@code AuthorizationFilter} (aşağıdaki kurallar).
 *
 * <p>CSRF kapalı ve bu bilinçli: kimlik bilgisi cookie'de değil {@code Authorization} header'ında; tarayıcı onu başka
 * bir siteden gelen isteğe kendiliğinden EKLEMEZ, CSRF saldırısının dayandığı şey tam olarak bu otomatik ekleme.
 * Gün 15'te refresh token HttpOnly cookie'ye girince o uç nokta için SameSite + CSRF yeniden konuşulacak.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccessTokenService tokens, UserRepository users)
            throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable()) // kendi uç noktamız: POST /api/auth/logout
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new BearerTokenAuthenticationFilter(tokens, users),
                        UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, ex) -> {
                            response.setHeader("WWW-Authenticate", "Bearer"); // RFC 6750
                            writeProblem(response, 401, "Kimlik doğrulama gerekli",
                                    "Bu işlem için giriş yapmalısın.", "UNAUTHORIZED");
                        })
                        .accessDeniedHandler((request, response, ex) -> writeProblem(response, 403, "Yetki yok",
                                "Bu işlem için yetkin yok.", "FORBIDDEN")))
                .build();
    }

    /**
     * Filtre seviyesindeki hatalar {@code @RestControllerAdvice}'a ULAŞMAZ (controller'a hiç gelinmedi); gövde
     * burada, aynı ProblemDetail sözleşmesiyle yazılır. Sabit metinler: kaçış gerektiren kullanıcı girdisi yok.
     */
    private static void writeProblem(HttpServletResponse response, int status, String title, String detail,
            String code) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\",\"code\":\"%s\"}"
                .formatted(title, status, detail, code));
    }

    /**
     * BCrypt (varsayılan maliyet 10 = 2^10 tur; yavaş olması özellik: çalınan özetlere kaba kuvvet pahalı). Delegating:
     * özetin başında algoritma ({@code {bcrypt}$2a$10$…}); ileride Argon2'ye geçişte eski özetler çalışmaya devam eder.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /**
     * {@code DaoAuthenticationProvider}: {@code UserDetailsService} ile kullanıcıyı bulur, {@code PasswordEncoder} ile
     * şifreyi karşılaştırır. Kullanıcı yoksa da sahte bir karşılaştırma yapar (yanıt süresi varlığı sızdırmasın) ve
     * "kullanıcı yok" ile "şifre yanlış"ı aynı {@code BadCredentialsException}'a çevirir.
     */
    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }
}
