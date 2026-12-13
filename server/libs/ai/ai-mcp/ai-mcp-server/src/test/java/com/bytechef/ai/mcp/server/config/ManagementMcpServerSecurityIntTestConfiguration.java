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

package com.bytechef.ai.mcp.server.config;

import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.security.web.TestMcpApiKeyWorkspaceResolver;
import com.bytechef.ai.mcp.server.security.web.configurer.ManagementMcpServerSecurityConfigurer;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.mcp.server.FilterableMcpAsyncServer;
import com.bytechef.platform.mcp.server.FilterableMcpServerBuilder;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.platform.security")
@EnableAutoConfiguration
@EnableConfigurationProperties(ApplicationProperties.class)
@EnableWebSecurity
@Import(LiquibaseConfiguration.class)
@Configuration
public class ManagementMcpServerSecurityIntTestConfiguration {

    public static final String SEEDED_TOOL_NAME = "seededTool";

    private static final String CANONICAL_MCP_ENDPOINT = "/api/management/mcp";
    private static final String MCP_ENDPOINT = "/api/management/{secretKey}/mcp";

    @Bean
    AuthorityService authorityService() {
        return mock(AuthorityService.class);
    }

    @Bean
    PermissionService permissionService() {
        return mock(PermissionService.class);
    }

    @Bean
    PropertyService propertyService() {
        return mock(PropertyService.class);
    }

    @Bean
    UserService userService() {
        return mock(UserService.class);
    }

    @Bean
    WorkspaceApiKeyService workspaceApiKeyService() {
        return mock(WorkspaceApiKeyService.class);
    }

    @Bean
    WebMvcStreamableServerTransportProvider webMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint(MCP_ENDPOINT)
            .build();
    }

    @Bean
    WebMvcStreamableServerTransportProvider canonicalWebMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint(CANONICAL_MCP_ENDPOINT)
            .build();
    }

    @Bean
    RouterFunction<ServerResponse> mcpRouterFunction() {
        return webMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    RouterFunction<ServerResponse> canonicalMcpRouterFunction() {
        return canonicalWebMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    FilterableMcpAsyncServer mcpAsyncServer() {
        return createMcpAsyncServer(webMvcStreamableHttpServerTransportProvider());
    }

    @Bean
    FilterableMcpAsyncServer canonicalMcpAsyncServer() {
        return createMcpAsyncServer(canonicalWebMvcStreamableHttpServerTransportProvider());
    }

    @Bean
    EnvironmentService environmentService() {
        return () -> List.of(Environment.values());
    }

    @Bean
    SecurityFilterChain securityFilterChain(
        HttpSecurity http, ApiKeyService apiKeyService, AuthorityService authorityService,
        EnvironmentService environmentService, PermissionService permissionService, PropertyService propertyService,
        UserService userService,
        WorkspaceApiKeyService workspaceApiKeyService) throws Exception {

        return http
            .authorizeHttpRequests(authorize -> authorize.anyRequest()
                .permitAll())
            .with(
                new ManagementMcpServerSecurityConfigurer(
                    apiKeyService, authorityService, environmentService, propertyService, userService,
                    new TestMcpApiKeyWorkspaceResolver(permissionService, workspaceApiKeyService)),
                Customizer.withDefaults())
            .build();
    }

    private static FilterableMcpAsyncServer createMcpAsyncServer(
        WebMvcStreamableServerTransportProvider transportProvider) {

        McpServerFeatures.AsyncToolSpecification seededToolSpecification = seededToolSpecification();

        return new FilterableMcpServerBuilder(transportProvider)
            .serverInfo("mcp-server", "1.0.0")
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .tools(true)
                    .build())
            .toolFilter(exchange -> {
                SecurityContext securityContext = SecurityContextHolder.getContext();

                Authentication authentication = securityContext.getAuthentication();

                if (authentication == null || !(authentication.getPrincipal() instanceof McpApiKeyEntity)) {
                    return List.of();
                }

                return List.of(seededToolSpecification);
            })
            .build();
    }

    private static McpServerFeatures.AsyncToolSpecification seededToolSpecification() {
        McpSchema.Tool tool = McpSchema.Tool.builder(SEEDED_TOOL_NAME, Map.of("type", "object"))
            .description("A tool the test seeds so tool listings are not empty by construction.")
            .build();

        McpSchema.CallToolResult callToolResult = McpSchema.CallToolResult.builder()
            .content(List.of(new McpSchema.TextContent("ok")))
            .build();

        return new McpServerFeatures.AsyncToolSpecification(
            tool, (exchange, callToolRequest) -> Mono.just(callToolResult));
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class ManagementMcpServerSecurityIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {
    }
}
