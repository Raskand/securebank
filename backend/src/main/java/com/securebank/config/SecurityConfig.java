package com.securebank.config;

import com.securebank.api.auth.AuthController;
import com.securebank.core.repository.UserRepository;
import com.securebank.security.AuthProperties;
import com.securebank.security.JwtAuthenticationFilter;
import com.securebank.security.JwtService;
import com.securebank.security.TokenBlacklist;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Gün 13: güvenlik zinciri. Gün 8'deki geçici {@code permitAll()} KALDIRILDI: açık olanlar sadece kayıt, giriş,
 * sağlık kontrolü ve API belgesi; geri kalan her istek kimlik ister.
 *
 * <p>Filtre zinciri (sırayla, özet): ... → {@code CorsFilter} (Gün 15) → {@link JwtAuthenticationFilter} (JWT →
 * SecurityContext) →
 * {@code UsernamePasswordAuthenticationFilter} (form login, kapalı) → ... → {@code ExceptionTranslationFilter}
 * (kimliksiz → 401, yetkisiz → 403) → {@code AuthorizationFilter} (aşağıdaki kurallar).
 *
 * <p>CSRF kapalı ve bu bilinçli: kimlik bilgisi cookie'de değil {@code Authorization} header'ında; tarayıcı onu başka
 * bir siteden gelen isteğe kendiliğinden EKLEMEZ, CSRF saldırısının dayandığı şey tam olarak bu otomatik ekleme.
 * Gün 15: refresh token HttpOnly cookie'de, ama cookie sadece {@code /api/auth} yoluna, {@code SameSite=Strict} ile
 * ve özel bir başlık zorunluluğuyla gider (bkz. {@link AuthController}); para hareketi yapan uçlar cookie görmez.
 *
 * <p><b>Gün 15, roller:</b> {@code @EnableMethodSecurity} ile metot seviyesinde {@code @PreAuthorize}
 * ({@code AdminController}). URL kuralı ({@code /api/admin/**} → ADMIN) da var: biri unutulsa diğeri korur.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwt, TokenBlacklist blacklist,
            UserRepository users) throws Exception {
        return http
                .cors(Customizer.withDefaults()) // corsConfigurationSource bean'ini kullanır
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable()) // kendi uç noktamız: POST /api/auth/logout
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/refresh",
                                "/api/auth/logout").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Gün 17: SOAP kur servisi (açık piyasa verisi) ve WSDL. Gerçekte WS-Security ya da mTLS ile korunur.
                        .requestMatchers("/ws", "/ws/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthenticationFilter(jwt, blacklist, users),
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
     * Gün 15: CORS. Tarayıcı, başka bir origin'deki sayfanın (ör. React dev sunucusu {@code localhost:3000}) bu API'yi
     * çağırmasına ancak sunucu izin verirse olanak tanır. Sadece listelenen origin'ler; {@code allowCredentials}
     * refresh cookie'si için şart ve bu yüzden {@code *} KULLANILAMAZ (tarayıcı reddeder; kullanılabilseydi her site
     * kullanıcının cookie'siyle istek atabilirdi). Vite proxy'siyle (aynı origin) CORS'a hiç gerek kalmaz.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(AuthProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.allowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key",
                AuthController.REFRESH_HEADER));
        cors.setExposedHeaders(List.of("Location", "Retry-After"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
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
