/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception.TrustedLoginUnavailableException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.OctetSequenceKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class TrustedLoginJwtDecoderTest {

    private static ECKey ecKey;
    private static RSAKey rsaKey;

    private String issuerUri;
    private TestAuthorizationServer testAuthorizationServer;
    private TrustedLoginJwtDecoder trustedLoginJwtDecoder;

    @BeforeAll
    static void beforeAll() throws Exception {
        ecKey = new ECKeyGenerator(Curve.P_256).keyID("ec")
            .generate();
        rsaKey = new RSAKeyGenerator(2048).keyID("rsa")
            .generate();
    }

    @BeforeEach
    void beforeEach() {
        testAuthorizationServer = new TestAuthorizationServer();

        issuerUri = testAuthorizationServer.getBaseUrl() + "/api/auth";

        testAuthorizationServer.publishKeys(ecKey.toPublicJWK(), rsaKey.toPublicJWK());
        testAuthorizationServer.publishMetadata("/.well-known/oauth-authorization-server/api/auth", issuerUri);

        trustedLoginJwtDecoder = new TrustedLoginJwtDecoder(Set.of("localhost"));
    }

    @AfterEach
    void afterEach() {
        testAuthorizationServer.close();
    }

    @Test
    void testDecodeAcceptsEcAndRsaSignatures() {
        Jwt ecJwt = decode(TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().build()));
        Jwt rsaJwt = decode(TestAuthorizationServer.sign(rsaKey, JWSAlgorithm.RS256, claims().build()));

        assertThat(ecJwt.getSubject()).isEqualTo("person");
        assertThat(rsaJwt.getSubject()).isEqualTo("person");
    }

    @Test
    void testDecodeAcceptsTheAccessTokenType() {
        String token = TestAuthorizationServer.sign(
            ecKey, JWSAlgorithm.ES256, new JOSEObjectType("at+jwt"), claims().build());

        assertThat(decode(token)).isNotNull();
    }

    @Test
    void testDecodeReadsTheKeysOnce() {
        String token = TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().build());

        decode(token);
        decode(token);

        assertThat(testAuthorizationServer.getRequestedPaths())
            .containsExactly("/.well-known/oauth-authorization-server/api/auth", "/jwks");
    }

    /**
     * A Node.js server with a WebSocket listener never answers a request that offers another protocol.
     */
    @Test
    void testDecodeDoesNotOfferAnotherProtocol() {
        decode(TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().build()));

        assertThat(testAuthorizationServer.getRequestedUpgrades()).isEmpty();
    }

    @Test
    void testDecodeFindsAKeyPublishedLater() throws Exception {
        decode(TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().build()));

        ECKey newEcKey = new ECKeyGenerator(Curve.P_256).keyID("new")
            .generate();

        testAuthorizationServer.publishKeys(newEcKey.toPublicJWK());

        assertThat(decode(TestAuthorizationServer.sign(newEcKey, JWSAlgorithm.ES256, claims().build()))).isNotNull();
    }

    @Test
    void testDecodeFallsBackToTheOpenIdConfiguration() {
        testAuthorizationServer.respond("/.well-known/oauth-authorization-server/api/auth", 404, "");
        testAuthorizationServer.publishMetadata("/api/auth/.well-known/openid-configuration", issuerUri);

        assertThat(decode(TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().build()))).isNotNull();
    }

    @Test
    void testDecodeRejectsAnUnknownKeyAWrongSignatureAndAnotherAlgorithm() throws Exception {
        ECKey unknownEcKey = new ECKeyGenerator(Curve.P_256).keyID("unknown")
            .generate();
        ECKey sameIdEcKey = new ECKeyGenerator(Curve.P_256).keyID("ec")
            .generate();
        OctetSequenceKey octetSequenceKey = new OctetSequenceKeyGenerator(256).keyID("ec")
            .generate();

        assertRejected(TestAuthorizationServer.sign(sameIdEcKey, JWSAlgorithm.ES256, claims().build()));
        assertRejected(TestAuthorizationServer.sign(octetSequenceKey, JWSAlgorithm.HS256, claims().build()));
        assertRejected(TestAuthorizationServer.sign(rsaKey, JWSAlgorithm.PS256, claims().build()));
        assertRejected(TestAuthorizationServer.sign(unknownEcKey, JWSAlgorithm.ES256, claims().build()));
    }

    @Test
    void testDecodeRejectsAnExpiredTokenATokenWithoutExpiryAndAnotherIssuer() {
        Instant now = Instant.now();

        assertRejected(
            TestAuthorizationServer.sign(
                ecKey, JWSAlgorithm.ES256, claims().expirationTime(Date.from(now.minus(Duration.ofMinutes(5))))
                    .build()));
        assertRejected(
            TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().expirationTime(null)
                .build()));
        assertRejected(
            TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().issuer("https://other.example.test")
                .build()));
    }

    @Test
    void testDecodeReportsAnUnreachableLoginAsUnavailable() {
        testAuthorizationServer.close();

        assertUnavailable();
    }

    @Test
    void testDecodeDoesNotAskAFailingLoginForEveryToken() {
        testAuthorizationServer.respond("/.well-known/oauth-authorization-server/api/auth", 500, "");

        assertUnavailable();

        int requestCount = testAuthorizationServer.getRequestedPaths()
            .size();

        assertUnavailable();
        assertUnavailable();

        assertThat(testAuthorizationServer.getRequestedPaths()).hasSize(requestCount);
    }

    @Test
    void testDecodeKeepsRejectingUnknownKeysWithoutReadingTheKeysEachTime() throws Exception {
        ECKey unknownEcKey = new ECKeyGenerator(Curve.P_256).keyID("unknown")
            .generate();

        for (int i = 0; i < 10; i++) {
            assertRejected(TestAuthorizationServer.sign(unknownEcKey, JWSAlgorithm.ES256, claims().build()));
        }

        assertThat(testAuthorizationServer.getRequestedPaths()).hasSizeLessThan(5);
        assertThat(decode(TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().build()))).isNotNull();
    }

    @Test
    void testDecodeReportsUnreadableKeysAsUnavailable() {
        testAuthorizationServer.respond("/jwks", 500, "");

        assertUnavailable();
    }

    @Test
    void testDecodeRefusesMetadataOfAnotherIssuer() {
        testAuthorizationServer.publishMetadata(
            "/.well-known/oauth-authorization-server/api/auth", "https://other.example.test");

        assertUnavailable();
    }

    @Test
    void testDecodeRefusesAnOversizedAnswer() {
        JWKSet jwkSet = new JWKSet(ecKey.toPublicJWK());

        testAuthorizationServer.respond(
            "/jwks", 200, jwkSet + " ".repeat(TrustedLoginJwtDecoder.MAX_RESPONSE_BYTES));

        assertUnavailable();
    }

    @Test
    void testDecodeDoesNotFollowRedirects() {
        testAuthorizationServer.publishMetadata("/moved", issuerUri);
        testAuthorizationServer.redirect(
            "/.well-known/oauth-authorization-server/api/auth", testAuthorizationServer.getBaseUrl() + "/moved");

        assertUnavailable();

        assertThat(testAuthorizationServer.getRequestedPaths()).doesNotContain("/moved");
    }

    @Test
    void testDecodeDoesNotReadFromAPrivateHostThatIsNotAllowed() {
        trustedLoginJwtDecoder = new TrustedLoginJwtDecoder(Set.of());

        assertUnavailable();

        assertThat(testAuthorizationServer.getRequestedPaths()).isEmpty();
    }

    @Test
    void testDecodeDoesNotReadKeysFromAPrivateHostNamedInTheMetadata() {
        InetAddress loopbackAddress = InetAddress.getLoopbackAddress();

        testAuthorizationServer.respond("/.well-known/oauth-authorization-server/api/auth", 200, """
            {"issuer":"%s","jwks_uri":"%s/jwks"}""".formatted(
            issuerUri, testAuthorizationServer.getBaseUrl()
                .replace("localhost", loopbackAddress.getHostAddress())));

        assertUnavailable();

        assertThat(testAuthorizationServer.getRequestedPaths()).doesNotContain("/jwks");
    }

    private void assertRejected(String token) {
        assertThatExceptionOfType(BadJwtException.class).isThrownBy(() -> decode(token));
    }

    private void assertUnavailable() {
        String token = TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claims().build());

        assertThatExceptionOfType(TrustedLoginUnavailableException.class).isThrownBy(() -> decode(token));
    }

    private JWTClaimsSet.Builder claims() {
        Instant now = Instant.now();

        return new JWTClaimsSet.Builder()
            .issuer(issuerUri)
            .subject("person")
            .expirationTime(Date.from(now.plus(Duration.ofMinutes(5))));
    }

    private Jwt decode(String token) {
        return trustedLoginJwtDecoder.decode(token, issuerUri);
    }
}
