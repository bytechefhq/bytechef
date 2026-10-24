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

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.platform.configuration.workflow.WorkflowUpdateGuard;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public final class GeneratedProjectWorkflowUpdateGuard implements WorkflowUpdateGuard {

    private final ProjectWorkflowService projectWorkflowService;

    GeneratedProjectWorkflowUpdateGuard(ProjectWorkflowService projectWorkflowService) {
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public void checkAccessible(String workflowId) {
        projectWorkflowService.fetchWorkflowProjectWorkflow(workflowId)
            .map(ProjectWorkflow::getType)
            .filter(ProjectWorkflowType::isGenerated)
            .ifPresent(projectWorkflowType -> {
                throw new IllegalArgumentException(projectWorkflowType.getGeneratedMessage(workflowId));
            });
    }

    @Override
    public void checkUpdatable(String workflowId) {
        checkAccessible(workflowId);
    }
}
