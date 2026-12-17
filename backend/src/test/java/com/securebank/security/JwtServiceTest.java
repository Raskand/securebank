package com.securebank.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.securebank.core.model.Role;
import com.securebank.core.model.User;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Gün 15: JWT üretme ve doğrulama, sabit saatle (Spring'siz). Saldırı biçimleri tek tek. */
class JwtServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final String SECRET = "test-only-jwt-secret-0123456789-abcdefghij";
    private final User user = User.create("aras", "{noop}x", Role.CUSTOMER);

    private static AuthProperties props(String secret, String issuer) {
        return new AuthProperties(secret, issuer, Duration.ofMinutes(15), Duration.ofDays(7), true, List.of());
    }

    private static JwtService at(Instant instant) {
        return new JwtService(props(SECRET, "securebank"), Clock.fixed(instant, ZoneOffset.UTC));
    }

    @Test
    void uretilenTokenDogrulanirIcerikDogru() {
        var token = at(NOW).issue(user, "sid-1");

        var claims = at(NOW.plusSeconds(60)).verify(token.token()).orElseThrow();

        assertThat(claims.userId()).isEqualTo(user.getId());
        assertThat(claims.jti()).isEqualTo(token.jti());
        assertThat(claims.roles()).containsExactly("CUSTOMER");
        assertThat(claims.sid()).isEqualTo("sid-1"); // Gün 15 fix-2: oturum kimliği
        assertThat(claims.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(token.toString()).doesNotContain(token.token()); // log'a düşmez
    }

    @Test
    void suresiDolmusTokenReddedilir() {
        var token = at(NOW).issue(user, "sid-1");
        assertThat(at(NOW.plus(Duration.ofMinutes(15))).verify(token.token())).isEmpty();
    }

    /** Gün 16: çıkış süresi dolmuş token'dan da oturumu bulur; ama imzasız/başka anahtarlı token'dan BULMAZ. */
    @Test
    void cikisIcinSuresiDolmusTokendanSidOkunurSahtesindenOkunmaz() {
        var token = at(NOW).issue(user, "sid-1");
        var later = at(NOW.plus(Duration.ofHours(3)));
        assertThat(later.verify(token.token())).isEmpty(); // kimlik doğrulamada geçersiz
        assertThat(later.sessionIdForLogout(token.token())).contains("sid-1");

        var foreign = new JwtService(props("baska-bir-anahtar-0123456789-abcdefghijklm", "securebank"),
                Clock.fixed(NOW, ZoneOffset.UTC)).issue(user, "baskasinin-sid");
        assertThat(later.sessionIdForLogout(foreign.token())).isEmpty();
        assertThat(later.sessionIdForLogout("bozuk.token.")).isEmpty();
        assertThat(later.sessionIdForLogout(null)).isEmpty();
    }

    @Test
    void baskaAnahtarlaImzalanmisTokenReddedilir() {
        var foreign = new JwtService(props("baska-bir-anahtar-0123456789-abcdefghijklm", "securebank"),
                Clock.fixed(NOW, ZoneOffset.UTC)).issue(user, "sid-1");
        assertThat(at(NOW).verify(foreign.token())).isEmpty();
    }

    @Test
    void baskaIssuerReddedilir() {
        var foreign = new JwtService(props(SECRET, "baska-sistem"), Clock.fixed(NOW, ZoneOffset.UTC)).issue(user, "sid-1");
        assertThat(at(NOW).verify(foreign.token())).isEmpty();
    }

    @Test
    void icerigiDegistirilmisTokenReddedilir() {
        String[] parts = at(NOW).issue(user, "sid-1").token().split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("CUSTOMER", "ADMIN"); // rolünü yükseltmeye çalış
        String forged = parts[0] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + parts[2];
        assertThat(at(NOW).verify(forged)).isEmpty();
    }

    @Test
    void algNoneReddedilir() {
        String[] parts = at(NOW).issue(user, "sid-1").token().split("\\.");
        String none = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        assertThat(at(NOW).verify(none + "." + parts[1] + ".")).isEmpty();
    }

    @Test
    void cokKisaAnahtarlaUygulamaAcilmaz() {
        assertThatThrownBy(() -> props("kisa", "securebank"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("32");
    }
}
