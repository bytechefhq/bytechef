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

package com.bytechef.platform.security.web.config;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Oauth2;
import com.bytechef.config.ApplicationProperties.Oauth2.ResourceServer;
import com.bytechef.platform.security.web.mcp.McpAuthenticationEntryPoint;
import com.bytechef.platform.security.web.mcp.McpAuthenticationRequiredResolver;
import com.bytechef.platform.security.web.mcp.McpEndpoint;
import com.bytechef.platform.security.web.mcp.oauth2.McpAuthenticationRequiredPredicate;
import com.bytechef.platform.security.web.mcp.oauth2.McpDiscoveryAuthenticationFilter;
import com.bytechef.platform.security.web.mcp.oauth2.McpEndpointRequestMatcher;
import com.bytechef.platform.security.web.mcp.oauth2.McpTenantProtectedResourceMetadataAuthenticationEntryPoint;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

/**
 * @author Ivica Cardic
 */
@Configuration
public class McpDiscoverySecurityConfigurerContributor implements SecurityConfigurerContributor {

    private final ObjectProvider<McpAuthenticationRequiredResolver> mcpAuthenticationRequiredResolverProvider;
    private final ObjectProvider<McpEndpoint> mcpEndpointProvider;
    private final ResourceServer resourceServer;
    private final @Nullable String publicUrl;

    @SuppressFBWarnings("EI2")
    public McpDiscoverySecurityConfigurerContributor(
        ObjectProvider<McpAuthenticationRequiredResolver> mcpAuthenticationRequiredResolverProvider,
        ObjectProvider<McpEndpoint> mcpEndpointProvider, ApplicationProperties applicationProperties) {

        this.mcpAuthenticationRequiredResolverProvider = mcpAuthenticationRequiredResolverProvider;
        this.mcpEndpointProvider = mcpEndpointProvider;
        this.publicUrl = applicationProperties.getPublicUrl();

        Oauth2 oauth2 = applicationProperties.getOauth2();

        this.resourceServer = oauth2.getResourceServer();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>> T getSecurityConfigurerAdapter() {
        List<McpEndpoint> mcpEndpoints = mcpEndpointProvider.orderedStream()
            .toList();

        if (mcpEndpoints.isEmpty() || resourceServer.getIssuers()
            .isEmpty()) {

            return (T) new DisabledMcpOAuth2ResourceServerConfigurer();
        }

        McpEndpointRequestMatcher mcpEndpointRequestMatcher = new McpEndpointRequestMatcher(mcpEndpoints);

        McpAuthenticationEntryPoint mcpAuthenticationEntryPoint =
            new McpTenantProtectedResourceMetadataAuthenticationEntryPoint(mcpEndpointRequestMatcher, publicUrl);

        McpAuthenticationRequiredPredicate mcpAuthenticationRequiredPredicate = new McpAuthenticationRequiredPredicate(
            mcpAuthenticationRequiredResolverProvider.orderedStream()
                .toList());

        McpDiscoveryAuthenticationFilter mcpDiscoveryAuthenticationFilter = new McpDiscoveryAuthenticationFilter(
            mcpEndpointRequestMatcher, mcpAuthenticationEntryPoint,
            mcpAuthenticationRequiredPredicate);

        return (T) new McpDiscoverySecurityConfigurer(mcpDiscoveryAuthenticationFilter, mcpAuthenticationEntryPoint);
    }
}
