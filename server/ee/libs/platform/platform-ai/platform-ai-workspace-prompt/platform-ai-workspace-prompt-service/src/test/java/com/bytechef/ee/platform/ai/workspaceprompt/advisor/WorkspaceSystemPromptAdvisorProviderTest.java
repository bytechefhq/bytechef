/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.ee.platform.ai.workspaceprompt.service.WorkspaceSystemPromptService;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.constant.PlatformType;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkspaceSystemPromptAdvisorProviderTest {

    private static final long JOB_PRINCIPAL_ID = 5L;
    private static final String WORKFLOW_ID = "workflow1";
    private static final long WORKSPACE_ID = 7L;

    private final JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor = mock(
        JobPrincipalWorkspaceAccessor.class);
    private final WorkspaceSystemPromptService workspaceSystemPromptService = mock(WorkspaceSystemPromptService.class);

    private final WorkspaceSystemPromptAdvisorProviderImpl workspaceSystemPromptAdvisorProvider =
        new WorkspaceSystemPromptAdvisorProviderImpl(
            jobPrincipalWorkspaceAccessor, new JobPrincipalWorkspaceResolver(jobPrincipalWorkspaceAccessor),
            workspaceSystemPromptService);

    @BeforeEach
    void beforeEach() {
        when(jobPrincipalWorkspaceAccessor.fetchJobPrincipalWorkspaceId(JOB_PRINCIPAL_ID)).thenReturn(WORKSPACE_ID);
        when(jobPrincipalWorkspaceAccessor.fetchWorkflowWorkspaceId(WORKFLOW_ID)).thenReturn(WORKSPACE_ID);
        when(workspaceSystemPromptService.fetchWorkspaceSystemPrompt(WORKSPACE_ID))
            .thenReturn(Optional.of(new WorkspaceSystemPrompt(WORKSPACE_ID, "Be brief.")));
    }

    @Test
    void testDeployedRunGetsTheAdvisor() {
        assertThat(
            workspaceSystemPromptAdvisorProvider.getAdvisor(PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID))
                .containsInstanceOf(WorkspaceSystemPromptAdvisor.class);

        verify(jobPrincipalWorkspaceAccessor, never()).fetchWorkflowWorkspaceId(anyString());
    }

    @Test
    void testEditorTestRunGetsTheAdvisorThroughItsWorkflow() {
        assertThat(workspaceSystemPromptAdvisorProvider.getAdvisor(null, null, WORKFLOW_ID))
            .containsInstanceOf(WorkspaceSystemPromptAdvisor.class);
    }

    @Test
    void testDeployedRunOfAConnectedUserGetsNoAdvisor() {
        when(jobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(JOB_PRINCIPAL_ID)).thenReturn(true);

        assertThat(
            workspaceSystemPromptAdvisorProvider.getAdvisor(PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID))
                .isEmpty();
    }

    @Test
    void testTestRunOfAConnectedUserGetsNoAdvisor() {
        when(jobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(WORKFLOW_ID)).thenReturn(true);

        assertThat(workspaceSystemPromptAdvisorProvider.getAdvisor(null, null, WORKFLOW_ID)).isEmpty();
    }

    @Test
    void testEmbeddedIntegrationRunGetsNoAdvisor() {
        assertThat(
            workspaceSystemPromptAdvisorProvider.getAdvisor(PlatformType.EMBEDDED, JOB_PRINCIPAL_ID, WORKFLOW_ID))
                .isEmpty();

        verifyNoInteractions(jobPrincipalWorkspaceAccessor, workspaceSystemPromptService);
    }

    @Test
    void testWorkspaceWithoutPromptGetsNoAdvisorAndNoOwnershipLookup() {
        when(workspaceSystemPromptService.fetchWorkspaceSystemPrompt(WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThat(
            workspaceSystemPromptAdvisorProvider.getAdvisor(PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID))
                .isEmpty();

        verify(jobPrincipalWorkspaceAccessor, never()).isEmbeddedJobPrincipal(anyLong());
    }

    @Test
    void testUnknownWorkflowGetsNoAdvisor() {
        assertThat(workspaceSystemPromptAdvisorProvider.getAdvisor(null, null, "unknown")).isEmpty();
        assertThat(workspaceSystemPromptAdvisorProvider.getAdvisor(null, null, null)).isEmpty();
    }

    @Test
    void testFailedLookupDoesNotFailTheRun() {
        when(workspaceSystemPromptService.fetchWorkspaceSystemPrompt(WORKSPACE_ID))
            .thenThrow(new IllegalStateException("database is down"));

        assertThat(
            workspaceSystemPromptAdvisorProvider.getAdvisor(PlatformType.AUTOMATION, JOB_PRINCIPAL_ID, WORKFLOW_ID))
                .isEmpty();
    }
}
