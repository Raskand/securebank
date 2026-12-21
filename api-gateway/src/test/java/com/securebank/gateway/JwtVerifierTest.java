package com.securebank.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Gün 19: gateway'in token kuralları bank-service'inkiyle aynı (imza, alg, süre, issuer, sub, jti). */
class JwtVerifierTest {

    private final JwtVerifier verifier = new JwtVerifier(TestTokens.SECRET, "securebank");

    @Test
    void gecerliTokenKullaniciKimliginiVerir() {
        assertThat(verifier.verify(TestTokens.valid("u-1"))).contains("u-1");
    }

    @Test
    void baskaAnahtarlaImzalanmisReddedilir() {
        String forged = TestTokens.token("u-1", Instant.now().plusSeconds(600), "securebank",
                "baska-bir-anahtar-0123456789-0123456789-xyz");
        assertThat(verifier.verify(forged)).isEmpty();
    }

    @Test
    void suresiDolmusVeBaskaIssuerReddedilir() {
        assertThat(verifier.verify(TestTokens.token("u-1", Instant.now().minusSeconds(1), "securebank",
                TestTokens.SECRET))).isEmpty();
        assertThat(verifier.verify(TestTokens.token("u-1", Instant.now().plusSeconds(600), "baska",
                TestTokens.SECRET))).isEmpty();
    }

    @Test
    void imzasizAlgNoneVeBozukTokenReddedilir() {
        String valid = TestTokens.valid("u-1");
        String payload = valid.split("\\.")[1];
        String algNone = "eyJhbGciOiJub25lIn0." + payload + ".";
        assertThat(verifier.verify(algNone)).isEmpty();
        assertThat(verifier.verify("bozuk")).isEmpty();
    }

    @Test
    void kisaAnahtarlaAcilmaz() {
        assertThatThrownBy(() -> new JwtVerifier("kisa", "securebank")).isInstanceOf(IllegalStateException.class);
    }
}
