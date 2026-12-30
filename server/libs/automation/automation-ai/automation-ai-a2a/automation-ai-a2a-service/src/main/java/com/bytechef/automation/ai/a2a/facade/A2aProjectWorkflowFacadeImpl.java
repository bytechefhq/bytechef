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

package com.bytechef.automation.ai.a2a.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.a2a.audit.A2aAuditEvents;
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.service.A2aProjectWorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class A2aProjectWorkflowFacadeImpl implements A2aProjectWorkflowFacade {

    private final A2aProjectWorkflowService a2aProjectWorkflowService;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public A2aProjectWorkflowFacadeImpl(
        A2aProjectWorkflowService a2aProjectWorkflowService, ProjectDeploymentFacade projectDeploymentFacade,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, WorkflowService workflowService) {

        this.a2aProjectWorkflowService = a2aProjectWorkflowService;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#a2aProjectId, 'A2aProject', 'A2A_VIEW')")
    public List<A2aProjectWorkflow> getA2aProjectA2aProjectWorkflows(long a2aProjectId) {
        return a2aProjectWorkflowService.getA2aProjectA2aProjectWorkflows(a2aProjectId);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#a2aProjectId, 'A2aProject', 'A2A_VIEW')")
    public Map<Long, A2aSkillWorkflow> getA2aProjectSkillWorkflows(long a2aProjectId) {
        Map<Long, A2aSkillWorkflow> skillWorkflows = new HashMap<>();

        for (A2aProjectWorkflow a2aProjectWorkflow : a2aProjectWorkflowService
            .getA2aProjectA2aProjectWorkflows(a2aProjectId)) {

            Long projectDeploymentWorkflowId = a2aProjectWorkflow.getProjectDeploymentWorkflowId();

            if (projectDeploymentWorkflowId == null) {
                continue;
            }

            ProjectDeploymentWorkflow projectDeploymentWorkflow =
                projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentWorkflowId);

            String workflowId = projectDeploymentWorkflow.getWorkflowId();

            Workflow workflow = workflowService.getWorkflow(workflowId);

            skillWorkflows.put(a2aProjectWorkflow.getId(), new A2aSkillWorkflow(workflowId, workflow.getLabel()));
        }

        return skillWorkflows;
    }

    @Override
    @Audited(event = A2aAuditEvents.A2A_PROJECT_WORKFLOW_ENABLED_UPDATED, data = {
        @AuditData(key = "a2aProjectWorkflowId", value = "#a2aProjectWorkflowId"),
        @AuditData(key = "a2aProjectId", value = "#result?.a2aProjectId"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("hasPermission(#a2aProjectWorkflowId, 'A2aProjectWorkflow', 'A2A_EDIT')")
    public A2aProjectWorkflow updateA2aProjectWorkflowEnabled(long a2aProjectWorkflowId, boolean enabled) {
        return updateEnabled(a2aProjectWorkflowId, enabled, null);
    }

    @Override
    @Audited(event = A2aAuditEvents.A2A_PROJECT_WORKFLOW_ENABLED_UPDATED, data = {
        @AuditData(key = "a2aProjectWorkflowId", value = "#a2aProjectWorkflowId"),
        @AuditData(key = "a2aProjectId", value = "#result?.a2aProjectId"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("hasPermission(#a2aProjectWorkflowId, 'A2aProjectWorkflow', 'A2A_EDIT')")
    public A2aProjectWorkflow updateA2aProjectWorkflowEnabled(
        long a2aProjectWorkflowId, boolean enabled, int projectVersion) {

        return updateEnabled(a2aProjectWorkflowId, enabled, projectVersion);
    }

    private A2aProjectWorkflow updateEnabled(
        long a2aProjectWorkflowId, boolean enabled, @Nullable Integer projectVersion) {

        A2aProjectWorkflow a2aProjectWorkflow = a2aProjectWorkflowService.updateEnabled(a2aProjectWorkflowId, enabled);

        if (enabled) {
            enableProjectDeploymentWorkflow(a2aProjectWorkflow.getProjectDeploymentWorkflowId(), projectVersion);
        }

        return a2aProjectWorkflow;
    }

    private void enableProjectDeploymentWorkflow(
        long projectDeploymentWorkflowId, @Nullable Integer projectVersion) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentWorkflowId);

        if (projectDeploymentWorkflow.isEnabled()) {
            return;
        }

        long projectDeploymentId = projectDeploymentWorkflow.getProjectDeploymentId();
        String workflowId = projectDeploymentWorkflow.getWorkflowId();

        if (projectVersion == null) {
            projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, true);
        } else {
            projectDeploymentFacade.enableProjectDeploymentWorkflow(
                projectDeploymentId, workflowId, projectVersion.intValue());
        }
    }

    @Override
    @PreAuthorize("hasPermission(#a2aProjectWorkflowId, 'A2aProjectWorkflow', 'A2A_EDIT')")
    public A2aProjectWorkflow updateA2aProjectWorkflowSkill(
        long a2aProjectWorkflowId, @Nullable String skillName, @Nullable String skillDescription) {

        return a2aProjectWorkflowService.updateSkill(a2aProjectWorkflowId, skillName, skillDescription);
    }
}
