package com.securebank.gateway;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Testlerde bank-service'in ürettiği biçimde access token (HS256, iss, sub, jti, exp). */
final class TestTokens {

    static final String SECRET = "test-only-gateway-jwt-secret-0123456789-abc";

    private TestTokens() {}

    static String token(String subject, Instant expiresAt, String issuer, String secret) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(issuer).subject(subject)
                    .jwtID(UUID.randomUUID().toString()).issueTime(new Date())
                    .expirationTime(Date.from(expiresAt)).build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    static String valid(String subject) {
        return token(subject, Instant.now().plusSeconds(600), "securebank", SECRET);
    }
}
