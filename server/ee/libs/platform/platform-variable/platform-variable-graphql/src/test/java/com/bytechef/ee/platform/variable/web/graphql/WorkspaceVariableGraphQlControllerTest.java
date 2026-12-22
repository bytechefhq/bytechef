/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.variable.domain.Variable;
import com.bytechef.ee.platform.variable.facade.WorkspaceVariableFacade;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 */
class WorkspaceVariableGraphQlControllerTest {

    private WorkspaceVariableFacade workspaceVariableFacade;
    private WorkspaceVariableGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        workspaceVariableFacade = mock(WorkspaceVariableFacade.class);
        controller = new WorkspaceVariableGraphQlController(workspaceVariableFacade);
    }

    @Test
    void testWorkspaceVariablesDelegatesWithWorkspaceScope() {
        Variable variable = new Variable(1L, "A", "1", 0, null, null, null, null);

        when(workspaceVariableFacade.getWorkspaceVariables(7L, 0L)).thenReturn(List.of(variable));

        assertThat(controller.workspaceVariables(7L, 0L)).containsExactly(
            new VariableResponse(1L, "A", "1", 0, null, null, null, null));
    }

    @Test
    void testWorkspaceVariablesMapsInstantFieldsToStrings() {
        Instant createdDate = Instant.parse("2026-01-01T00:00:00Z");
        Instant lastModifiedDate = Instant.parse("2026-01-02T00:00:00Z");
        Variable variable = new Variable(1L, "A", "1", 0, "alice", createdDate, "bob", lastModifiedDate);

        when(workspaceVariableFacade.getWorkspaceVariables(7L, 0L)).thenReturn(List.of(variable));

        assertThat(controller.workspaceVariables(7L, 0L)).containsExactly(
            new VariableResponse(
                1L, "A", "1", 0, "alice", createdDate.toString(), "bob", lastModifiedDate.toString()));
    }

    @Test
    void testCreateWorkspaceVariableDelegates() {
        Variable variable = new Variable(1L, "A", "1", 0, null, null, null, null);

        when(workspaceVariableFacade.createWorkspaceVariable(7L, 0L, "A", "1")).thenReturn(variable);

        assertThat(controller.createWorkspaceVariable(
            7L, 0L, new VariableInput("A", "1"))).isEqualTo(
                new VariableResponse(1L, "A", "1", 0, null, null, null, null));
    }

    @Test
    void testUpdateWorkspaceVariableDelegates() {
        Variable variable = new Variable(5L, "B", "2", 1, null, null, null, null);

        when(workspaceVariableFacade.updateWorkspaceVariable(7L, 1L, 5L, "B", "2")).thenReturn(variable);

        assertThat(controller.updateWorkspaceVariable(
            7L, 1L, 5L, new VariableInput("B", "2"))).isEqualTo(
                new VariableResponse(5L, "B", "2", 1, null, null, null, null));
    }

    @Test
    void testDeleteWorkspaceVariableDelegatesAndReturnsTrue() {
        assertThat(controller.deleteWorkspaceVariable(7L, 0L, 5L)).isTrue();

        verify(workspaceVariableFacade).deleteWorkspaceVariable(7L, 0L, 5L);
    }
}
