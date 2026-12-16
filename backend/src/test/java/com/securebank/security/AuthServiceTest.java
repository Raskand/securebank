package com.securebank.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.securebank.core.repository.UserRepository;
import com.securebank.persistence.AuthAuditLog;
import com.securebank.security.AuthExceptions.AuthUnavailableException;
import com.securebank.security.AuthExceptions.InvalidCredentialsException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * Gün 14 (Gün 13 fix denetimi): giriş sırasındaki ALTYAPI hatası (DB kesintisi) "şifre hatalı" sayılmamalı. Bunu
 * gerçek bir DB kesintisiyle sınamak zor; Mockito ile {@link AuthenticationManager}'ın Spring'in sardığı hatayı
 * fırlatmasını taklit ederiz (Gün 6: mock = davranışı programlanmış sahte nesne).
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    UserRepository users;
    @Mock
    PasswordEncoder encoder;
    @Mock
    PasswordPolicy policy;
    @Mock
    AuthenticationManager authenticationManager;
    @Mock
    LoginAttemptService attempts;
    @Mock
    JwtService jwt;
    @Mock
    RefreshTokenService refreshTokens;
    @Mock
    TokenBlacklist blacklist;
    @Mock
    AuthAuditLog audit;
    @Mock
    AuthProperties properties;
    @InjectMocks
    AuthService auth;

    @Test
    void altyapiHatasi503HakGeriVerilir() {
        when(attempts.reserve("aras")).thenReturn(1L);
        when(attempts.isOverLimit(1L)).thenReturn(false);
        when(authenticationManager.authenticate(any()))
                .thenThrow(new InternalAuthenticationServiceException("DB bağlantısı yok"));

        assertThatThrownBy(() -> auth.login("Aras", "Herhangi.Sifre.1", "127.0.0.1"))
                .isInstanceOf(AuthUnavailableException.class)
                .hasCauseInstanceOf(InternalAuthenticationServiceException.class);

        verify(attempts).release("aras");
        verify(attempts, never()).failed(anyString(), anyLong());
        verify(audit).record(eq("LOGIN_ERROR"), eq("aras"), anyString());
    }

    /** Gün 14 fix: DB kapalıyken audit de yazamaz; o hata 503'ün önüne geçip 500 üretmemeli. */
    @Test
    void auditYazilamasaBile503() {
        when(attempts.reserve("aras")).thenReturn(1L);
        when(attempts.isOverLimit(1L)).thenReturn(false);
        when(authenticationManager.authenticate(any()))
                .thenThrow(new InternalAuthenticationServiceException("DB bağlantısı yok"));
        doThrow(new CannotCreateTransactionException("DB kapalı")).when(audit)
                .record(eq("LOGIN_ERROR"), anyString(), anyString());

        assertThatThrownBy(() -> auth.login("aras", "Herhangi.Sifre.1", "127.0.0.1"))
                .isInstanceOf(AuthUnavailableException.class);
        verify(attempts).release("aras");
    }

    /** Gün 14 fix: Redis (deneme sayacı) kapalıysa giriş açık bırakılmaz: 503, şifreye bakılmaz. */
    @Test
    void redisKapaliysa503SifreyeBakilmaz() {
        when(attempts.reserve("aras")).thenThrow(new RedisConnectionFailureException("Redis yok"));

        assertThatThrownBy(() -> auth.login("aras", "Herhangi.Sifre.1", "127.0.0.1"))
                .isInstanceOf(AuthUnavailableException.class);
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void yanlisSifreHalaHakTuketir() {
        when(attempts.reserve("aras")).thenReturn(2L);
        when(attempts.isOverLimit(2L)).thenReturn(false);
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("yanlış"));

        assertThatThrownBy(() -> auth.login("aras", "Yanlis.Sifre.1", "127.0.0.1"))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(attempts).failed("aras", 2L);
        verify(attempts, never()).release(anyString());
    }
}
