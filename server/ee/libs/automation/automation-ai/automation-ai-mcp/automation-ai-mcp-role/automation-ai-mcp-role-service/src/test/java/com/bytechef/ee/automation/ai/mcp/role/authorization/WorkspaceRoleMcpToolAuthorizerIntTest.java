/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.authorization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer;
import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer.McpToolAuthorization;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerServiceImpl;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.ai.mcp.role.config.McpComponentRoleIntTestConfiguration;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserServiceImpl;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.ExternalIssuerAuthentication;
import com.bytechef.platform.user.facade.UserInvitationFacade;
import com.bytechef.platform.user.service.AuthorityServiceImpl;
import com.bytechef.platform.user.service.UserServiceImpl;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = McpComponentRoleIntTestConfiguration.class, properties = "bytechef.edition=ee")
@Import({
    AuthorityServiceImpl.class, PostgreSQLContainerConfiguration.class, UserServiceImpl.class,
    WorkspaceMcpServerServiceImpl.class, WorkspaceRoleMcpToolAuthorizer.class, WorkspaceUserServiceImpl.class
})
@MockitoBean(
    types = {
        CacheManager.class, PasswordEncoder.class, PermissionScopeRegistry.class, PermissionService.class,
        UserInvitationFacade.class, WorkspaceService.class
    })
class WorkspaceRoleMcpToolAuthorizerIntTest {

    private static final String LOGIN = "mcp-member";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private McpComponentRoleService mcpComponentRoleService;

    @Autowired
    private McpToolAuthorizer mcpToolAuthorizer;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private long mcpComponentId;
    private long mcpServerId;
    private long userId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        workspaceId = insert(
            "INSERT INTO workspace (name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('MCP roles', NOW(), 'test', NOW(), 'test', 0) RETURNING id");
        userId = insert(
            "INSERT INTO \"user\" (uuid, login, email, password_hash, activated, created_date, created_by, " +
                "last_modified_date, last_modified_by) " +
                "VALUES (gen_random_uuid(), ?, 'mcp-member@localhost.com', ?, TRUE, NOW(), 'test', NOW(), 'test') " +
                "RETURNING id",
            LOGIN, "x".repeat(60));
        mcpServerId = insert(
            "INSERT INTO mcp_server (name, type, environment, enabled, secret_key, uuid, created_date, " +
                "created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('server', 0, ?, TRUE, 'secret', gen_random_uuid(), NOW(), 'test', NOW(), 'test', 0) " +
                "RETURNING id",
            Environment.PRODUCTION.ordinal());
        mcpComponentId = insert(
            "INSERT INTO mcp_component (mcp_server_id, component_name, component_version, created_date, " +
                "created_by, last_modified_date, last_modified_by, version) " +
                "VALUES (?, 'stripe', 1, NOW(), 'test', NOW(), 'test', 0) RETURNING id",
            mcpServerId);

        jdbcTemplate.update(
            "INSERT INTO workspace_mcp_server (workspace_id, mcp_server_id, created_date, created_by, " +
                "last_modified_date, last_modified_by, version) VALUES (?, ?, NOW(), 'test', NOW(), 'test', 0)",
            workspaceId, mcpServerId);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM workspace_mcp_server WHERE workspace_id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM mcp_component WHERE id = ?", mcpComponentId);
        jdbcTemplate.update("DELETE FROM mcp_server WHERE id = ?", mcpServerId);
        jdbcTemplate.update("DELETE FROM workspace_user WHERE workspace_id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM user_authority WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);
        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
    }

    @Test
    void testARemovedRoleHidesTheComponentOnTheNextCall() {
        workspaceUserRepository.save(WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.EDITOR));

        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.EDITOR)));

        assertThat(authorize(member())).isEqualTo(new McpToolAuthorization(Set.of(mcpComponentId), false));

        mcpComponentRoleService.updateRequiredRoles(mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.ADMIN)));

        assertThat(authorize(member())).isEqualTo(McpToolAuthorization.none());
    }

    @Test
    void testARemovedMembershipHidesTheComponentOnTheNextCall() {
        WorkspaceUser workspaceUser = workspaceUserRepository.save(
            WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.EDITOR));

        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER)));

        assertThat(authorize(member())).isEqualTo(new McpToolAuthorization(Set.of(mcpComponentId), false));

        workspaceUserRepository.delete(workspaceUser);

        assertThat(authorize(member())).isEqualTo(McpToolAuthorization.none());
    }

    @Test
    void testAnAdminOfDevelopmentOnlyGetsNothingOnAProductionServer() {
        workspaceUserRepository.save(
            WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.ADMIN, Environment.DEVELOPMENT));

        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER)));

        assertThat(authorize(member())).isEqualTo(McpToolAuthorization.none());

        workspaceUserRepository.save(
            WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER, Environment.PRODUCTION));

        assertThat(authorize(member())).isEqualTo(new McpToolAuthorization(Set.of(mcpComponentId), false));
    }

    @Test
    void testAnExternalTokenIsUnrestrictedOnlyForAStoredAdmin() {
        assertThat(authorize(new ExternalAuthenticationToken())).isEqualTo(McpToolAuthorization.none());

        jdbcTemplate.update(
            "INSERT INTO user_authority (user_id, authority_id) SELECT ?, id FROM authority WHERE name = 'ROLE_ADMIN'",
            userId);

        assertThat(authorize(new ExternalAuthenticationToken()).unrestricted()).isTrue();

        jdbcTemplate.update("UPDATE \"user\" SET activated = FALSE WHERE id = ?", userId);

        assertThat(authorize(new ExternalAuthenticationToken())).isEqualTo(McpToolAuthorization.none());
    }

    private McpToolAuthorization authorize(Authentication authentication) {
        McpServer mcpServer = new McpServer("server", PlatformType.AUTOMATION, Environment.PRODUCTION);

        mcpServer.setId(mcpServerId);

        McpComponent mcpComponent = new McpComponent("stripe", 1, mcpServerId, null);

        mcpComponent.setId(mcpComponentId);

        CompletableFuture<McpToolAuthorization> completableFuture = CompletableFuture.supplyAsync(
            () -> SecurityUtils.runAs(
                authentication, () -> mcpToolAuthorizer.authorize(mcpServer, List.of(mcpComponent))),
            runnable -> new Thread(runnable).start());

        return completableFuture.join();
    }

    private long insert(String sql, Object... arguments) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Long.class, arguments));
    }

    private static Authentication member() {
        return new UsernamePasswordAuthenticationToken(
            LOGIN, "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private static class ExternalAuthenticationToken extends UsernamePasswordAuthenticationToken
        implements ExternalIssuerAuthentication {

        ExternalAuthenticationToken() {
            super(LOGIN, "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        }
    }
}
