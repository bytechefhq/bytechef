/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2;

import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.service.TrustedLoginService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantKey;
import com.fasterxml.jackson.annotation.JsonProperty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * Tells an MCP client where the users of an embedded MCP server sign in (RFC 9728).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EmbeddedMcpProtectedResource {

    private final McpServerService mcpServerService;
    private final @Nullable String publicUrl;
    private final TrustedLoginService trustedLoginService;

    @SuppressFBWarnings("EI")
    public EmbeddedMcpProtectedResource(
        McpServerService mcpServerService, @Nullable String publicUrl, TrustedLoginService trustedLoginService) {

        this.mcpServerService = mcpServerService;
        this.publicUrl = publicUrl;
        this.trustedLoginService = trustedLoginService;
    }

    /**
     * @return empty if there is no such server, if it needs no authentication, or if no login is trusted in its
     *         environment
     */
    public Optional<Metadata> fetchMetadata(String mcpServerSecretKey) {
        if (StringUtils.isBlank(publicUrl)) {
            return Optional.empty();
        }

        List<String> issuerUris = getIssuerUris(mcpServerSecretKey);

        if (issuerUris.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(
            new Metadata(
                EmbeddedMcpServerUrls.getUrl(publicUrl, mcpServerSecretKey), issuerUris,
                List.of(TrustedLoginAuthenticator.SCOPE), List.of("header")));
    }

    /**
     * @return the address of {@link #fetchMetadata the metadata}, empty when there is none
     */
    public Optional<String> fetchMetadataUrl(String mcpServerSecretKey) {
        return fetchMetadata(mcpServerSecretKey)
            .map(metadata -> EmbeddedMcpServerUrls.getProtectedResourceMetadataUrl(publicUrl, mcpServerSecretKey));
    }

    private List<String> getIssuerUris(String mcpServerSecretKey) {
        TenantKey tenantKey;

        try {
            tenantKey = TenantKey.parse(mcpServerSecretKey);
        } catch (RuntimeException runtimeException) {
            return List.of();
        }

        return TenantContext.callWithTenantId(
            tenantKey.getTenantId(),
            () -> mcpServerService.fetchMcpServer(mcpServerSecretKey)
                .filter(mcpServer -> mcpServer.getType() == PlatformType.EMBEDDED)
                .filter(McpServer::isAuthenticationRequired)
                .map(this::getIssuerUris)
                .orElse(List.of()));
    }

    private List<String> getIssuerUris(McpServer mcpServer) {
        Environment environment = mcpServer.getEnvironment();

        List<TrustedLogin> trustedLogins = trustedLoginService.getTrustedLogins(environment.ordinal());

        return trustedLogins.stream()
            .map(TrustedLogin::getIssuerUri)
            .toList();
    }

    @SuppressFBWarnings("EI")
    public record Metadata(
        @JsonProperty("resource") String resource,
        @JsonProperty("authorization_servers") List<String> authorizationServers,
        @JsonProperty("scopes_supported") List<String> scopesSupported,
        @JsonProperty("bearer_methods_supported") List<String> bearerMethodsSupported) {
    }
}
