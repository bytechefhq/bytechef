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

package com.bytechef.automation.ai.a2a.tool;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.ai.a2a.facade.A2aProjectWorkflowFacade;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
public class A2aServerToolSupport {

    private final A2aProjectFacade a2aProjectFacade;
    private final A2aProjectWorkflowFacade a2aProjectWorkflowFacade;
    private final A2aServerFacade a2aServerFacade;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectFacade projectFacade;
    private final ProjectService projectService;
    private final WorkflowService workflowService;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public A2aServerToolSupport(
        A2aProjectFacade a2aProjectFacade, A2aProjectWorkflowFacade a2aProjectWorkflowFacade,
        A2aServerFacade a2aServerFacade, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectFacade projectFacade,
        ProjectService projectService, WorkflowService workflowService, WorkspaceFacade workspaceFacade) {

        this.a2aProjectFacade = a2aProjectFacade;
        this.a2aProjectWorkflowFacade = a2aProjectWorkflowFacade;
        this.a2aServerFacade = a2aServerFacade;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectFacade = projectFacade;
        this.projectService = projectService;
        this.workflowService = workflowService;
        this.workspaceFacade = workspaceFacade;
    }

    public @Nullable Long resolveWorkspaceId(@Nullable ToolContext toolContext) {
        return AutomationToolInvocationContext.resolveWorkspaceId(null, toolContext, workspaceFacade);
    }

    public List<A2aServer> getWorkspaceA2aServers(long workspaceId) {
        return a2aServerFacade.getWorkspaceA2aServers(workspaceId);
    }

    public A2aServer getWorkspaceA2aServer(long workspaceId, long a2aServerId) {
        return getWorkspaceA2aServers(workspaceId)
            .stream()
            .filter(a2aServer -> Objects.equals(a2aServer.getId(), a2aServerId))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "A2A server " + a2aServerId + " not found in this workspace. Check the id with listA2aServers."));
    }

    public A2aProject getWorkspaceA2aProject(long workspaceId, long a2aServerId, long a2aProjectId) {
        getWorkspaceA2aServer(workspaceId, a2aServerId);

        return a2aProjectFacade.getA2aServerA2aProjects(a2aServerId)
            .stream()
            .filter(a2aProject -> Objects.equals(a2aProject.getId(), a2aProjectId))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "A2A project " + a2aProjectId + " is not attached to A2A server " + a2aServerId +
                    ". Check the id with getA2aServer."));
    }

    public A2aProjectWorkflow getWorkspaceA2aProjectWorkflow(
        long workspaceId, long a2aServerId, long a2aProjectWorkflowId) {

        getWorkspaceA2aServer(workspaceId, a2aServerId);

        List<A2aProject> a2aProjects = a2aProjectFacade.getA2aServerA2aProjects(a2aServerId);

        for (A2aProject a2aProject : a2aProjects) {
            List<A2aProjectWorkflow> a2aProjectWorkflows = a2aProjectWorkflowFacade.getA2aProjectA2aProjectWorkflows(
                a2aProject.getId());

            for (A2aProjectWorkflow a2aProjectWorkflow : a2aProjectWorkflows) {
                if (Objects.equals(a2aProjectWorkflow.getId(), a2aProjectWorkflowId)) {
                    return a2aProjectWorkflow;
                }
            }
        }

        throw new IllegalArgumentException(
            "Skill " + a2aProjectWorkflowId + " does not belong to A2A server " + a2aServerId +
                ". Check the a2aProjectWorkflowId with getA2aServer.");
    }

    public Project getWorkspaceProject(long workspaceId, long projectId) {
        Project project = projectService.getProject(projectId);

        if (!Objects.equals(project.getWorkspaceId(), workspaceId)) {
            throw new IllegalArgumentException(
                "Project " + projectId + " not found in this workspace. Check the id with listA2aEligibleProjects.");
        }

        return project;
    }

    public List<ProjectDTO> getWorkspaceProjects(long workspaceId) {
        return projectFacade.getWorkspaceProjects(null, null, false, null, null, null, workspaceId);
    }

    public List<A2aProjectSummary> getA2aProjectSummaries(long a2aServerId) {
        List<A2aProject> a2aProjects = a2aProjectFacade.getA2aServerA2aProjects(a2aServerId);

        List<A2aProjectSummary> a2aProjectSummaries = new ArrayList<>();

        for (A2aProject a2aProject : a2aProjects) {
            a2aProjectSummaries.add(toA2aProjectSummary(a2aProject));
        }

        return a2aProjectSummaries;
    }

    public @Nullable String getWorkflowLabel(String workflowId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        return workflow.getLabel();
    }

    public A2aProjectSummary toA2aProjectSummary(A2aProject a2aProject) {
        Long projectId = a2aProject.getProjectId();

        String projectName = null;

        if (projectId != null) {
            Project project = projectService.getProject(projectId);

            projectName = project.getName();
        }

        Integer projectVersion = null;
        Long projectDeploymentId = a2aProject.getProjectDeploymentId();

        if (projectDeploymentId != null) {
            ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

            projectVersion = projectDeployment.getProjectVersion();
        }

        List<A2aProjectWorkflow> a2aProjectWorkflows = a2aProjectWorkflowFacade.getA2aProjectA2aProjectWorkflows(
            a2aProject.getId());

        List<A2aSkillSummary> skills = new ArrayList<>();

        for (A2aProjectWorkflow a2aProjectWorkflow : a2aProjectWorkflows) {
            skills.add(toA2aSkillSummary(a2aProjectWorkflow));
        }

        return new A2aProjectSummary(a2aProject.getId(), projectId, projectName, projectVersion, skills);
    }

    public A2aSkillSummary toA2aSkillSummary(A2aProjectWorkflow a2aProjectWorkflow) {
        String workflowId = null;
        String workflowLabel = null;
        Long projectDeploymentWorkflowId = a2aProjectWorkflow.getProjectDeploymentWorkflowId();

        if (projectDeploymentWorkflowId != null) {
            ProjectDeploymentWorkflow projectDeploymentWorkflow =
                projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentWorkflowId);

            workflowId = projectDeploymentWorkflow.getWorkflowId();
            workflowLabel = getWorkflowLabel(workflowId);
        }

        return new A2aSkillSummary(
            a2aProjectWorkflow.getId(), a2aProjectWorkflow.getA2aProjectId(), workflowId, workflowLabel,
            a2aProjectWorkflow.isEnabled(), a2aProjectWorkflow.getSkillName(),
            a2aProjectWorkflow.getSkillDescription());
    }

    public static A2aServerSummary toA2aServerSummary(A2aServer a2aServer) {
        Environment environment = a2aServer.getEnvironment();

        return new A2aServerSummary(
            a2aServer.getId(), a2aServer.getName(), a2aServer.getDescription(), environment.name(),
            a2aServer.isEnabled(), a2aServer.isAuthenticationRequired());
    }

    public record A2aServerSummary(
        long id, String name, @Nullable String description, String environment, boolean enabled,
        boolean authenticationRequired) {
    }

    @SuppressFBWarnings("EI")
    public record A2aProjectSummary(
        long a2aProjectId, @Nullable Long projectId, @Nullable String projectName, @Nullable Integer projectVersion,
        List<A2aSkillSummary> skills) {
    }

    public record A2aSkillSummary(
        long a2aProjectWorkflowId, @Nullable Long a2aProjectId, @Nullable String workflowId,
        @Nullable String workflowLabel, boolean enabled, @Nullable String skillName,
        @Nullable String skillDescription) {
    }
}
