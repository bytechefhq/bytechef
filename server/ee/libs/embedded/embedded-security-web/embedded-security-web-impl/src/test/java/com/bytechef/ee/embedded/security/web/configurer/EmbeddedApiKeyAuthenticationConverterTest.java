/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.web.configurer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.service.JwtTokenService;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationToken;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.tenant.TenantContext;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.HttpServletRequest;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedApiKeyAuthenticationConverterTest {

    private static final String JWT_TENANT_ID = "jwt_tenant";

    private EmbeddedApiKeyAuthenticationConverter converter;
    private JwtTokenService jwtTokenService;
    private HttpServletRequest request;
    private SigningKeyService signingKeyService;

    @BeforeEach
    void setUp() {
        jwtTokenService = mock(JwtTokenService.class);
        signingKeyService = mock(SigningKeyService.class);

        converter = new EmbeddedApiKeyAuthenticationConverter(() -> List.of(Environment.values()), jwtTokenService,
            signingKeyService);
        request = mock(HttpServletRequest.class);
    }

    @NullSource
    @ParameterizedTest
    @ValueSource(strings = {
        "Bearer ", "Bearer    "
    })
    void testConvertWithMissingOrBlankBearerTokenReturnsNull(String authorizationHeader) {
        when(request.getHeader("Authorization")).thenReturn(authorizationHeader);

        Authentication result = converter.convert(request);

        assertThat(result).isNull();
    }

    @Test
    void testConvertWithNonJwtTokenAndInternalUrlIsRefused() {
        when(request.getHeader("Authorization")).thenReturn("Bearer invalid-token");
        when(request.getRequestURI()).thenReturn("/api/platform/internal/some-endpoint");

        assertThatThrownBy(() -> converter.convert(request))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithNonJwtTokenAndValidUriReturnsAuthentication() {
        String tenantId = "test-tenant";
        String tenantKey = EncodingUtils.base64EncodeToString(tenantId + ":randomData");
        String externalUserId = "user123";

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/" + externalUserId + "/endpoint");

        Authentication result = converter.convert(request);

        assertThat(result).isNotNull();
        assertThat(result).isInstanceOf(EmbeddedApiKeyAuthenticationToken.class);

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo(externalUserId);
        assertThat(token.getTenantId()).isEqualTo(tenantId);
        assertThat(token.getEnvironmentId()).isEqualTo(Environment.PRODUCTION.ordinal());
    }

    @Test
    void testConvertWithMalformedNonJwtTokenThrowsBadCredentialsException() {
        when(request.getHeader("Authorization")).thenReturn("Bearer not*base64");
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/user123/endpoint");

        assertThatThrownBy(() -> converter.convert(request))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Invalid API key")
            .hasCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testConvertWithUnknownEnvironmentHeaderThrowsBadCredentialsException() {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant:randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn("moon");
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/user123/endpoint");

        assertThatThrownBy(() -> converter.convert(request))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Invalid X-ENVIRONMENT header");
    }

    @Test
    void testConvertWithNonJwtTokenDecodesAnEncodedExternalUserId() {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant:randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/user%40example.com/tools");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) converter.convert(request);

        assertThat(token.getExternalUserId()).isEqualTo("user@example.com");
    }

    @Test
    void testConvertWithNonJwtTokenAcceptsAPathWithoutTrailingSegment() {
        assertThat(convertApiKeyRequest("/api/embedded/v1/alice")).isEqualTo("alice");
    }

    @Test
    void testConvertWithNonJwtTokenTakesTheFirstSegmentWhenExternalAppearsLater() {
        assertThat(convertApiKeyRequest("/api/embedded/v1/alice/automation/external/bob/integration-instances/1"))
            .isEqualTo("alice");
    }

    @Test
    void testConvertWithNonJwtTokenTakesTheFirstSegmentWhenALaterSegmentLooksLikeAVersion() {
        assertThat(convertApiKeyRequest("/api/embedded/v1/alice/v2/bob/tools")).isEqualTo("alice");
    }

    @Test
    void testConvertWithNonJwtTokenRespectsTheServletContextPath() {
        when(request.getContextPath()).thenReturn("/app");

        assertThat(convertApiKeyRequest("/app/api/embedded/v1/alice/tools")).isEqualTo("alice");
    }

    @Test
    void testConvertWithNonJwtTokenRefusesTheConnectedUserOnlyWebhookRoutes() {
        assertThatThrownBy(() -> convertApiKeyRequest("/api/embedded/v1/app-events"))
            .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> convertApiKeyRequest("/api/embedded/v1/workflows/workflow-uuid"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithNonJwtTokenRefusesAMalformedEncodedExternalUserId() {
        assertThatThrownBy(() -> convertApiKeyRequest("/api/embedded/v1/%zz/tools"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithNonJwtTokenAndDevelopmentEnvironmentReturnsAuthentication() {
        String tenantId = "test-tenant";
        String tenantKey = EncodingUtils.base64EncodeToString(tenantId + ":randomData");
        String externalUserId = "user456";

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn("DEVELOPMENT");
        when(request.getRequestURI()).thenReturn("/api/embedded/v2/" + externalUserId + "/workflow");

        Authentication result = converter.convert(request);

        assertThat(result).isNotNull();
        assertThat(result).isInstanceOf(EmbeddedApiKeyAuthenticationToken.class);

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo(externalUserId);
        assertThat(token.getTenantId()).isEqualTo(tenantId);
        assertThat(token.getEnvironmentId()).isEqualTo(Environment.DEVELOPMENT.ordinal());
    }

    @Test
    void testConvertWithNonJwtTokenAndStagingEnvironmentReturnsAuthentication() {
        String tenantId = "staging-tenant";
        String tenantKey = EncodingUtils.base64EncodeToString(tenantId + ":randomData");
        String externalUserId = "staging-user";

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn("staging");
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/" + externalUserId + "/connections");

        Authentication result = converter.convert(request);

        assertThat(result).isNotNull();
        assertThat(result).isInstanceOf(EmbeddedApiKeyAuthenticationToken.class);

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo(externalUserId);
        assertThat(token.getTenantId()).isEqualTo(tenantId);
        assertThat(token.getEnvironmentId()).isEqualTo(Environment.STAGING.ordinal());
    }

    @Test
    void testConvertWithJwtTokenReturnsAuthentication() throws NoSuchAlgorithmException {
        Authentication result = convertWithJwt("jwt-user", "/api/embedded/v1/me");

        assertThat(result).isNotNull();
        assertThat(result).isInstanceOf(EmbeddedApiKeyAuthenticationToken.class);

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("jwt-user");
        assertThat(token.getTenantId()).isEqualTo(JWT_TENANT_ID);
        assertThat(token.getEnvironmentId()).isEqualTo(Environment.PRODUCTION.ordinal());
    }

    @Test
    void testConvertWithJwtTokenRecordsSigningKeyUseInTheTokenTenant() throws NoSuchAlgorithmException {
        List<String> tenantIds = new ArrayList<>();

        doAnswer(invocation -> tenantIds.add(TenantContext.getCurrentTenantId()))
            .when(signingKeyService)
            .updateLastUsedDate(anyString(), anyLong());

        convertWithJwt("jwt-user", "/api/embedded/v1/me");

        verify(signingKeyService).updateLastUsedDate(
            EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"), Environment.PRODUCTION.ordinal());

        assertThat(tenantIds).containsExactly(JWT_TENANT_ID);
    }

    @Test
    void testConvertWithJwtTokenWithWrongSignatureDoesNotRecordSigningKeyUse() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();

        String jwtToken = Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"))
            .and()
            .subject("user-a")
            .signWith(keyPair.getPrivate())
            .compact();

        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenReturn(generateKeyPair().getPublic());

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "DEVELOPMENT"))
            .isInstanceOf(BadCredentialsException.class);

        verify(signingKeyService, never()).updateLastUsedDate(anyString(), anyLong());
    }

    @Test
    void testConvertWithJwtTokenOnAnotherExternalUserPathDoesNotRecordSigningKeyUse() {
        assertThatThrownBy(() -> convertWithJwt("user-a", "/api/embedded/v1/user-b/automation/workflows"))
            .isInstanceOf(BadCredentialsException.class);

        verify(signingKeyService, never()).updateLastUsedDate(anyString(), anyLong());
    }

    @Test
    void testConvertWithJwtTokenOnAnotherExternalUserPathThrowsBadCredentialsException() {
        assertThatThrownBy(() -> convertWithJwt("user-a", "/api/embedded/v1/user-b/automation/workflows"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithJwtTokenOnAnotherExternalUserBarePathThrowsBadCredentialsException() {
        assertThatThrownBy(() -> convertWithJwt("user-a", "/api/embedded/v1/user-b"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithJwtTokenWithoutSubjectOnExternalUserPathThrowsBadCredentialsException() {
        assertThatThrownBy(() -> convertWithJwt(null, "/api/embedded/v1/user-b/automation/workflows"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithJwtTokenOnOwnExternalUserPathReturnsAuthentication() throws NoSuchAlgorithmException {
        Authentication result = convertWithJwt(
            "user-a", "/api/embedded/v1/user-a/automation/workflow-templates/uuid-1/provision");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user-a");
    }

    @Test
    void testConvertWithJwtTokenOnOwnPercentEncodedExternalUserPathReturnsAuthentication()
        throws NoSuchAlgorithmException {

        Authentication result = convertWithJwt(
            "user@example.com", "/api/embedded/v1/user%40example.com/automation/workflows");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user@example.com");
    }

    @Test
    void testConvertWithJwtTokenOnAnotherPercentEncodedExternalUserPathThrowsBadCredentialsException() {
        assertThatThrownBy(() -> convertWithJwt("user-a", "/api/embedded/v1/user%2Db/automation/workflows"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "app-events", "automation", "components", "connections", "external", "integration-instances", "integrations",
        "me", "unified", "workflows"
    })
    void testConvertWithJwtTokenOnReservedFrontendPathReturnsAuthentication(String reservedSegment)
        throws NoSuchAlgorithmException {

        Authentication result = convertWithJwt("user-a", "/api/embedded/v1/" + reservedSegment + "/probe");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user-a");
    }

    @Test
    void testConvertWithJwtTokenOnInternalPathReturnsAuthentication() throws NoSuchAlgorithmException {
        Authentication result = convertWithJwt("user-a", "/api/embedded/internal/connected-users/7/connections");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user-a");
    }

    @Test
    void testConvertWithServerMintedJwtTokenForAnotherEnvironmentThrowsBadCredentialsException()
        throws NoSuchAlgorithmException {

        String jwtToken = createServerMintedJwt("user-a", Environment.DEVELOPMENT.ordinal());

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "PRODUCTION"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithServerMintedJwtTokenForTheRequestEnvironmentReturnsAuthentication()
        throws NoSuchAlgorithmException {

        String jwtToken = createServerMintedJwt("user-a", Environment.STAGING.ordinal());

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) convertWithJwt(
            jwtToken, "/api/embedded/v1/connections", "STAGING");

        assertThat(token.getExternalUserId()).isEqualTo("user-a");
        assertThat(token.getEnvironmentId()).isEqualTo(Environment.STAGING.ordinal());
    }

    @Test
    void testConvertWithJwtTokenWithNonNumericEnvironmentClaimThrowsBadCredentialsException()
        throws NoSuchAlgorithmException {

        String jwtToken = createServerMintedJwt("user-a", "PRODUCTION");

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "PRODUCTION"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithJwtTokenWithoutEnvironmentClaimUsesTheRequestEnvironment() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();

        String jwtToken = Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"))
            .and()
            .subject("user-a")
            .signWith(keyPair.getPrivate())
            .compact();

        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenReturn(keyPair.getPublic());

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) convertWithJwt(
            jwtToken, "/api/embedded/v1/connections", "DEVELOPMENT");

        assertThat(token.getEnvironmentId()).isEqualTo(Environment.DEVELOPMENT.ordinal());
    }

    @Test
    void testConvertWithJwtTokenWithoutConnectionDialogAllowedClaimAllowsTheConnectionDialog()
        throws NoSuchAlgorithmException {

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) convertWithJwt(
            "user-a", "/api/embedded/v1/connections");

        assertThat(token.connectionDialogAllowed()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testConvertWithJwtTokenWithConnectionDialogAllowedClaimCarriesTheClaim(boolean connectionDialogAllowed)
        throws NoSuchAlgorithmException {

        String jwtToken = createJwtWithConnectionDialogAllowedClaim(connectionDialogAllowed);

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) convertWithJwt(
            jwtToken, "/api/embedded/v1/connections", "PRODUCTION");

        assertThat(token.connectionDialogAllowed()).isEqualTo(connectionDialogAllowed);
    }

    @Test
    void testConvertWithJwtTokenWithNonBooleanConnectionDialogAllowedClaimThrowsBadCredentialsException()
        throws NoSuchAlgorithmException {

        String jwtToken = createJwtWithConnectionDialogAllowedClaim("false");

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "PRODUCTION"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithAConnectLinkTokenCarriesItsMcpServer() throws NoSuchAlgorithmException {
        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) convertWithJwt(
            createJwtWithMcpServerIdClaim(true, 7), "/api/embedded/v1/integrations/1/instances", "PRODUCTION");

        assertThat(token.mcpServerId()).isEqualTo(7L);
    }

    @Test
    void testConvertIgnoresTheMcpServerOfATokenSignedWithASigningKey() throws NoSuchAlgorithmException {
        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) convertWithJwt(
            createJwtWithMcpServerIdClaim(false, 7), "/api/embedded/v1/integrations/1/instances", "PRODUCTION");

        assertThat(token.mcpServerId()).isNull();
    }

    @Test
    void testConvertWithNonJwtTokenAllowsTheConnectionDialog() {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant:randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/user123/connections");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) converter.convert(request);

        assertThat(token.connectionDialogAllowed()).isTrue();
    }

    @Test
    void testConvertWithJwtTokenWithWrongSignatureThrowsBadCredentialsException() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();

        String jwtToken = Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"))
            .and()
            .subject("user-a")
            .signWith(keyPair.getPrivate())
            .compact();

        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenReturn(generateKeyPair().getPublic());

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "DEVELOPMENT"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithJwtTokenWithUnknownKeyIdThrowsBadCredentialsException() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();

        String jwtToken = Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":unknown"))
            .and()
            .subject("user-a")
            .signWith(keyPair.getPrivate())
            .compact();

        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenThrow(
            new IllegalArgumentException("Signing key not found for keyId: unknown"));

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "DEVELOPMENT"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithJwtTokenWhenSigningKeyLookupFailsRethrowsTheError() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();

        String jwtToken = Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"))
            .and()
            .subject("user-a")
            .signWith(keyPair.getPrivate())
            .compact();

        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenThrow(
            new IllegalStateException("Database unavailable"));

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "DEVELOPMENT"))
            .isNotInstanceOf(BadCredentialsException.class)
            .hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void testConvertWithExpiredJwtTokenThrowsBadCredentialsException() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();

        String jwtToken = Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"))
            .and()
            .subject("user-a")
            .expiration(new Date(System.currentTimeMillis() - 60_000))
            .signWith(keyPair.getPrivate())
            .compact();

        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenReturn(keyPair.getPublic());

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "DEVELOPMENT"))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithJwtTokenWithoutKeyIdThrowsBadCredentialsException() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();

        String jwtToken = Jwts.builder()
            .subject("user-a")
            .signWith(keyPair.getPrivate())
            .compact();

        assertThatThrownBy(() -> convertWithJwt(jwtToken, "/api/embedded/v1/connections", "DEVELOPMENT"))
            .isInstanceOf(BadCredentialsException.class);

        verifyNoInteractions(jwtTokenService, signingKeyService);
    }

    @Test
    void testJwtTokenPatternMatchesValidJwt() {
        String validJwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyMTIzIn0.signature";

        assertThat(EmbeddedApiKeyAuthenticationConverter.JWT_TOKEN_PATTERN.matcher(validJwt)
            .find()).isTrue();
    }

    @Test
    void testJwtTokenPatternDoesNotMatchPlainToken() {
        String plainToken = "not-a-jwt-token";

        assertThat(EmbeddedApiKeyAuthenticationConverter.JWT_TOKEN_PATTERN.matcher(plainToken)
            .find()).isFalse();
    }

    @Test
    void testExternalUserIdPatternMatchesValidUri() {
        String validUri = "/api/embedded/v1/user123/endpoint";

        assertThat(EmbeddedApiKeyAuthenticationConverter.EXTERNAL_USER_ID_PATTERN.matcher(validUri)
            .matches())
                .isTrue();
    }

    @Test
    void testExternalUserIdPatternDoesNotMatchInvalidUri() {
        String invalidUri = "/api/platform/internal/some-endpoint";

        assertThat(EmbeddedApiKeyAuthenticationConverter.EXTERNAL_USER_ID_PATTERN.matcher(invalidUri)
            .matches())
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "app-events", "automation", "components", "connections", "external", "integration-instances", "integrations",
        "me", "unified", "workflows"
    })
    void testConvertWithNonJwtTokenAndReservedSegmentThrowsBadCredentialsException(String reservedSegment) {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant" + ":randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/" + reservedSegment + "/probe");

        assertThatThrownBy(() -> converter.convert(request))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithRetiredExternalPrefixRouteThrowsBadCredentialsException() {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant" + ":randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI())
            .thenReturn("/api/embedded/v1/external/user123/integration-instances/1/mcp-tools/2/enable");

        assertThatThrownBy(() -> converter.convert(request))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithNonJwtTokenAndMeFrontendRouteThrowsBadCredentialsException() {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant" + ":randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/me");

        assertThatThrownBy(() -> converter.convert(request))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void testConvertWithNonJwtTokenAndRealExternalUserIdPathIsUnchanged() {
        String tenantId = "test-tenant";
        String tenantKey = EncodingUtils.base64EncodeToString(tenantId + ":randomData");
        String externalUserId = "real-external-user-42";

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/" + externalUserId + "/automation/projects");

        Authentication result = converter.convert(request);

        assertThat(result).isNotNull();

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo(externalUserId);
        assertThat(token.getTenantId()).isEqualTo(tenantId);
    }

    @Test
    void testConvertWithNonJwtTokenAndBareExternalUserPathReturnsAuthentication() {
        Authentication result = convertWithApiKey("/api/embedded/v1/user-1");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user-1");
        assertThat(token.getTenantId()).isEqualTo("test-tenant");
    }

    @Test
    void testConvertWithNonJwtTokenAndExternalUserSubPathReturnsAuthentication() {
        Authentication result = convertWithApiKey("/api/embedded/v1/user-1/integrations");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user-1");
    }

    @Test
    void testConvertWithNonJwtTokenAndContextPathBareExternalUserPathReturnsAuthentication() {
        when(request.getContextPath()).thenReturn("/context");

        Authentication result = convertWithApiKey("/context/api/embedded/v1/user-1");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user-1");
    }

    @Test
    void testConvertWithNonJwtTokenAndPercentEncodedExternalUserPathReturnsDecodedExternalUserId() {
        Authentication result = convertWithApiKey("/api/embedded/v1/user%40example.com");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user@example.com");
    }

    @Test
    void testConvertWithNonJwtTokenAndNestedVersionSegmentUsesTheFirstPathSegment() {
        Authentication result = convertWithApiKey("/api/embedded/v1/user-1/automation/workflows/v2/other-user/x");

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) result;

        assertThat(token.getExternalUserId()).isEqualTo("user-1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "app-events", "automation", "components", "connections", "external", "integration-instances", "integrations",
        "me", "unified", "workflows"
    })
    void testConvertWithNonJwtTokenAndBareReservedSegmentThrowsBadCredentialsException(String reservedSegment) {
        assertThatThrownBy(() -> convertWithApiKey("/api/embedded/v1/" + reservedSegment))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Non-JWT tokens are not accepted on this endpoint");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/embedded/v1/%69ntegrations", "/api/embedded/v1/%69ntegrations/1", "/api/embedded/v1/%6De"
    })
    void testConvertWithNonJwtTokenAndPercentEncodedReservedSegmentThrowsBadCredentialsException(String requestUri) {
        assertThatThrownBy(() -> convertWithApiKey(requestUri))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Non-JWT tokens are not accepted on this endpoint");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/embedded/v1", "/api/embedded/v1/", "/api/platform/internal/workflows/v1/user-1/x",
        "/api/embedded/internal/v1/user-1/connections"
    })
    void testConvertWithNonJwtTokenAndNonExternalUserPathThrowsBadCredentialsException(String requestUri) {
        assertThatThrownBy(() -> convertWithApiKey(requestUri))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("externalUserId parameter is required");
    }

    @Test
    void testFrontendPathNeverReachesProviderSoNoConnectedUserIsCreated() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        ConnectedUserService connectedUserService = mock(ConnectedUserService.class);
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant" + ":randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/embedded/v1/automation/projects");

        assertThatThrownBy(() -> converter.convert(request))
            .isInstanceOf(BadCredentialsException.class);

        verifyNoInteractions(connectedUserService);
        verifyNoInteractions(apiKeyService);
    }

    private Authentication convertWithApiKey(String requestUri) {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant" + ":randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn(requestUri);

        return converter.convert(request);
    }

    private Authentication convertWithJwt(String jwtToken, String requestUri, String environment) {
        when(request.getHeader("Authorization")).thenReturn("Bearer " + jwtToken);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(environment);
        when(request.getRequestURI()).thenReturn(requestUri);

        return converter.convert(request);
    }

    private String createServerMintedJwt(String subject, Object environmentIdClaim) throws NoSuchAlgorithmException {
        String keyId = EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":server");

        KeyPair keyPair = generateKeyPair();

        when(jwtTokenService.getPublicKey(keyId)).thenReturn(keyPair.getPublic());

        return Jwts.builder()
            .header()
            .keyId(keyId)
            .and()
            .subject(subject)
            .claim(JwtTokenService.ENVIRONMENT_ID_CLAIM, environmentIdClaim)
            .claim("integrationId", 1L)
            .signWith(keyPair.getPrivate())
            .compact();
    }

    private String createJwtWithConnectionDialogAllowedClaim(Object connectionDialogAllowedClaim)
        throws NoSuchAlgorithmException {

        KeyPair keyPair = generateKeyPair();

        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenReturn(keyPair.getPublic());

        return Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"))
            .and()
            .subject("user-a")
            .claim(JwtTokenService.CONNECTION_DIALOG_ALLOWED_CLAIM, connectionDialogAllowedClaim)
            .signWith(keyPair.getPrivate())
            .compact();
    }

    private String createJwtWithMcpServerIdClaim(boolean connectLink, long mcpServerId)
        throws NoSuchAlgorithmException {

        KeyPair keyPair = generateKeyPair();

        if (connectLink) {
            when(jwtTokenService.getPublicKey(anyString())).thenReturn(keyPair.getPublic());
        } else {
            when(signingKeyService.getPublicKey(anyString(), anyLong())).thenReturn(keyPair.getPublic());
        }

        return Jwts.builder()
            .header()
            .keyId(EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId"))
            .and()
            .subject("user-a")
            .claim(JwtTokenService.MCP_SERVER_ID_CLAIM, mcpServerId)
            .signWith(keyPair.getPrivate())
            .compact();
    }

    private static KeyPair generateKeyPair() throws NoSuchAlgorithmException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

        keyPairGenerator.initialize(2048);

        return keyPairGenerator.generateKeyPair();
    }

    private Authentication convertWithJwt(String subject, String requestUri) throws NoSuchAlgorithmException {
        String keyId = EncodingUtils.base64EncodeToString(JWT_TENANT_ID + ":keyId");

        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

        keyPairGenerator.initialize(2048);

        KeyPair keyPair = keyPairGenerator.generateKeyPair();

        JwtBuilder jwtBuilder = Jwts.builder()
            .header()
            .keyId(keyId)
            .and()
            .id("token-id");

        if (subject != null) {
            jwtBuilder = jwtBuilder.subject(subject);
        }

        String jwtToken = jwtBuilder.signWith(keyPair.getPrivate())
            .compact();

        when(request.getHeader("Authorization")).thenReturn("Bearer " + jwtToken);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn("PRODUCTION");
        when(request.getRequestURI()).thenReturn(requestUri);
        when(signingKeyService.getPublicKey(anyString(), anyLong())).thenReturn(keyPair.getPublic());

        return converter.convert(request);
    }

    private String convertApiKeyRequest(String requestURI) {
        String tenantKey = EncodingUtils.base64EncodeToString("test-tenant:randomData");

        when(request.getHeader("Authorization")).thenReturn("Bearer " + tenantKey);
        when(request.getHeader("X-ENVIRONMENT")).thenReturn(null);
        when(request.getRequestURI()).thenReturn(requestURI);

        EmbeddedApiKeyAuthenticationToken token = (EmbeddedApiKeyAuthenticationToken) converter.convert(request);

        return token.getExternalUserId();
    }
}
