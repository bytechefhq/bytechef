/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.security.web.config;

import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpServerSecretVerifier;
import com.bytechef.ai.mcp.server.spi.McpApiKeyWorkspaceResolver;
import com.bytechef.ee.automation.app.mcp.server.security.web.authentication.AppMcpEndpoint;
import com.bytechef.ee.automation.app.mcp.server.security.web.configurer.AppMcpServerSecurityConfigurer;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.mcp.McpEndpoint;
import com.bytechef.platform.security.web.mcp.McpServerSecretVerifier;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class AppMcpServerSecurityConfigurerContributor implements SecurityConfigurerContributor {

    private final ApiKeyService apiKeyService;
    private final AuthorityService authorityService;
    private final EnvironmentService environmentService;
    private final McpApiKeyWorkspaceResolver mcpApiKeyWorkspaceResolver;
    private final PropertyService propertyService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AppMcpServerSecurityConfigurerContributor(
        ApiKeyService apiKeyService, AuthorityService authorityService, EnvironmentService environmentService,
        McpApiKeyWorkspaceResolver mcpApiKeyWorkspaceResolver, PropertyService propertyService,
        UserService userService) {

        this.apiKeyService = apiKeyService;
        this.authorityService = authorityService;
        this.environmentService = environmentService;
        this.mcpApiKeyWorkspaceResolver = mcpApiKeyWorkspaceResolver;
        this.propertyService = propertyService;
        this.userService = userService;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>> T getSecurityConfigurerAdapter() {
        return (T) new AppMcpServerSecurityConfigurer(
            apiKeyService, authorityService, environmentService, mcpApiKeyWorkspaceResolver, propertyService,
            userService);
    }

    @Bean
    McpEndpoint appMcpEndpoint() {
        return new AppMcpEndpoint();
    }

    @Bean
    McpServerSecretVerifier appMcpServerSecretVerifier() {
        return new ManagementMcpServerSecretVerifier(
            propertyService, AppMcpEndpoint.CANONICAL_PATH, AppMcpEndpoint.SECRET_KEY_PATH_PATTERN);
    }
}
