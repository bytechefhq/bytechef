/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.copilot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer.WorkflowAccessScope;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AutomationProjectCopilotWorkflowAccessAuthorizerTest {

    private final AutomationProjectFacade automationProjectFacade = mock(AutomationProjectFacade.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final AutomationProjectCopilotWorkflowAccessAuthorizer authorizer =
        new AutomationProjectCopilotWorkflowAccessAuthorizer(automationProjectFacade, projectService);

    @Test
    void testAuthorizeScopesTheRunToTheWorkflowProject() {
        Project project = new Project();

        project.setId(7L);
        project.setWorkspaceId(1L);

        when(automationProjectFacade.getProjectWorkflowProjectId("wf1")).thenReturn(7L);
        when(projectService.getProject(7L)).thenReturn(project);

        assertThat(authorizer.authorize("wf1", true)).isEqualTo(new WorkflowAccessScope(7L, 1L));
    }

    @Test
    void testAuthorizePropagatesADenial() {
        when(automationProjectFacade.getProjectWorkflowProjectId("wf1")).thenThrow(new AccessDeniedException("denied"));

        assertThatThrownBy(() -> authorizer.authorize("wf1", false))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAuthorizeRejectsAWorkflowOutsideAnAutomationProject() {
        when(automationProjectFacade.getProjectWorkflowProjectId("wf1"))
            .thenThrow(new IllegalArgumentException("Project with id 7 is not an automation project"));

        assertThatThrownBy(() -> authorizer.authorize("wf1", false))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
