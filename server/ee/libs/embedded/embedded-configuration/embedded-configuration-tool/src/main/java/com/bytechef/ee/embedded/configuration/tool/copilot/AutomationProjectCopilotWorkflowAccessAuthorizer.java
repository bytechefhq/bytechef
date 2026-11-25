/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.copilot;

import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer;
import com.bytechef.ai.copilot.util.Source.WorkflowOwner;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AutomationProjectCopilotWorkflowAccessAuthorizer implements CopilotWorkflowAccessAuthorizer {

    private final AutomationProjectFacade automationProjectFacade;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    AutomationProjectCopilotWorkflowAccessAuthorizer(
        AutomationProjectFacade automationProjectFacade, ProjectService projectService) {

        this.automationProjectFacade = automationProjectFacade;
        this.projectService = projectService;
    }

    @Override
    public WorkflowOwner workflowOwner() {
        return EmbeddedCopilotWorkflowOwners.AUTOMATION_PROJECT;
    }

    @Override
    public WorkflowAccessScope authorize(String workflowId, boolean build) {
        long projectId = automationProjectFacade.getProjectWorkflowProjectId(workflowId);

        Project project = projectService.getProject(projectId);

        return new WorkflowAccessScope(projectId, project.getWorkspaceId());
    }
}
