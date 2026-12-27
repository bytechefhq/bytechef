/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.security.web.configurer;

import com.bytechef.ee.embedded.ai.mcp.server.security.web.authentication.EmbeddedMcpServerApiKeyAuthenticationProvider;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.authentication.EmbeddedMcpServerApiKeyAuthenticationToken;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.EmbeddedMcpProtectedResource;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.TrustedLoginAuthenticator;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.security.web.configurer.AbstractApiKeyHttpConfigurer;
import com.bytechef.platform.security.web.mcp.McpAnonymousAuthenticationToken;
import com.bytechef.platform.security.web.mcp.McpAuthenticationGuardFilter;
import java.util.List;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EmbeddedMcpServerSecurityConfigurer extends AbstractApiKeyHttpConfigurer {

    private static final String PATH_PATTERN = "^/api/embedded/.+/mcp";

    private final EmbeddedMcpServerAuthenticationEntryPoint embeddedMcpServerAuthenticationEntryPoint;

    public EmbeddedMcpServerSecurityConfigurer(
        ConnectedUserService connectedUserService, EmbeddedMcpProtectedResource embeddedMcpProtectedResource,
        EnvironmentService environmentService, McpServerService mcpServerService, SigningKeyService signingKeyService,
        TrustedLoginAuthenticator trustedLoginAuthenticator) {

        super(
            PATH_PATTERN,
            new EmbeddedMcpServerApiKeyAuthenticationConverter(
                environmentService, signingKeyService, trustedLoginAuthenticator),
            new EmbeddedMcpServerApiKeyAuthenticationProvider(connectedUserService, mcpServerService));

        this.embeddedMcpServerAuthenticationEntryPoint = new EmbeddedMcpServerAuthenticationEntryPoint(
            embeddedMcpProtectedResource);
    }

    @Override
    public void configure(HttpSecurity http) {
        super.configure(http);

        McpAuthenticationGuardFilter mcpAuthenticationGuardFilter = new McpAuthenticationGuardFilter(
            RegexRequestMatcher.regexMatcher(PATH_PATTERN),
            List.of(EmbeddedMcpServerApiKeyAuthenticationToken.class, McpAnonymousAuthenticationToken.class),
            embeddedMcpServerAuthenticationEntryPoint);

        http.addFilterBefore(mcpAuthenticationGuardFilter, AuthorizationFilter.class);
    }

    @Override
    protected AuthenticationEntryPoint getAuthenticationEntryPoint() {
        return embeddedMcpServerAuthenticationEntryPoint;
    }

    @Override
    protected void registerCsrfOverride(CsrfConfigurer<?> csrf) {
        csrf.ignoringRequestMatchers(RegexRequestMatcher.regexMatcher(PATH_PATTERN));
    }
}
