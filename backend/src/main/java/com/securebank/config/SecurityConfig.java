package com.securebank.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Gün 8: GEÇİCİ güvenlik ayarı. Spring Security classpath'e girdiği an varsayılan olarak her isteği kilitler
 * (form login + rastgele şifre). Gün 9–12'de API'yi geliştirebilmek için her şey açık; Gün 13'te
 * {@code permitAll()} kaldırılıp JWT'li kimlik doğrulama gelecek. Bu sınıf o güne kadar main'e "açık API" olarak
 * girmiş olur; prod'a çıkmayan bir bootcamp projesi olduğu için bilinçli bir ara adım.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // REST API, cookie'li oturum yok (STATELESS): CSRF token'ı cookie tabanlı oturumu korur, burada gereksiz.
                // Gün 13'te token Authorization header'ında taşınacak; cookie'ye geçilirse CSRF yeniden açılmalı.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // TODO(Gün 13): permitAll kaldırılacak; sadece /api/auth/**, /actuator/health ve Swagger açık kalacak.
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }
}
