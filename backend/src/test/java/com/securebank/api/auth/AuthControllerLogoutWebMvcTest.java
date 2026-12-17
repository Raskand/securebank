package com.securebank.api.auth;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.securebank.app.CurrentUserProvider;
import com.securebank.config.SecurityConfig;
import com.securebank.core.repository.UserRepository;
import com.securebank.security.AuthService;
import com.securebank.security.AuthService.LogoutOutcome;
import com.securebank.security.JwtService;
import com.securebank.security.TokenBlacklist;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Gün 16 (Gün 15 fix-2 denetimi, Sorun 3): çıkışın cookie kararı HTTP seviyesinde. {@code AuthServiceTest} yalnızca
 * {@code LogoutOutcome}'a bakıyor; cookie'nin gerçekten silinip silinmediği ({@code Set-Cookie: ...; Max-Age=0})
 * controller'da ve tarayıcının gördüğü başlıkta belli olur.
 *
 * <p>Kural: refresh token iptal edildiyse cookie silinir (işe yaramaz); edilemediyse KALIR, yoksa "tekrar dene" hiçbir
 * şeyi iptal etmeden 204 dönerdi.
 */
@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerLogoutWebMvcTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AuthService auth;
    @MockitoBean
    CurrentUserProvider currentUser;
    @MockitoBean
    JwtService jwt;
    @MockitoBean
    TokenBlacklist blacklist;
    @MockitoBean
    UserRepository users;
    @MockitoBean
    UserDetailsService userDetailsService;

    @Test
    void ikiIptalDeTamamsa204VeCookieSilinir() throws Exception {
        when(auth.logout("access-1", "refresh-1")).thenReturn(new LogoutOutcome(true, true));

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer access-1")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE, "refresh-1")))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", containsString(AuthController.REFRESH_COOKIE + "=")))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
    }

    @Test
    void accessIptaliBasarisizRefreshIptalEdildiyse503AmaCookieSilinir() throws Exception {
        when(auth.logout("access-1", "refresh-1")).thenReturn(new LogoutOutcome(false, true));

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer access-1")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE, "refresh-1")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
    }

    @Test
    void refreshIptalEdilemediyse503VeCookieKalir() throws Exception {
        when(auth.logout("access-1", "refresh-1")).thenReturn(new LogoutOutcome(true, false));

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer access-1")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE, "refresh-1")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void tokenVeCookieOlmadanDaCikisAcikUc() throws Exception {
        when(auth.logout(null, null)).thenReturn(new LogoutOutcome(true, true));

        mvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent());
    }
}
