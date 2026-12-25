/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.server.security.web.authentication.AutomationA2AServerApiKeyAuthenticationProvider;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import com.bytechef.automation.ai.mcp.server.security.web.authentication.AutomationMcpServerApiKeyAuthenticationProvider;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.domain.WorkspaceApiKey;
import com.bytechef.automation.configuration.repository.WorkspaceApiKeyRepository;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyServiceImpl;
import com.bytechef.ee.automation.configuration.config.WorkspacePermissionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolver;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.service.ApiKeyServiceImpl;
import com.bytechef.platform.security.web.mcp.McpApiKeyCredentials;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.AuthorityServiceImpl;
import com.bytechef.platform.user.service.UserService;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        WorkspaceServerApiKeyAuthenticationIntTest.WorkspaceServerApiKeyAuthenticationIntTestConfiguration.class,
        WorkspacePermissionIntTestConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "spring.liquibase.contexts=mono,dev"
    })
class WorkspaceServerApiKeyAuthenticationIntTest {

    private static final long CUSTOM_ROLE_ID = 920L;
    private static final long SERVER_ID = 9L;
    private static final String SERVER_SECRET_KEY = "server-secret";

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private AuthorityService authorityService;

    @MockitoBean
    private CustomRoleScopeResolver customRoleScopeResolver;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceApiKeyRepository workspaceApiKeyRepository;

