package com.securebank.security;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

    // ---- Gün 15 fix ----

    @Test
    void kilitliyseAuditYazilamasaBile423() {
        when(attempts.reserve("aras")).thenReturn(6L);
        when(attempts.isOverLimit(6L)).thenReturn(true);
        doThrow(new CannotCreateTransactionException("DB kapalı")).when(audit)
                .record(eq("LOGIN_LOCKED"), anyString(), anyString());

        assertThatThrownBy(() -> auth.login("aras", "x", "127.0.0.1"))
                .isInstanceOf(AuthExceptions.LoginLockedException.class);
    }

    @Test
    void refreshSonrasiDbHatasindaTokenGeriKonur503() {
        var consumed = new RefreshTokenService.Consumed("eski", UUID.randomUUID(), "sid-1", Duration.ofDays(6));
        when(refreshTokens.consume("eski")).thenReturn(Optional.of(consumed));
        when(users.findById(consumed.userId())).thenThrow(new CannotCreateTransactionException("DB kapalı"));

        assertThatThrownBy(() -> auth.refresh("eski")).isInstanceOf(AuthUnavailableException.class);

        verify(refreshTokens).restore(consumed);
    }

    /** Gün 15 fix-3: iptal edilmiş oturumun refresh token'ı 401; tüketildi, geri konmaz, kullanıcı bile okunmaz. */
    @Test
    void iptalEdilmisOturumunRefreshi401GeriKonmaz() {
        var consumed = new RefreshTokenService.Consumed("eski", UUID.randomUUID(), "sid-1", Duration.ofDays(6));
        when(refreshTokens.consume("eski")).thenReturn(Optional.of(consumed));
        when(blacklist.isSessionRevoked("sid-1")).thenReturn(true);

        assertThatThrownBy(() -> auth.refresh("eski")).isInstanceOf(AuthExceptions.RefreshInvalidException.class);

        verify(refreshTokens, never()).restore(any());
        verify(users, never()).findById(any());
    }

    /** Oturum kontrolü sırasında Redis düşerse token yanmaz (geri konur), 503. */
    @Test
    void refreshteOturumKontroluRedisHatasindaGeriKonur503() {
        var consumed = new RefreshTokenService.Consumed("eski", UUID.randomUUID(), "sid-1", Duration.ofDays(6));
        when(refreshTokens.consume("eski")).thenReturn(Optional.of(consumed));
        when(blacklist.isSessionRevoked("sid-1")).thenThrow(new RedisConnectionFailureException("Redis yok"));

        assertThatThrownBy(() -> auth.refresh("eski")).isInstanceOf(AuthUnavailableException.class);

        verify(refreshTokens).restore(consumed);
    }

    @Test
    void refreshKullanilmisToken401GeriKonmaz() {
        when(refreshTokens.consume("eski")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auth.refresh("eski")).isInstanceOf(AuthExceptions.RefreshInvalidException.class);

        verify(refreshTokens, never()).restore(any());
    }

    @Test
    void cikistaKaraListeHatasiRefreshIptaliniEngellemez() {
        var access = new JwtService.Claims(UUID.randomUUID(), "jti-1", Instant.now().plusSeconds(600), List.of(),
                "sid-1");
        when(jwt.verify("access")).thenReturn(Optional.of(access));
        doThrow(new RedisConnectionFailureException("Redis yok")).when(blacklist).revoke(anyString(), any());

        var outcome = auth.logout("access", "refresh");

        assertThat(outcome.accessRevoked()).isFalse();
        assertThat(outcome.refreshRevoked()).isTrue();
        verify(refreshTokens).revoke("refresh"); // diğer iptal yine denendi
    }

    /** Gün 15 fix-2: çıkış oturumun (sid) tamamını iptal eder; access token yoksa sid refresh token'dan okunur. */
    @Test
    void cikisOturumuIptalEderAccessYoksaRefreshtenBulur() {
        when(jwt.verify(null)).thenReturn(Optional.empty());
        when(refreshTokens.sessionOf("refresh")).thenReturn(Optional.of("sid-9"));

        var outcome = auth.logout(null, "refresh");

        assertThat(outcome.complete()).isTrue();
        verify(blacklist).revokeSession(eq("sid-9"), any());
        verify(refreshTokens).revoke("refresh");
    }

    /** Gün 16: access token süresi dolmuş ve refresh tüketilmiş olsa da çıkış oturumu bulur (imzalı token'dan). */
    @Test
    void suresiDolmusAccessTokendanSidIleCikis() {
        when(jwt.verify("suresi-dolmus")).thenReturn(Optional.empty());
        when(jwt.sessionIdForLogout("suresi-dolmus")).thenReturn(Optional.of("sid-7"));

        var outcome = auth.logout("suresi-dolmus", "tuketilmis-refresh");

        assertThat(outcome.complete()).isTrue();
        verify(blacklist).revokeSession(eq("sid-7"), any());
        verify(refreshTokens, never()).sessionOf(anyString());
    }

    @Test
    void refreshIptalEdilemezseSonucBunuSoyler() {
        when(jwt.verify(null)).thenReturn(Optional.empty());
        when(refreshTokens.sessionOf("refresh")).thenReturn(Optional.empty());
        doThrow(new RedisConnectionFailureException("Redis yok")).when(refreshTokens).revoke("refresh");

        var outcome = auth.logout(null, "refresh");

        assertThat(outcome.refreshRevoked()).isFalse(); // controller cookie'yi SİLMEZ
    }
}
