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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.platform.configuration.workflow.WorkflowOwner;
import com.bytechef.platform.configuration.workflow.WorkflowOwnerContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ProjectWorkflowOwnerContributor implements WorkflowOwnerContributor {

    private static final String OWNER_TYPE = "PROJECT";
    private static final String WORKFLOW_VIEW = "WORKFLOW_VIEW";

    private final ObjectProvider<PermissionService> permissionServiceProvider;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowOwnerContributor(
        ObjectProvider<PermissionService> permissionServiceProvider, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService) {

        this.permissionServiceProvider = permissionServiceProvider;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    @Override
    public List<String> getDraftWorkflowIds() {
        return projectWorkflowService.getDraftWorkflowIds();
    }

    @Override
    public List<WorkflowOwner> getWorkflowOwners(Collection<String> workflowIds) {
        if (workflowIds.isEmpty()) {
            return List.of();
        }

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getWorkflowProjectWorkflows(
            List.copyOf(workflowIds));

        if (projectWorkflows.isEmpty()) {
            return List.of();
        }

        Map<Long, Project> projects = getProjects(projectWorkflows);
        Map<String, String> workflowLabels = getWorkflowLabels(projectWorkflows);

        List<WorkflowOwner> workflowOwners = new ArrayList<>();
        PermissionService permissionService = permissionServiceProvider.getObject();
        Map<Long, Boolean> workspaceVisibilities = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflows) {
            Project project = projects.get(projectWorkflow.getProjectId());

            if (project == null) {
                continue;
            }

            String workflowId = projectWorkflow.getWorkflowId();
            int projectVersion = projectWorkflow.getProjectVersion();

            boolean visible = workspaceVisibilities.computeIfAbsent(
                project.getWorkspaceId(),
                workspaceId -> workspaceId != null &&
                    permissionService.hasWorkspaceScope(workspaceId, WORKFLOW_VIEW));

            workflowOwners.add(
                new WorkflowOwner(
                    workflowId, workflowLabels.getOrDefault(workflowId, workflowId), OWNER_TYPE, project.getName(),
                    projectVersion, projectVersion == project.getLastProjectVersion(),
                    visible));
        }

        return workflowOwners;
    }

    private Map<Long, Project> getProjects(List<ProjectWorkflow> projectWorkflows) {
        List<Long> projectIds = projectWorkflows.stream()
            .map(ProjectWorkflow::getProjectId)
            .distinct()
            .toList();

        Map<Long, Project> projects = new HashMap<>();

        for (Project project : projectService.getProjects(projectIds)) {
            projects.put(project.getId(), project);
        }

        return projects;
    }

    private Map<String, String> getWorkflowLabels(List<ProjectWorkflow> projectWorkflows) {
        List<String> workflowIds = projectWorkflows.stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        Map<String, String> workflowLabels = new HashMap<>();

        for (Workflow workflow : workflowService.getWorkflows(workflowIds)) {
            String label = workflow.getLabel();

            if (label != null) {
                workflowLabels.put(workflow.getId(), label);
            }
        }

        return workflowLabels;
    }
}
