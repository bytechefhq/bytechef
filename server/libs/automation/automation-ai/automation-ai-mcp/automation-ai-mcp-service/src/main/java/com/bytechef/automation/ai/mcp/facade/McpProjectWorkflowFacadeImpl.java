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

package com.bytechef.automation.ai.mcp.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.mcp.audit.McpProjectAuditEvents;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.util.McpWorkflowUtils;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementation of {@link McpProjectWorkflowFacade}.
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
public class McpProjectWorkflowFacadeImpl implements McpProjectWorkflowFacade {

    private static final String INVALID_PROJECT_DEPLOYMENT_WORKFLOW =
        "Invalid projectDeploymentWorkflowId for the given MCP project";

    private final McpProjectService mcpProjectService;
    private final McpProjectWorkflowService mcpProjectWorkflowService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public McpProjectWorkflowFacadeImpl(
        McpProjectService mcpProjectService, McpProjectWorkflowService mcpProjectWorkflowService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService) {

        this.mcpProjectService = mcpProjectService;
        this.mcpProjectWorkflowService = mcpProjectWorkflowService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    @Audited(event = McpProjectAuditEvents.MCP_PROJECT_WORKFLOW_CREATED, data = {
        @AuditData(key = "mcpProjectWorkflowId", value = "#result?.id"),
        @AuditData(key = "mcpProjectId", value = "#mcpProjectId"),
        @AuditData(key = "projectDeploymentWorkflowId", value = "#projectDeploymentWorkflowId")
    })
    @PreAuthorize("hasPermission(#mcpProjectId, 'McpProject', 'MCP_EDIT')")
    public McpProjectWorkflow createMcpProjectWorkflow(long mcpProjectId, long projectDeploymentWorkflowId) {
        validateProjectDeploymentWorkflow(mcpProjectId, projectDeploymentWorkflowId);

        return mcpProjectWorkflowService.create(mcpProjectId, projectDeploymentWorkflowId);
    }

    @Override
    @Audited(event = McpProjectAuditEvents.MCP_PROJECT_WORKFLOW_DELETED, data = {
        @AuditData(key = "mcpProjectWorkflowId", value = "#mcpProjectWorkflowId")
    })
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_EDIT')")
    public void deleteMcpProjectWorkflow(long mcpProjectWorkflowId) {
        McpProjectWorkflow mcpProjectWorkflow = mcpProjectWorkflowService.fetchMcpProjectWorkflow(mcpProjectWorkflowId)
            .orElseThrow(
                () -> new IllegalArgumentException("McpProjectWorkflow not found: " + mcpProjectWorkflowId));

        mcpProjectWorkflowService.delete(mcpProjectWorkflowId);

        projectDeploymentWorkflowService.delete(mcpProjectWorkflow.getProjectDeploymentWorkflowId());
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectId, 'McpProject', 'MCP_VIEW')")
    @Transactional(readOnly = true)
    public List<McpProjectWorkflow> getMcpProjectMcpProjectWorkflows(long mcpProjectId) {
        return mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(mcpProjectId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_VIEW')")
    @Transactional(readOnly = true)
    public McpProjectWorkflow getMcpProjectWorkflow(long mcpProjectWorkflowId) {
        return fetchMcpProjectWorkflow(mcpProjectWorkflowId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_VIEW')")
    @Transactional(readOnly = true)
    public Workflow getMcpProjectWorkflowWorkflow(long mcpProjectWorkflowId) {
        McpProjectWorkflow mcpProjectWorkflow = fetchMcpProjectWorkflow(mcpProjectWorkflowId);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowService
            .getProjectDeploymentWorkflow(mcpProjectWorkflow.getProjectDeploymentWorkflowId());

        return workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    @Transactional(readOnly = true)
    public List<McpProjectWorkflow> getMcpServerMcpProjectWorkflows(long mcpServerId) {
        return mcpProjectService.getMcpServerMcpProjects(mcpServerId)
            .stream()
            .flatMap(mcpProject -> mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(mcpProject.getId())
                .stream())
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<ProjectWorkflow> getToolEligibleProjectVersionWorkflows(long projectId, int projectVersion) {
        return projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
            .stream()
            .filter(projectWorkflow -> {
                Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

                return McpWorkflowUtils.getCallableTrigger(workflow) != null;
            })
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Workflow getToolEligibleWorkflow(long projectId, String workflowId) {
        boolean belongsToProject = projectWorkflowService.getProjectWorkflows(projectId)
            .stream()
            .anyMatch(projectWorkflow -> Objects.equals(projectWorkflow.getWorkflowId(), workflowId));

        if (!belongsToProject) {
            throw new IllegalArgumentException(
                "Workflow " + workflowId + " does not belong to project " + projectId);
        }

        return workflowService.getWorkflow(workflowId);
    }

    @Override
    @Audited(event = McpProjectAuditEvents.MCP_PROJECT_WORKFLOW_ENABLED_UPDATED, data = {
        @AuditData(key = "mcpProjectWorkflowId", value = "#mcpProjectWorkflowId"),
        @AuditData(key = "mcpProjectId", value = "#result?.mcpProjectId"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_EDIT')")
    public McpProjectWorkflow updateMcpProjectWorkflowEnabled(long mcpProjectWorkflowId, boolean enabled) {
        return mcpProjectWorkflowService.updateEnabled(mcpProjectWorkflowId, enabled);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_EDIT')")
    public McpProjectWorkflow updateMcpProjectWorkflowParameters(
        long mcpProjectWorkflowId, Map<String, ?> parameters) {

        return mcpProjectWorkflowService.updateParameters(mcpProjectWorkflowId, parameters);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpProjectWorkflowId, 'McpProjectWorkflow', 'MCP_EDIT') and " +
        "(#mcpProjectId == null or hasPermission(#mcpProjectId, 'McpProject', 'MCP_EDIT'))")
    public McpProjectWorkflow updateMcpProjectWorkflow(
        long mcpProjectWorkflowId, @Nullable Long mcpProjectId, @Nullable Long projectDeploymentWorkflowId) {

        Optional<McpProjectWorkflow> mcpProjectWorkflowOptional = mcpProjectWorkflowService.fetchMcpProjectWorkflow(
            mcpProjectWorkflowId);

        McpProjectWorkflow mcpProjectWorkflow = mcpProjectWorkflowOptional.orElseThrow(
            () -> new IllegalArgumentException("McpProjectWorkflow not found with id: " + mcpProjectWorkflowId));

        Long targetMcpProjectId = mcpProjectId == null ? mcpProjectWorkflow.getMcpProjectId() : mcpProjectId;
        Long targetProjectDeploymentWorkflowId = projectDeploymentWorkflowId == null
            ? mcpProjectWorkflow.getProjectDeploymentWorkflowId() : projectDeploymentWorkflowId;

        validateProjectDeploymentWorkflow(targetMcpProjectId, targetProjectDeploymentWorkflowId);

        return mcpProjectWorkflowService.update(mcpProjectWorkflowId, mcpProjectId, projectDeploymentWorkflowId);
    }

    private McpProjectWorkflow fetchMcpProjectWorkflow(long mcpProjectWorkflowId) {
        Optional<McpProjectWorkflow> mcpProjectWorkflowOptional = mcpProjectWorkflowService.fetchMcpProjectWorkflow(
            mcpProjectWorkflowId);

        return mcpProjectWorkflowOptional.orElseThrow(
            () -> new IllegalArgumentException("McpProjectWorkflow not found with id: " + mcpProjectWorkflowId));
    }

    private void validateProjectDeploymentWorkflow(
        @Nullable Long mcpProjectId, @Nullable Long projectDeploymentWorkflowId) {

        if (mcpProjectId == null || projectDeploymentWorkflowId == null) {
            throw new IllegalArgumentException(INVALID_PROJECT_DEPLOYMENT_WORKFLOW);
        }

        Optional<McpProject> mcpProjectOptional = mcpProjectService.fetchMcpProject(mcpProjectId);

        McpProject mcpProject = mcpProjectOptional.orElseThrow(
            () -> new IllegalArgumentException(INVALID_PROJECT_DEPLOYMENT_WORKFLOW));

        Long projectDeploymentId = mcpProject.getProjectDeploymentId();

        if (projectDeploymentId == null) {
            throw new IllegalArgumentException(INVALID_PROJECT_DEPLOYMENT_WORKFLOW);
        }

        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeploymentId);

        boolean owned = projectDeploymentWorkflows.stream()
            .anyMatch(
                projectDeploymentWorkflow -> Objects.equals(
                    projectDeploymentWorkflow.getId(), projectDeploymentWorkflowId));

        if (!owned) {
            throw new IllegalArgumentException(INVALID_PROJECT_DEPLOYMENT_WORKFLOW);
        }
    }
}
