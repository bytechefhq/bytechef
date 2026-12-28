/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.ai.mcp.role.audit.McpComponentRoleAuditEvents;
import com.bytechef.ee.automation.ai.mcp.role.config.McpComponentRoleIntTestConfiguration;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRolesChangeDTO;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = McpComponentRoleIntTestConfiguration.class,
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee"
    })
@Import(PostgreSQLContainerConfiguration.class)
class McpComponentRoleServiceIntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private McpComponentRoleService mcpComponentRoleService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    private long customRoleId;
    private long mcpComponentId;
    private long otherMcpComponentId;

    @BeforeEach
    void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        long mcpServerId = insert(
            "INSERT INTO mcp_server (name, type, environment, enabled, secret_key, uuid, created_date, " +
                "created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('server', 0, 0, TRUE, 'secret', gen_random_uuid(), NOW(), 'test', NOW(), 'test', 0) RETURNING id");

        customRoleId = insert(
            "INSERT INTO custom_role (name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('Finance', NOW(), 'test', NOW(), 'test', 0) RETURNING id");
        mcpComponentId = insertMcpComponent(mcpServerId, "stripe");
        otherMcpComponentId = insertMcpComponent(mcpServerId, "slack");
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM mcp_component");
        jdbcTemplate.update("DELETE FROM mcp_server");
        jdbcTemplate.update("DELETE FROM custom_role");

        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    void testUpdateReplacesTheRolesOfOneComponent() {
        mcpComponentRoleService.updateRequiredRoles(
            otherMcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.ADMIN)));
        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER)));

        RequiredRolesChangeDTO requiredRolesChange = mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId,
            List.of(RequiredRoleDTO.of(WorkspaceRole.EDITOR), RequiredRoleDTO.ofCustomRole(customRoleId)));

        assertThat(requiredRolesChange.previousRoles()).containsExactly(RequiredRoleDTO.of(WorkspaceRole.VIEWER));
        assertThat(mcpComponentRoleService.getRequiredRoles(List.of(mcpComponentId, otherMcpComponentId))).isEqualTo(
            Map.of(
                mcpComponentId,
                List.of(RequiredRoleDTO.of(WorkspaceRole.EDITOR), RequiredRoleDTO.ofCustomRole(customRoleId)),
                otherMcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.ADMIN))));
    }

    @Test
    void testSavingTheSameRolesAgainKeepsThem() {
        List<RequiredRoleDTO> requiredRoles = List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER));

        mcpComponentRoleService.updateRequiredRoles(mcpComponentId, requiredRoles);
        mcpComponentRoleService.updateRequiredRoles(mcpComponentId, requiredRoles);

        assertThat(mcpComponentRoleService.getRequiredRoles(List.of(mcpComponentId)))
            .isEqualTo(Map.of(mcpComponentId, requiredRoles));
    }

    @Test
    void testASaveWaitsForAnotherSaveOfTheSameComponent() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        CompletableFuture<Void> secondSave = Objects.requireNonNull(
            transactionTemplate.execute(transactionStatus -> {
                mcpComponentRoleService.updateRequiredRoles(
                    mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER)));

                CompletableFuture<Void> completableFuture = CompletableFuture.runAsync(
                    () -> mcpComponentRoleService.updateRequiredRoles(
                        mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.ADMIN))),
                    runnable -> new Thread(runnable).start());

                assertThatThrownBy(() -> completableFuture.get(2, TimeUnit.SECONDS))
                    .isInstanceOf(TimeoutException.class);

                return completableFuture;
            }));

        assertThat(secondSave).succeedsWithin(Duration.ofSeconds(30));
        assertThat(mcpComponentRoleService.getRequiredRoles(List.of(mcpComponentId)))
            .isEqualTo(Map.of(mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.ADMIN))));
    }

    @Test
    void testDuplicateRolesAreStoredOnce() {
        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId,
            List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER), RequiredRoleDTO.of(WorkspaceRole.VIEWER)));

        assertThat(mcpComponentRoleService.getRequiredRoles(List.of(mcpComponentId)))
            .isEqualTo(Map.of(mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER))));
    }

    @Test
    void testAnEmptyListRemovesAllRoles() {
        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER)));
        mcpComponentRoleService.updateRequiredRoles(mcpComponentId, List.of());

        assertThat(mcpComponentRoleService.getRequiredRoles(List.of(mcpComponentId))).isEmpty();
        assertThat(mcpComponentRoleService.getRequiredRoles(List.of())).isEmpty();
    }

    @Test
    void testDeletingTheComponentRemovesItsRoles() {
        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER)));

        jdbcTemplate.update("DELETE FROM mcp_component WHERE id = ?", mcpComponentId);

        assertThat(mcpComponentRoleService.getRequiredRoles(List.of(mcpComponentId))).isEmpty();
    }

    @Test
    void testACustomRoleInUseIsCountedAndCannotBeDeleted() {
        assertThat(mcpComponentRoleService.countByCustomRoleId(customRoleId)).isZero();

        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.ofCustomRole(customRoleId)));

        assertThat(mcpComponentRoleService.countByCustomRoleId(customRoleId)).isEqualTo(1);
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM custom_role WHERE id = ?", customRoleId))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testTheAuditEventHoldsTheOldAndNewRoles() {
        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER)));

        persistenceAuditEventRepository.deleteAll();

        mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId,
            List.of(RequiredRoleDTO.of(WorkspaceRole.EDITOR), RequiredRoleDTO.ofCustomRole(customRoleId)));

        List<PersistentAuditEvent> persistentAuditEvents = persistenceAuditEventRepository.findAll();

        assertThat(persistentAuditEvents).hasSize(1);

        PersistentAuditEvent persistentAuditEvent = persistentAuditEvents.getFirst();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(McpComponentRoleAuditEvents.MCP_COMPONENT_REQUIRED_ROLES_UPDATED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("mcpComponentId", String.valueOf(mcpComponentId))
            .containsEntry("previousRoles", "VIEWER")
            .containsEntry("roles", "EDITOR,CUSTOM_ROLE:" + customRoleId);
    }

    private long insert(String sql, Object... arguments) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Long.class, arguments));
    }

    private long insertMcpComponent(long mcpServerId, String componentName) {
        return insert(
            "INSERT INTO mcp_component (mcp_server_id, component_name, component_version, created_date, " +
                "created_by, last_modified_date, last_modified_by, version) " +
                "VALUES (?, ?, 1, NOW(), 'test', NOW(), 'test', 0) RETURNING id",
            mcpServerId, componentName);
    }
}
