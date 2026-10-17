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
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AutomationAiHubWorkspaceResourcesTest {

    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

    private final AutomationAiHubWorkspaceResources workspaceResources = new AutomationAiHubWorkspaceResources(
        providerOf(ProjectWorkflowService.class, projectWorkflowService));

    private final AutomationAiHubWorkspaceResources emptyWorkspaceResources = new AutomationAiHubWorkspaceResources(
        providerOf(ProjectWorkflowService.class, null));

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

    private static <T> ObjectProvider<T> providerOf(Class<T> type, @Nullable T bean) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        if (bean != null) {
            beanFactory.addBean(type.getSimpleName(), bean);
        }

        return beanFactory.getBeanProvider(type);
    }
}
