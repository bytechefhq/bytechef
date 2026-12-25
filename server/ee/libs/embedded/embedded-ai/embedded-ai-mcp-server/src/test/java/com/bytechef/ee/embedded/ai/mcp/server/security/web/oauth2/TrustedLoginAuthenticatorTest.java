/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.ai.mcp.server.security.web.authentication.EmbeddedMcpServerApiKeyAuthenticationToken;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception.InsufficientScopeException;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.service.TrustedLoginService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantKey;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class TrustedLoginAuthenticatorTest {

    private static final String PUBLIC_URL = "https://bytechef.example.test";
    private static final String SECRET_KEY = String.valueOf(TenantKey.of("tenant-a"));

    private static ECKey ecKey;

    private final McpServer mcpServer = mock(McpServer.class);
    private final McpServerService mcpServerService = mock(McpServerService.class);
    private final TrustedLogin trustedLogin = new TrustedLogin();
    private final TrustedLoginService trustedLoginService = mock(TrustedLoginService.class);

    private String issuerUri;
    private TestAuthorizationServer testAuthorizationServer;
    private TrustedLoginAuthenticator trustedLoginAuthenticator;

    @BeforeAll
    static void beforeAll() throws Exception {
        ecKey = new ECKeyGenerator(Curve.P_256).keyID("ec")
            .generate();
    }

    @BeforeEach
    void beforeEach() {
        testAuthorizationServer = new TestAuthorizationServer();

        issuerUri = testAuthorizationServer.getBaseUrl();

        testAuthorizationServer.publishKeys(ecKey.toPublicJWK());
        testAuthorizationServer.publishMetadata("/.well-known/oauth-authorization-server", issuerUri);

        trustedLogin.setEnvironment(Environment.STAGING);
        trustedLogin.setExternalUserIdClaim("company_id");
        trustedLogin.setIssuerUri(issuerUri);

        when(mcpServer.getEnvironment()).thenReturn(Environment.STAGING);
        when(mcpServer.getType()).thenReturn(PlatformType.EMBEDDED);
        when(mcpServer.isAuthenticationRequired()).thenReturn(true);
        when(mcpServerService.fetchMcpServer(SECRET_KEY)).thenReturn(Optional.of(mcpServer));
        when(trustedLoginService.fetchTrustedLogin(issuerUri, Environment.STAGING.ordinal()))
            .thenReturn(Optional.of(trustedLogin));

        trustedLoginAuthenticator = createTrustedLoginAuthenticator(PUBLIC_URL);
    }

    @AfterEach
    void afterEach() {
        testAuthorizationServer.close();
    }

    @Test
    void testAuthenticateTakesTheUserFromTheClaimAndTheEnvironmentFromTheServer() {
        EmbeddedMcpServerApiKeyAuthenticationToken authenticationToken = authenticate(claims(), null);

        assertThat(authenticationToken).isNotNull();
        assertThat(authenticationToken.getEnvironmentId()).isEqualTo(Environment.STAGING.ordinal());
        assertThat(authenticationToken.getExternalUserId()).isEqualTo("company-1");
        assertThat(authenticationToken.getMcpServerSecretKey()).isEqualTo(SECRET_KEY);
        assertThat(authenticationToken.getTenantId()).isEqualTo("tenant-a");
    }

    @Test
    void testAuthenticateLooksUpTheServerAndTheLoginInTheTenantOfTheAddress() {
        List<String> tenantIds = new ArrayList<>();

        when(mcpServerService.fetchMcpServer(SECRET_KEY)).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return Optional.of(mcpServer);
        });
        when(trustedLoginService.fetchTrustedLogin(anyString(), anyLong())).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return Optional.of(trustedLogin);
        });

        authenticate(claims(), null);

        assertThat(tenantIds).containsExactly("tenant-a", "tenant-a");
    }

    @Test
    void testAuthenticateChecksTheRequestedEnvironment() {
        assertThat(authenticate(claims(), Environment.STAGING)).isNotNull();

        assertThatExceptionOfType(BadCredentialsException.class)
            .isThrownBy(() -> authenticate(claims(), Environment.PRODUCTION));
    }

    @Test
    void testAuthenticateLeavesOtherTokensToTheSigningKeys() {
        assertThat(trustedLoginAuthenticator.authenticate("not-a-jwt", SECRET_KEY, null)).isNull();
        assertThat(authenticate(claims().issuer(null), null)).isNull();
        assertThat(authenticate(claims().issuer("https://other.example.test"), null)).isNull();

        assertThat(testAuthorizationServer.getRequestedPaths()).isEmpty();
    }

    @Test
    void testAuthenticateDoesNotLookUpLoginsForAnUnknownServer() {
        when(mcpServerService.fetchMcpServer(SECRET_KEY)).thenReturn(Optional.empty());

        assertThat(authenticate(claims(), null)).isNull();

        verify(trustedLoginService, never()).fetchTrustedLogin(anyString(), anyLong());
    }

    @Test
    void testAuthenticateIgnoresServersOfAnotherTypeAndServersWithoutAuthentication() {
        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);

        assertThat(authenticate(claims(), null)).isNull();

        when(mcpServer.getType()).thenReturn(PlatformType.EMBEDDED);
        when(mcpServer.isAuthenticationRequired()).thenReturn(false);

        assertThat(authenticate(claims(), null)).isNull();

        verify(trustedLoginService, never()).fetchTrustedLogin(anyString(), anyLong());
    }

    @Test
    void testAuthenticateRejectsAnotherAudience() {
        String otherSecretKey = String.valueOf(TenantKey.of("tenant-a"));

        assertRejected(claims().audience(List.of()));
        assertRejected(claims().audience(PUBLIC_URL));
        assertRejected(claims().audience(PUBLIC_URL + "/api/embedded/" + otherSecretKey + "/mcp"));
    }

    @Test
    void testAuthenticateRejectsEveryTokenWithoutAPublicUrl() {
        trustedLoginAuthenticator = createTrustedLoginAuthenticator(null);

        assertRejected(claims());
    }

    @Test
    void testAuthenticateAcceptsTheScopeAsATextOrAList() {
        assertThat(authenticate(claims().claim("scope", "openid mcp:embedded"), null)).isNotNull();
        assertThat(
            authenticate(claims().claim("scope", null)
                .claim("scp", List.of("mcp:embedded")), null)).isNotNull();
    }

    @Test
    void testAuthenticateRequiresTheScope() {
        assertThatExceptionOfType(InsufficientScopeException.class)
            .isThrownBy(() -> authenticate(claims().claim("scope", "openid mcp:embedded2"), null));
        assertThatExceptionOfType(InsufficientScopeException.class)
            .isThrownBy(() -> authenticate(claims().claim("scope", null), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", " company-1", "workflows", "012345678901234567890123456789012345678901234567890"
    })
    void testAuthenticateRejectsAnExternalUserIdThatCannotBeUsed(String externalUserId) {
        assertRejected(claims().claim("company_id", externalUserId));
    }

    @Test
    void testAuthenticateRejectsAMissingOrStructuredClaimInsteadOfUsingTheSubject() {
        assertRejected(claims().claim("company_id", null));
        assertRejected(claims().claim("company_id", List.of("company-1")));
    }

    @Test
    void testAuthenticateAcceptsANumericExternalUserId() {
        EmbeddedMcpServerApiKeyAuthenticationToken authenticationToken = authenticate(
            claims().claim("company_id", 42), null);

        assertThat(authenticationToken).isNotNull();
        assertThat(authenticationToken.getExternalUserId()).isEqualTo("42");
    }

    private void assertRejected(JWTClaimsSet.Builder claimsBuilder) {
        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(() -> authenticate(claimsBuilder, null));
    }

    private EmbeddedMcpServerApiKeyAuthenticationToken authenticate(
        JWTClaimsSet.Builder claimsBuilder, Environment requestedEnvironment) {

        return trustedLoginAuthenticator.authenticate(
            TestAuthorizationServer.sign(ecKey, JWSAlgorithm.ES256, claimsBuilder.build()), SECRET_KEY,
            requestedEnvironment);
    }

    private JWTClaimsSet.Builder claims() {
        Instant now = Instant.now();

        return new JWTClaimsSet.Builder()
            .audience(PUBLIC_URL + "/api/embedded/" + SECRET_KEY + "/mcp")
            .claim("company_id", "company-1")
            .claim("scope", "mcp:embedded")
            .expirationTime(Date.from(now.plus(Duration.ofMinutes(5))))
            .issuer(issuerUri)
            .subject("person-1");
    }

    private TrustedLoginAuthenticator createTrustedLoginAuthenticator(String publicUrl) {
        return new TrustedLoginAuthenticator(
            mcpServerService, publicUrl, new TrustedLoginJwtDecoder(Set.of("localhost")), trustedLoginService);
    }
}