    @Autowired
    private WorkspaceApiKeyService workspaceApiKeyService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private User user;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("Server " + UUID.randomUUID()));

        workspaceId = workspace.getId();

        user = userRepository.save(newUser(AuthorityConstants.USER));

        jdbcTemplate.update(
            "INSERT INTO custom_role (id, name, created_date, created_by, last_modified_date, last_modified_by, " +
                "version) VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0) " +
                "ON CONFLICT (id) DO NOTHING",
            CUSTOM_ROLE_ID, "Custom Role " + CUSTOM_ROLE_ID);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @EnumSource(ServerType.class)
    void testKeyOfAMemberWithTheViewScopeIsAccepted(ServerType serverType) {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID))
            .thenReturn(Optional.of(Set.of(serverType.viewScope)));

        workspaceUserRepository.save(WorkspaceUser.forCustomRole(user.getId(), workspaceId, CUSTOM_ROLE_ID));

        assertAccepted(serverType, Environment.PRODUCTION);
    }

    @ParameterizedTest
    @EnumSource(ServerType.class)
    void testKeyOfAMemberWithoutTheViewScopeIsRefused(ServerType serverType) {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of("WORKFLOW_VIEW")));

        workspaceUserRepository.save(WorkspaceUser.forCustomRole(user.getId(), workspaceId, CUSTOM_ROLE_ID));

        assertRefused(serverType, Environment.PRODUCTION);
    }

    @ParameterizedTest
    @EnumSource(ServerType.class)
    void testKeyOfAMemberWithTwoRolesFollowsTheRoleOfTheServerEnvironment(ServerType serverType) {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of("WORKFLOW_VIEW")));

        workspaceUserRepository.save(
            WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.ADMIN, Environment.DEVELOPMENT));
        workspaceUserRepository.save(
            WorkspaceUser.forCustomRole(user.getId(), workspaceId, CUSTOM_ROLE_ID, Environment.PRODUCTION));

        assertAccepted(serverType, Environment.DEVELOPMENT);
        assertRefused(serverType, Environment.PRODUCTION);
    }

    @ParameterizedTest
    @EnumSource(ServerType.class)
    void testKeyOfAMemberWithARoleInAnotherEnvironmentOnlyIsRefused(ServerType serverType) {
        workspaceUserRepository.save(
            WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.ADMIN, Environment.DEVELOPMENT));

        assertRefused(serverType, Environment.PRODUCTION);
    }

    @ParameterizedTest
    @EnumSource(ServerType.class)
    void testKeyOfANonMemberIsRefused(ServerType serverType) {
        assertRefused(serverType, Environment.PRODUCTION);
    }

    @ParameterizedTest
    @EnumSource(ServerType.class)
    void testKeyOfATenantAdminWhoIsNotAMemberIsAccepted(ServerType serverType) {
        user = userRepository.save(newUser(AuthorityConstants.ADMIN));

        assertAccepted(serverType, Environment.PRODUCTION);
    }

    private void assertAccepted(ServerType serverType, Environment environment) {
        String secretKey = createApiKey(environment);

        Authentication authentication = authenticate(serverType, environment, secretKey);

        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(apiKeyRepository.findBySecretKey(secretKey))
            .hasValueSatisfying(apiKey -> assertThat(apiKey.getLastUsedDate()).isNotNull());
    }

    private void assertRefused(ServerType serverType, Environment environment) {
        String secretKey = createApiKey(environment);

        assertThatThrownBy(() -> authenticate(serverType, environment, secretKey))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Invalid API key");
        assertThat(apiKeyRepository.findBySecretKey(secretKey))
            .hasValueSatisfying(apiKey -> assertThat(apiKey.getLastUsedDate()).isNull());
    }

    private Authentication authenticate(ServerType serverType, Environment environment, String secretKey) {
        AuthenticationProvider authenticationProvider = switch (serverType) {
            case A2A -> newA2aAuthenticationProvider(environment);
            case MCP -> newMcpAuthenticationProvider(environment);
        };

        return authenticationProvider.authenticate(
            ApiKeyAuthenticationToken.unauthenticated(
                new McpApiKeyCredentials(environment, SERVER_SECRET_KEY, secretKey)));
    }

    private AuthenticationProvider newA2aAuthenticationProvider(Environment environment) {
        A2aServer a2aServer = mock(A2aServer.class);

        when(a2aServer.getEnvironment()).thenReturn(environment);
        when(a2aServer.getId()).thenReturn(SERVER_ID);
        when(a2aServer.getWorkspaceId()).thenReturn(workspaceId);
        when(a2aServer.isAuthenticationRequired()).thenReturn(true);
        when(a2aServer.isEnabled()).thenReturn(true);

        A2aServerService a2aServerService = mock(A2aServerService.class);

        when(a2aServerService.fetchA2aServer(SERVER_SECRET_KEY)).thenReturn(Optional.of(a2aServer));

        return new AutomationA2AServerApiKeyAuthenticationProvider(
            apiKeyService, authorityService, a2aServerService, permissionService, userService, workspaceApiKeyService);
    }

    private AuthenticationProvider newMcpAuthenticationProvider(Environment environment) {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getEnvironment()).thenReturn(environment);
        when(mcpServer.getId()).thenReturn(SERVER_ID);
        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);
        when(mcpServer.isAuthenticationRequired()).thenReturn(true);
        when(mcpServer.isEnabled()).thenReturn(true);

        McpServerService mcpServerService = mock(McpServerService.class);

        when(mcpServerService.fetchMcpServer(SERVER_SECRET_KEY)).thenReturn(Optional.of(mcpServer));
        when(mcpServerService.getMcpServer(SERVER_SECRET_KEY)).thenReturn(mcpServer);

        WorkspaceMcpServerService workspaceMcpServerService = mock(WorkspaceMcpServerService.class);

        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(SERVER_ID)).thenReturn(Optional.of(workspaceId));

        return new AutomationMcpServerApiKeyAuthenticationProvider(
            apiKeyService, authorityService, mcpServerService, permissionService, userService, workspaceApiKeyService,
            workspaceMcpServerService);
    }

    private String createApiKey(Environment environment) {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(environment);
        apiKey.setName("workspace key");
        apiKey.setType(PlatformType.AUTOMATION);
        apiKey.setUserId(user.getId());

        apiKey = apiKeyService.create(apiKey);

        workspaceApiKeyRepository.save(new WorkspaceApiKey(apiKey.getId(), workspaceId));

        return apiKey.getSecretKey();
    }

    private User newUser(String authorityName) {
        Authority authority = authorityService.getAuthorities()
            .stream()
            .filter(curAuthority -> authorityName.equals(curAuthority.getName()))
            .findFirst()
            .orElseThrow();

        String login = "user-" + UUID.randomUUID();

        User newUser = new User();

        newUser.setActivated(true);
        newUser.setAuthorities(Set.of(authority));
        newUser.setEmail(login + "@localhost");
        newUser.setLangKey("en");
        newUser.setLogin(login);
        newUser.setPassword("$2a$10$" + "a".repeat(53));
        newUser.setUuid(UUID.randomUUID());

        return newUser;
    }

    private enum ServerType {

        A2A("A2A_VIEW"), MCP("MCP_VIEW");

        private final String viewScope;

        ServerType(String viewScope) {
            this.viewScope = viewScope;
        }
    }

    @TestConfiguration
    @Import({
        ApiKeyServiceImpl.class, AuthorityServiceImpl.class, WorkspaceApiKeyServiceImpl.class
    })
    static class WorkspaceServerApiKeyAuthenticationIntTestConfiguration {
    }
}
