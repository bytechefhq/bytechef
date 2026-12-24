/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import com.bytechef.ee.embedded.ai.mcp.server.security.web.authentication.EmbeddedMcpServerApiKeyAuthenticationToken;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception.InsufficientScopeException;
import com.bytechef.ee.embedded.connected.user.constant.ConnectedUserConstants;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.service.TrustedLoginService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantKey;
import com.nimbusds.jwt.JWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.JWTParser;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.text.ParseException;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Accepts access tokens of the logins an account trusts on its embedded MCP servers.
 *
 * <p>
 * The MCP server in the address decides everything the token can't be trusted for: the tenant, the environment and with
 * it which logins count. The issuer of the token then decides who checks it. A token of a trusted login is accepted or
 * refused here and never tried against the signing keys; every other token is left to them.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TrustedLoginAuthenticator {

    public static final String SCOPE = "mcp:embedded";

    private final McpServerService mcpServerService;
    private final @Nullable String publicUrl;
    private final TrustedLoginJwtDecoder trustedLoginJwtDecoder;
    private final TrustedLoginService trustedLoginService;

    @SuppressFBWarnings("EI")
    public TrustedLoginAuthenticator(
        McpServerService mcpServerService, @Nullable String publicUrl, TrustedLoginJwtDecoder trustedLoginJwtDecoder,
        TrustedLoginService trustedLoginService) {

        this.mcpServerService = mcpServerService;
        this.publicUrl = publicUrl;
        this.trustedLoginJwtDecoder = trustedLoginJwtDecoder;
        this.trustedLoginService = trustedLoginService;
    }

    /**
     * @param requestedEnvironment the environment the request names, or {@code null} if it names none
     * @return {@code null} if the token is not from a login trusted for this MCP server
     */
    public @Nullable EmbeddedMcpServerApiKeyAuthenticationToken authenticate(
        String authToken, String mcpServerSecretKey, @Nullable Environment requestedEnvironment) {

        String issuerUri = getIssuerUri(authToken);

        if (issuerUri == null) {
            return null;
        }

        String tenantId = getTenantId(mcpServerSecretKey);

        if (tenantId == null) {
            return null;
        }

        TrustedLogin trustedLogin = TenantContext.callWithTenantId(
            tenantId, () -> fetchTrustedLogin(mcpServerSecretKey, issuerUri).orElse(null));

        if (trustedLogin == null) {
            return null;
        }

        Environment environment = trustedLogin.getEnvironment();

        if (requestedEnvironment != null && requestedEnvironment != environment) {
            throw new BadCredentialsException("X-ENVIRONMENT does not match the MCP server environment");
        }

        Jwt jwt = decode(authToken, issuerUri);

        checkAudience(jwt, mcpServerSecretKey);
        checkScope(jwt);

        return new EmbeddedMcpServerApiKeyAuthenticationToken(
            environment.ordinal(), requestedEnvironment != null,
            getExternalUserId(jwt, trustedLogin.getExternalUserIdClaim()), tenantId, mcpServerSecretKey);
    }

    private void checkAudience(Jwt jwt, String mcpServerSecretKey) {
        if (StringUtils.isBlank(publicUrl)) {
            throw new BadCredentialsException("Tokens of a trusted login need bytechef.public-url to be set");
        }

        List<String> audiences = jwt.getAudience();

        if (audiences == null || !audiences.contains(EmbeddedMcpServerUrls.getUrl(publicUrl, mcpServerSecretKey))) {
            throw new BadCredentialsException("The token was not issued for this MCP server");
        }
    }

    private static void checkScope(Jwt jwt) {
        Object scope = jwt.getClaim("scope");

        if (scope == null) {
            scope = jwt.getClaim("scp");
        }

        boolean granted = switch (scope) {
            case String text -> Arrays.asList(text.split(" "))
                .contains(SCOPE);
            case Collection<?> scopes -> scopes.contains(SCOPE);
            case null, default -> false;
        };

        if (!granted) {
            throw new InsufficientScopeException("The token lacks the " + SCOPE + " scope");
        }
    }

    private Jwt decode(String authToken, String issuerUri) {
        try {
            return trustedLoginJwtDecoder.decode(authToken, issuerUri);
        } catch (BadJwtException badJwtException) {
            throw new BadCredentialsException("Invalid token of a trusted login", badJwtException);
        }
    }

    private Optional<TrustedLogin> fetchTrustedLogin(String mcpServerSecretKey, String issuerUri) {
        Optional<McpServer> mcpServerOptional = mcpServerService.fetchMcpServer(mcpServerSecretKey);

        return mcpServerOptional
            .filter(mcpServer -> mcpServer.getType() == PlatformType.EMBEDDED)
            .filter(McpServer::isAuthenticationRequired)
            .flatMap(mcpServer -> {
                Environment environment = mcpServer.getEnvironment();

                return trustedLoginService.fetchTrustedLogin(issuerUri, environment.ordinal());
            });
    }

    private static String getExternalUserId(Jwt jwt, String externalUserIdClaim) {
        Object value = jwt.getClaim(externalUserIdClaim);

        if (!(value instanceof String) && !(value instanceof Integer) && !(value instanceof Long)) {
            throw new BadCredentialsException("The token has no usable " + externalUserIdClaim + " claim");
        }

        String externalUserId = String.valueOf(value);

        if (externalUserId.isBlank() || !externalUserId.equals(externalUserId.strip()) ||
            externalUserId.length() > ConnectedUserConstants.MAX_EXTERNAL_ID_LENGTH ||
            ConnectedUserConstants.FRONTEND_RESERVED_PATH_SEGMENTS.contains(externalUserId)) {

            throw new BadCredentialsException(
                "The " + externalUserIdClaim + " claim can't be used as an external user id");
        }

        return externalUserId;
    }

    private static @Nullable String getIssuerUri(String authToken) {
        try {
            JWT jwt = JWTParser.parse(authToken);

            JWTClaimsSet jwtClaimsSet = jwt.getJWTClaimsSet();

            return jwtClaimsSet == null ? null : jwtClaimsSet.getIssuer();
        } catch (ParseException parseException) {
            return null;
        }
    }

    private static @Nullable String getTenantId(String mcpServerSecretKey) {
        try {
            TenantKey tenantKey = TenantKey.parse(mcpServerSecretKey);

            return tenantKey.getTenantId();
        } catch (RuntimeException runtimeException) {
            return null;
        }
    }
}
