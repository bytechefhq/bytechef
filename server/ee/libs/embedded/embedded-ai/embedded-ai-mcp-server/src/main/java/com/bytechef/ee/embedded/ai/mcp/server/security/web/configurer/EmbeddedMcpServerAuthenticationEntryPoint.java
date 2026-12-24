/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.configurer;

import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.EmbeddedMcpProtectedResource;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.TrustedLoginAuthenticator;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.exception.InsufficientScopeException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/**
 * Answers a refused request. If a login is trusted for the MCP server, the answer tells the MCP client where to sign in
 * and which scope to ask for (RFC 6750 and RFC 9728).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedMcpServerAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Pattern SECRET_KEY_PATH_PATTERN = Pattern.compile("^/api/embedded/(.+)/mcp");

    private final EmbeddedMcpProtectedResource embeddedMcpProtectedResource;

    EmbeddedMcpServerAuthenticationEntryPoint(EmbeddedMcpProtectedResource embeddedMcpProtectedResource) {
        this.embeddedMcpProtectedResource = embeddedMcpProtectedResource;
    }

    @Override
    public void commence(
        HttpServletRequest request, HttpServletResponse response, AuthenticationException authenticationException) {

        boolean insufficientScope = authenticationException instanceof InsufficientScopeException;

        HttpStatus httpStatus = insufficientScope ? HttpStatus.FORBIDDEN : HttpStatus.UNAUTHORIZED;

        response.setStatus(httpStatus.value());

        fetchMetadataUrl(request).ifPresent(metadataUrl -> {
            String error = null;

            if (insufficientScope) {
                error = "insufficient_scope";
            } else if (request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
                error = "invalid_token";
            }

            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, createChallenge(metadataUrl, error));
        });
    }

    private static String createChallenge(String metadataUrl, @Nullable String error) {
        String errorParameter = error == null ? "" : "error=\"" + error + "\", ";

        return "Bearer " + errorParameter + "resource_metadata=\"" + metadataUrl + "\", scope=\"" +
            TrustedLoginAuthenticator.SCOPE + "\"";
    }

    private Optional<String> fetchMetadataUrl(HttpServletRequest request) {
        Matcher matcher = SECRET_KEY_PATH_PATTERN.matcher(request.getServletPath());

        if (!matcher.matches()) {
            return Optional.empty();
        }

        return embeddedMcpProtectedResource.fetchMetadataUrl(matcher.group(1));
    }
}
