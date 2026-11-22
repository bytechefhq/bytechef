/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.ai.mcp.server.security.web.config;

import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpEndpoint;
import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpServerSecretVerifier;
import com.bytechef.ai.mcp.server.security.web.configurer.ManagementMcpServerSecurityConfigurer;
import com.bytechef.ai.mcp.server.spi.McpApiKeyWorkspaceResolver;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.mcp.McpEndpoint;
import com.bytechef.platform.security.web.mcp.McpServerSecretVerifier;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

/**
 * @author Ivica Cardic
 */
@Configuration
public class ManagementMcpServerApiKeySecurityConfigurerContributor implements SecurityConfigurerContributor {

    private final ApiKeyService apiKeyService;
    private final AuthorityService authorityService;
    private final EnvironmentService environmentService;
    private final PropertyService propertyService;
    private final McpApiKeyWorkspaceResolver mcpApiKeyWorkspaceResolver;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ManagementMcpServerApiKeySecurityConfigurerContributor(
        ApiKeyService apiKeyService, AuthorityService authorityService, EnvironmentService environmentService,
        PropertyService propertyService, UserService userService,
        McpApiKeyWorkspaceResolver mcpApiKeyWorkspaceResolver) {

        this.apiKeyService = apiKeyService;
        this.authorityService = authorityService;
        this.environmentService = environmentService;
        this.propertyService = propertyService;
        this.mcpApiKeyWorkspaceResolver = mcpApiKeyWorkspaceResolver;
        this.userService = userService;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>> T getSecurityConfigurerAdapter() {
        return (T) new ManagementMcpServerSecurityConfigurer(
            apiKeyService, authorityService, environmentService, propertyService, userService,
            mcpApiKeyWorkspaceResolver);
    }

    @Bean
    McpEndpoint managementMcpEndpoint() {
        return new ManagementMcpEndpoint();
    }

    @Bean
    McpServerSecretVerifier managementMcpServerSecretVerifier() {
        return new ManagementMcpServerSecretVerifier(propertyService);
    }
}
