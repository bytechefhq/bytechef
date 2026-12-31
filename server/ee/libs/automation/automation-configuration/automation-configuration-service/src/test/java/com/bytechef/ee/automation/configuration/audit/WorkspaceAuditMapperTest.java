/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditOutcome;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkspaceAuditMapperTest {

    private WorkspaceAuditMapper workspaceAuditMapper;
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        workspaceUserRepository = mock(WorkspaceUserRepository.class);
        workspaceAuditMapper = new WorkspaceAuditMapper(workspaceUserRepository);
    }

    @Test
    void testWorkspaceDeletedRecordsEachRemovedUserOnce() {
        when(workspaceUserRepository.findAllByWorkspaceId(4L)).thenReturn(List.of(
            WorkspaceUser.forRole(2L, 4L, WorkspaceRole.ADMIN, Environment.DEVELOPMENT),
            WorkspaceUser.forRole(2L, 4L, WorkspaceRole.VIEWER, Environment.PRODUCTION),
            WorkspaceUser.forRole(3L, 4L, WorkspaceRole.EDITOR)));

        Map<String, Object> arguments = Map.of("id", 4L);

        Object captured = workspaceAuditMapper.capture(
            invocation(WorkspaceAuditEvents.WORKSPACE_DELETED, arguments, null));

        assertThat(workspaceAuditMapper.map(invocation(WorkspaceAuditEvents.WORKSPACE_DELETED, arguments, captured)))
            .containsExactlyInAnyOrderEntriesOf(
                Map.of("workspaceId", "4", "removedUserIds", "2,3", "removedUserCount", "2"));
    }

    @Test
    void testDeletedOverTheLimitKeepsWholeIdsAndRecordsTheFullCount() {
        List<WorkspaceUser> workspaceUsers = new ArrayList<>();

        for (long userId = 1000; userId < 1100; userId++) {
            workspaceUsers.add(WorkspaceUser.forRole(userId, 4L, WorkspaceRole.EDITOR));
        }

        when(workspaceUserRepository.findAllByWorkspaceId(4L)).thenReturn(workspaceUsers);

        Map<String, Object> arguments = Map.of("id", 4L);

        Object captured = workspaceAuditMapper.capture(
            invocation(WorkspaceAuditEvents.WORKSPACE_DELETED, arguments, null));

        Map<String, String> data = workspaceAuditMapper.map(
            invocation(WorkspaceAuditEvents.WORKSPACE_DELETED, arguments, captured));

        assertThat(data.get("removedUserIds")).hasSizeLessThanOrEqualTo(256);
        assertThat(data.get("removedUserIds")
            .split(",")).allSatisfy(id -> assertThat(id).matches("\\d+"));
        assertThat(data).containsEntry("removedUserCount", "100");
    }

    @Test
    void testDeniedDeleteRecordsOnlyTheWorkspace() {
        assertThat(workspaceAuditMapper.map(invocation(WorkspaceAuditEvents.WORKSPACE_DELETED, Map.of("id", 4L), null)))
            .containsExactlyInAnyOrderEntriesOf(Map.of("workspaceId", "4"));
    }

    @Test
    void testShouldRecordIsTrueForWorkspaceDeletedRegardlessOfCapturedMembers() {
        assertThat(workspaceAuditMapper.shouldRecord(
            invocation(WorkspaceAuditEvents.WORKSPACE_DELETED, Map.of("id", 4L), List.of())))
                .isTrue();
    }

    private static AuditInvocation invocation(String event, Map<String, Object> arguments, Object captured) {
        return new AuditInvocation(event, arguments, null, captured, AuditOutcome.SUCCESS, null);
    }
}
