/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.workflow;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.workflow.WorkflowUpdateGuard;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public final class PublishedProjectWorkflowUpdateGuard implements WorkflowUpdateGuard {

    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    PublishedProjectWorkflowUpdateGuard(ProjectService projectService, ProjectWorkflowService projectWorkflowService) {
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public void checkUpdatable(String workflowId) {
        Optional<ProjectWorkflow> projectWorkflowOptional = projectWorkflowService.fetchWorkflowProjectWorkflow(
            workflowId);

        if (projectWorkflowOptional.isEmpty()) {
            return;
        }

        ProjectWorkflow projectWorkflow = projectWorkflowOptional.get();

        Project project = projectService.getProject(projectWorkflow.getProjectId());

        int lastProjectVersion = project.getLastProjectVersion();

        if (projectWorkflow.getProjectVersion() != lastProjectVersion) {
            throw new ConfigurationException(
                "Workflow id=%s belongs to the published project version v=%s and cannot be changed; change the workflow of the draft version v=%s instead"
                    .formatted(workflowId, projectWorkflow.getProjectVersion(), lastProjectVersion),
                ProjectWorkflowErrorType.PUBLISHED_WORKFLOW_READ_ONLY);
        }
    }
}
