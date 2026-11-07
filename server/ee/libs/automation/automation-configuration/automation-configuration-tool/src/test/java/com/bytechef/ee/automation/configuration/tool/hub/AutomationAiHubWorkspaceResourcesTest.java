/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.ai.hub.tool.AiHubWorkspaceResources.ChatWorkflow;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AutomationAiHubWorkspaceResourcesTest {

    private static final long WORKSPACE_ID = 7L;

    private final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade = mock(ProjectCodeWorkflowFacade.class);
    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

    private final AutomationAiHubWorkspaceResources workspaceResources = new AutomationAiHubWorkspaceResources(
        providerOf(AiAgentFacade.class, aiAgentFacade),
        providerOf(ProjectCodeWorkflowFacade.class, projectCodeWorkflowFacade),
        providerOf(ProjectDeploymentFacade.class, projectDeploymentFacade),
        providerOf(ProjectWorkflowFacade.class, projectWorkflowFacade),
        providerOf(ProjectWorkflowService.class, projectWorkflowService));

    private final AutomationAiHubWorkspaceResources emptyWorkspaceResources = new AutomationAiHubWorkspaceResources(
        providerOf(AiAgentFacade.class, null), providerOf(ProjectCodeWorkflowFacade.class, null),
        providerOf(ProjectDeploymentFacade.class, null), providerOf(ProjectWorkflowFacade.class, null),
        providerOf(ProjectWorkflowService.class, null));

    @Test
    void testFetchChatWorkflowMapsTheFacadeChatWorkflow() {
        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "exec-1"))
            .thenReturn(Optional.of(facadeChatWorkflow(11L, 100L, "exec-1", "Support bot")));

        assertThat(workspaceResources.fetchChatWorkflow(WORKSPACE_ID, "exec-1"))
            .contains(new ChatWorkflow(11L, 100L, "exec-1", "Support bot"));
    }

    @Test
    void testFetchChatWorkflowIsEmptyForAnUnknownExecutionId() {
        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "exec-x")).thenReturn(Optional.empty());

        assertThat(workspaceResources.fetchChatWorkflow(WORKSPACE_ID, "exec-x")).isEmpty();
    }

    @Test
    void testFetchChatWorkflowIsEmptyWithoutTheDeploymentFacade() {
        assertThat(emptyWorkspaceResources.fetchChatWorkflow(WORKSPACE_ID, "exec-1")).isEmpty();
    }

    @Test
    void testGetChatWorkflowsMapsEveryFacadeChatWorkflowForTheEnvironment() {
        when(projectDeploymentFacade.getWorkspaceChatWorkflows(WORKSPACE_ID, 1L))
            .thenReturn(
                List.of(
                    facadeChatWorkflow(11L, 100L, "exec-1", "Support bot"),
                    facadeChatWorkflow(12L, 200L, "exec-2", "Lead qualifier")));

        assertThat(workspaceResources.getChatWorkflows(WORKSPACE_ID, 1L)).containsExactly(
            new ChatWorkflow(11L, 100L, "exec-1", "Support bot"),
            new ChatWorkflow(12L, 200L, "exec-2", "Lead qualifier"));

        verify(projectDeploymentFacade).getWorkspaceChatWorkflows(WORKSPACE_ID, 1L);
    }

    @Test
    void testGetChatWorkflowsIsEmptyWithoutTheDeploymentFacade() {
        assertThat(emptyWorkspaceResources.getChatWorkflows(WORKSPACE_ID, null)).isEmpty();
    }

    @Test
    void testFetchExistingWorkflowIdsReturnsTheIdsThatStillExist() {
        when(projectWorkflowService.getWorkflowProjectWorkflows(List.of("wf-deleted", "wf-kept")))
            .thenReturn(List.of(new ProjectWorkflow(1053L, 1, "wf-kept")));

        assertThat(workspaceResources.fetchExistingWorkflowIds(List.of("wf-deleted", "wf-kept")))
            .hasValueSatisfying(existingWorkflowIds -> assertThat(existingWorkflowIds).containsExactly("wf-kept"));
    }

    @Test
    void testFetchExistingWorkflowIdsIsEmptyWhenTheLookupIsUnsupported() {
        when(projectWorkflowService.getWorkflowProjectWorkflows(List.of("wf-001")))
            .thenThrow(new UnsupportedOperationException());

        assertThat(workspaceResources.fetchExistingWorkflowIds(List.of("wf-001"))).isEmpty();
    }

    @Test
    void testFetchExistingWorkflowIdsPropagatesAnyOtherLookupFailure() {
        when(projectWorkflowService.getWorkflowProjectWorkflows(List.of("wf-001")))
            .thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> workspaceResources.fetchExistingWorkflowIds(List.of("wf-001")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("database down");
    }

    @Test
    void testFetchExistingWorkflowIdsIsEmptyWithoutTheWorkflowService() {
        assertThat(emptyWorkspaceResources.fetchExistingWorkflowIds(List.of("wf-001"))).isEmpty();
    }

    @Test
    void testHasAiAgentsAndCodeWorkflowsFollowFacadeAvailability() {
        assertThat(workspaceResources.hasAiAgents()).isTrue();
        assertThat(workspaceResources.hasCodeWorkflows()).isTrue();
        assertThat(emptyWorkspaceResources.hasAiAgents()).isFalse();
        assertThat(emptyWorkspaceResources.hasCodeWorkflows()).isFalse();
    }

    @Test
    void testIsAiAgentVisibleWhenTheFacadeReturnsTheAgent() {
        assertThat(workspaceResources.isAiAgentVisible(12L)).isTrue();

        verify(aiAgentFacade).getAgent(12L);
    }

    @Test
    void testIsAiAgentVisibleIsFalseForAnUnknownAgent() {
        when(aiAgentFacade.getAgent(13L)).thenThrow(new IllegalArgumentException("AiAgent with id 13 not found"));

        assertThat(workspaceResources.isAiAgentVisible(13L)).isFalse();
    }

    @Test
    void testIsAiAgentVisibleIsFalseWhenAccessIsDenied() {
        when(aiAgentFacade.getAgent(14L)).thenThrow(new AccessDeniedException("denied"));

        assertThat(workspaceResources.isAiAgentVisible(14L)).isFalse();
    }

    @Test
    void testIsAiAgentVisibleIsFalseWithoutTheAiAgentFacade() {
        assertThat(emptyWorkspaceResources.isAiAgentVisible(12L)).isFalse();
    }

    @Test
    void testIsCodeWorkflowProjectVisibleWhenTheProjectIsListed() {
        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project(3L), project(7L)));

        assertThat(workspaceResources.isCodeWorkflowProjectVisible(7L)).isTrue();
    }

    @Test
    void testIsCodeWorkflowProjectVisibleIsFalseForAnUnlistedProject() {
        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project(3L)));

        assertThat(workspaceResources.isCodeWorkflowProjectVisible(7L)).isFalse();
    }

    @Test
    void testIsCodeWorkflowProjectVisibleIsFalseWhenAccessIsDenied() {
        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenThrow(new AccessDeniedException("denied"));

        assertThat(workspaceResources.isCodeWorkflowProjectVisible(7L)).isFalse();
    }

    @Test
    void testIsCodeWorkflowProjectVisibleIsFalseWithoutTheCodeWorkflowFacade() {
        assertThat(emptyWorkspaceResources.isCodeWorkflowProjectVisible(7L)).isFalse();
    }

    @Test
    void testIsWorkflowInProjectComparesTheProjectIdAsString() {
        when(projectWorkflowFacade.getWorkflowProjectId("wf-1")).thenReturn(9L);

        assertThat(workspaceResources.isWorkflowInProject("wf-1", "9")).isTrue();
        assertThat(workspaceResources.isWorkflowInProject("wf-1", "10")).isFalse();
        assertThat(workspaceResources.isWorkflowInProject("wf-1", "09")).isFalse();
    }

    @Test
    void testIsWorkflowInProjectIsFalseForAnUnknownWorkflow() {
        when(projectWorkflowFacade.getWorkflowProjectId("nope")).thenThrow(new IllegalArgumentException("unknown"));

        assertThat(workspaceResources.isWorkflowInProject("nope", "9")).isFalse();
    }

    @Test
    void testIsWorkflowInProjectIsFalseWhenAccessIsDenied() {
        when(projectWorkflowFacade.getWorkflowProjectId("wf-2")).thenThrow(new AccessDeniedException("denied"));

        assertThat(workspaceResources.isWorkflowInProject("wf-2", "9")).isFalse();
    }

    @Test
    void testIsWorkflowInProjectIsFalseWithoutTheWorkflowFacade() {
        assertThat(emptyWorkspaceResources.isWorkflowInProject("wf-1", "9")).isFalse();
    }

    private static ProjectDeploymentFacade.ChatWorkflow facadeChatWorkflow(
        long projectDeploymentId, long projectId, String workflowExecutionId, String workflowLabel) {

        return new ProjectDeploymentFacade.ChatWorkflow(
            projectDeploymentId, projectId, "Project " + projectId, 1001L, workflowExecutionId, "wf-1",
            workflowLabel);
    }

    private static Project project(long id) {
        Project project = new Project();

        project.setId(id);

        return project;
    }

    private static <T> ObjectProvider<T> providerOf(Class<T> type, @Nullable T bean) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        if (bean != null) {
            beanFactory.addBean(type.getSimpleName(), bean);
        }

        return beanFactory.getBeanProvider(type);
    }
}
