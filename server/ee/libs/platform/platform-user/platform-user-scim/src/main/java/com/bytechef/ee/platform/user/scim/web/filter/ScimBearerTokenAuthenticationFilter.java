/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.filter;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.scim.web.authentication.ScimClientAuthentication;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.ScimKeyUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Filter that authenticates SCIM 2.0 requests using Bearer token authentication. The Bearer token is a SCIM key, which
 * names its tenant. When the key belongs to an identity provider of that tenant, the tenant context is set for the
 * duration of the request.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ScimBearerTokenAuthenticationFilter extends OncePerRequestFilter {

    public static final String SCIM_PATH_PATTERN = "/api/scim/v2/**";

    private static final String BEARER_PREFIX = "Bearer ";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final RequestMatcher SCIM_REQUEST_MATCHER = PathPatternRequestMatcher.pathPattern(
        SCIM_PATH_PATTERN);

    private final IdentityProviderService identityProviderService;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public ScimBearerTokenAuthenticationFilter(
        IdentityProviderService identityProviderService, TenantService tenantService) {

        this.identityProviderService = identityProviderService;
        this.tenantService = tenantService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !SCIM_REQUEST_MATCHER.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        String authorizationHeader = request.getHeader("Authorization");

        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            sendUnauthorized(response, "Missing or invalid Authorization header");

            return;
        }

        String bearerToken = authorizationHeader.substring(BEARER_PREFIX.length())
            .trim();

        if (bearerToken.isEmpty()) {
            sendUnauthorized(response, "Empty Bearer token");

            return;
        }

        Optional<ScimClient> scimClientOptional = fetchScimClient(bearerToken);

        if (scimClientOptional.isEmpty()) {
            sendUnauthorized(response, "Invalid SCIM API key");

            return;
        }

        ScimClient scimClient = scimClientOptional.get();

        TenantContext.runWithTenantId(
            scimClient.tenantId(),
            () -> doFilterAsScimClient(request, response, filterChain, scimClient.scimClientAuthentication()));
    }

    private void doFilterAsScimClient(
        HttpServletRequest request, HttpServletResponse response, FilterChain filterChain,
        ScimClientAuthentication scimClientAuthentication)
        throws IOException, ServletException {

        SecurityContextHolderStrategy securityContextHolderStrategy = SecurityContextHolder.getContextHolderStrategy();

        SecurityContext previousSecurityContext = securityContextHolderStrategy.getContext();
        SecurityContext securityContext = securityContextHolderStrategy.createEmptyContext();

        securityContext.setAuthentication(scimClientAuthentication);

        securityContextHolderStrategy.setContext(securityContext);

        try {
            filterChain.doFilter(request, response);
        } finally {
            securityContextHolderStrategy.setContext(previousSecurityContext);
        }
    }

    private Optional<ScimClient> fetchScimClient(String scimKey) {
        return ScimKeyUtils.fetchTenantId(scimKey)
            .filter(tenantId -> tenantService.getTenantIds()
                .contains(tenantId))
            .flatMap(tenantId -> fetchScimClient(tenantId, scimKey));
    }

    private Optional<ScimClient> fetchScimClient(String tenantId, String scimKey) {
        Optional<IdentityProvider> identityProviderOptional = TenantContext.callWithTenantId(
            tenantId, () -> identityProviderService.fetchByScimKey(scimKey));

        return identityProviderOptional.map(
            identityProvider -> new ScimClient(tenantId, ScimClientAuthentication.of(identityProvider)));
    }

    @SuppressFBWarnings("XSS_SERVLET")
    private void sendUnauthorized(HttpServletResponse response, String detail) throws IOException {
        ObjectNode errorNode = OBJECT_MAPPER.createObjectNode();

        ArrayNode schemasNode = errorNode.putArray("schemas");

        schemasNode.add("urn:ietf:params:scim:api:messages:2.0:Error");

        errorNode.put("detail", detail);
        errorNode.put("status", "401");

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/scim+json");
        response.getWriter()
            .write(OBJECT_MAPPER.writeValueAsString(errorNode));
    }

    private record ScimClient(String tenantId, ScimClientAuthentication scimClientAuthentication) {
    }
}
