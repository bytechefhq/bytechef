/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.job.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ProjectJobPrincipalWorkspaceAccessorTest {

    private static final long PROJECT_DEPLOYMENT_ID = 5L;
    private static final long PROJECT_ID = 3L;
    private static final String WORKFLOW_ID = "workflow1";

    private final Project project = mock(Project.class);
    private final ProjectOwnershipService projectOwnershipService = mock(ProjectOwnershipService.class);
    private final ProjectService projectService = mock(ProjectService.class);

    private final ProjectJobPrincipalWorkspaceAccessor projectJobPrincipalWorkspaceAccessor =
        new ProjectJobPrincipalWorkspaceAccessor(projectOwnershipService, projectService);

    @BeforeEach
    void beforeEach() {
        when(project.getId()).thenReturn(PROJECT_ID);
        when(projectService.getProjectDeploymentProject(PROJECT_DEPLOYMENT_ID)).thenReturn(project);
        when(projectService.fetchWorkflowProject(WORKFLOW_ID)).thenReturn(Optional.of(project));
    }

    @Test
    void testOrdinaryProjectIsNotEmbedded() {
        assertThat(projectJobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(PROJECT_DEPLOYMENT_ID)).isFalse();
        assertThat(projectJobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(WORKFLOW_ID)).isFalse();
    }

    @Test
    void testProjectOwnedByEmbeddedIsEmbedded() {
        when(projectOwnershipService.getOwnedProjectIds(List.of(PROJECT_ID), EnumSet.allOf(ProjectOwner.class)))
            .thenReturn(Set.of(PROJECT_ID));

        assertThat(projectJobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(PROJECT_DEPLOYMENT_ID)).isTrue();
        assertThat(projectJobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(WORKFLOW_ID)).isTrue();
    }

    @Test
    void testDeploymentOwnedByEmbeddedIsEmbedded() {
        when(
            projectOwnershipService.getOwnedProjectDeploymentIds(
                List.of(PROJECT_DEPLOYMENT_ID), ProjectDeploymentOwner.EMBEDDED))
                    .thenReturn(Set.of(PROJECT_DEPLOYMENT_ID));

        assertThat(projectJobPrincipalWorkspaceAccessor.isEmbeddedJobPrincipal(PROJECT_DEPLOYMENT_ID)).isTrue();
    }

    @Test
    void testWorkflowWithoutProjectIsNotEmbedded() {
        when(projectService.fetchWorkflowProject(WORKFLOW_ID)).thenReturn(Optional.empty());

        assertThat(projectJobPrincipalWorkspaceAccessor.isEmbeddedWorkflow(WORKFLOW_ID)).isFalse();
    }
}
