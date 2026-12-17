package com.securebank.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.securebank.core.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * Gün 15 fix-2: filtrenin kesinti davranışı. Gerçek bir Redis/DB kesintisini entegrasyon testinde üretmek zor; filtre
 * düz bir sınıf ({@code new} ile kuruluyor), Spring'siz ve sahte istek/yanıtla ({@code spring-test}'in Mock* sınıfları)
 * sınanır.
 */
class JwtAuthenticationFilterTest {

    private final JwtService jwt = mock(JwtService.class);
    private final TokenBlacklist blacklist = mock(TokenBlacklist.class);
    private final UserRepository users = mock(UserRepository.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt, blacklist, users);
    private final JwtService.Claims claims =
            new JwtService.Claims(UUID.randomUUID(), "jti", Instant.now().plusSeconds(600), List.of(), "sid");

    private static MockHttpServletRequest request(String path) {
        var request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.addHeader("Authorization", "Bearer token");
        return request;
    }

    @Test
    void redisKapaliysa503ProblemDetailZincirDevamEtmez() throws Exception {
        when(jwt.verify("token")).thenReturn(Optional.of(claims));
        when(blacklist.isRevoked(anyString(), anyString())).thenThrow(new RedisConnectionFailureException("yok"));
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        filter.doFilter(request("/api/transfers"), response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString()).contains("\"code\":\"AUTH_UNAVAILABLE\"");
        assertThat(chain.getRequest()).isNull(); // istek işlenmedi
    }

    @Test
    void dbKapaliysaDa503() throws Exception {
        when(jwt.verify("token")).thenReturn(Optional.of(claims));
        when(blacklist.isRevoked("jti", "sid")).thenReturn(false);
        when(users.findById(claims.userId())).thenThrow(new CannotCreateTransactionException("DB yok"));
        var response = new MockHttpServletResponse();

        filter.doFilter(request("/api/accounts"), response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(503);
    }

    @Test
    void cikisFiltredenMuafRedisKapaliykenBileControllerUlasir() throws Exception {
        when(jwt.verify("token")).thenReturn(Optional.of(claims));
        when(blacklist.isRevoked(anyString(), anyString())).thenThrow(new RedisConnectionFailureException("yok"));
        var chain = new MockFilterChain();

        filter.doFilter(request("/api/auth/logout"), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull(); // controller'a gitti
    }
}
