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
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import java.util.List;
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

    private final ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

    private final AutomationAiHubWorkspaceResources workspaceResources = new AutomationAiHubWorkspaceResources(
        providerOf(ProjectWorkflowFacade.class, projectWorkflowFacade),
        providerOf(ProjectWorkflowService.class, projectWorkflowService));

    private final AutomationAiHubWorkspaceResources emptyWorkspaceResources = new AutomationAiHubWorkspaceResources(
        providerOf(ProjectWorkflowFacade.class, null), providerOf(ProjectWorkflowService.class, null));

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

    private static <T> ObjectProvider<T> providerOf(Class<T> type, @Nullable T bean) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        if (bean != null) {
            beanFactory.addBean(type.getSimpleName(), bean);
        }

        return beanFactory.getBeanProvider(type);
    }
}
