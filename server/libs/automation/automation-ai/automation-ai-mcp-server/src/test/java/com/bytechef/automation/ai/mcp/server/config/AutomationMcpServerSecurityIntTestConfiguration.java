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

package com.bytechef.automation.ai.mcp.server.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.facade.McpProjectAccessFacade;
import com.bytechef.automation.ai.mcp.server.security.web.configurer.AutomationMcpServerSecurityConfigurer;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.facade.PermissionFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.facade.McpServerAccessFacade;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.platform.security")
@EnableAutoConfiguration
@EnableWebSecurity
@Import({
    AutomationMcpServerConfiguration.class, LiquibaseConfiguration.class
})
@Configuration
public class AutomationMcpServerSecurityIntTestConfiguration {

    @Bean
    AuthorityService authorityService() {
        return mock(AuthorityService.class);
    }

    @Bean
    McpComponentService mcpComponentService() {
        return mock(McpComponentService.class);
    }

    @Bean
    McpProjectAccessFacade mcpProjectAccessFacade() {
        return mock(McpProjectAccessFacade.class);
    }

    @Bean
    McpProjectService mcpProjectService() {
        return mock(McpProjectService.class);
    }

    @Bean
    McpServerAccessFacade mcpServerAccessFacade() {
        return mock(McpServerAccessFacade.class);
    }

    @Bean
    McpServerService mcpServerService() {
        return mock(McpServerService.class);
    }

    @Bean
    McpToolService mcpToolService() {
        return mock(McpToolService.class);
    }

    @Bean
    UserService userService() {
        return mock(UserService.class);
    }

    @Bean
    PermissionFacade permissionFacade() {
        PermissionFacade permissionFacade = mock(PermissionFacade.class);

        when(permissionFacade.getMyWorkspaceRole(anyLong())).thenReturn("EDITOR");

        return permissionFacade;
    }

    @Bean
    PermissionService permissionService() {
        PermissionService permissionService = mock(PermissionService.class);

        when(permissionService.getMyWorkspaceRole(anyLong())).thenReturn("EDITOR");

        return permissionService;
    }

    @Bean
    WorkspaceApiKeyService workspaceApiKeyService() {
        WorkspaceApiKeyService workspaceApiKeyService = mock(WorkspaceApiKeyService.class);

        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(anyLong())).thenReturn(Optional.of(1L));

        return workspaceApiKeyService;
    }

    @Bean
    WorkspaceMcpServerService workspaceMcpServerService() {
        WorkspaceMcpServerService workspaceMcpServerService = mock(WorkspaceMcpServerService.class);

        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(any())).thenReturn(Optional.of(1L));

        return workspaceMcpServerService;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
        HttpSecurity http, ApiKeyService apiKeyService, AuthorityService authorityService,
        McpServerService mcpServerService, PermissionFacade permissionFacade, UserService userService,
        WorkspaceApiKeyService workspaceApiKeyService,
        WorkspaceMcpServerService workspaceMcpServerService) throws Exception {

        return http
            .authorizeHttpRequests(authorize -> authorize.anyRequest()
                .permitAll())
            .with(
                new AutomationMcpServerSecurityConfigurer(
                    apiKeyService, authorityService, () -> List.of(Environment.values()), mcpServerService,
                    permissionFacade, userService, workspaceApiKeyService, workspaceMcpServerService),
                Customizer.withDefaults())
            .build();
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class AutomationMcpServerSecurityIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {
    }
}
