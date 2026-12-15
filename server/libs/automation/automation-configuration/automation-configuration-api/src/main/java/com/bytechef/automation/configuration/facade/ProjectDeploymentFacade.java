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

package com.bytechef.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.tag.domain.Tag;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ProjectDeploymentFacade {

    long createProjectDeployment(ProjectDeploymentDTO projectDeploymentDTO);

    long createProjectDeployment(
        ProjectDeployment projectDeployment, String workflowId, List<ProjectDeploymentWorkflowConnection> connections);

    long createProjectDeployment(
        ProjectDeployment projectDeployment, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows,
        List<Tag> tags);

    long createProjectDeploymentWorkflowJob(Long id, String workflowId);

    void deleteProjectDeployment(long id);

    /**
     * Deploys a published version of a project, with every workflow and agent in it. Their connections are the ones
     * selected for the environment in the current draft, as long as they exist there and the user may use them. A
     * workflow that misses a connection or a required input is added switched off. The deployment is created disabled.
     *
     * @param name the name of the deployment, the name of the project if null
     */
    DeployedProject deployProject(
        long projectId, int projectVersion, Environment environment, @Nullable String name,
        @Nullable String description);

    void enableProjectDeployment(long id, boolean enable);

    void enableProjectDeploymentWorkflow(long projectDeploymentId, String workflowId, boolean enable);

    void enableProjectDeploymentWorkflow(long projectId, String workflowId, boolean enable, Environment environment);

    Set<Long> getOwnedProjectDeploymentIds(
        Collection<Long> projectDeploymentIds, ProjectDeploymentOwner projectDeploymentOwner);

    ProjectDeploymentDTO getProjectDeployment(long id);

    List<Tag> getProjectDeploymentTags(long workspaceId);

    List<ProjectDeploymentWorkflowSettingsDTO> getProjectDeploymentWorkflowSettings(long id);

    List<ChatWorkflow> getWorkspaceChatWorkflows(long workspaceId, @Nullable Long environmentId);

    List<ProjectDeploymentDTO> getWorkspaceProjectDeployments(
        long id, Long environmentId, Long projectId, Long tagId, boolean includeAllFields);

    void updateProjectDeployment(ProjectDeploymentDTO projectDeploymentDTO);

    void updateProjectDeployment(
        long projectId, int projectVersion, String workflowUuid,
        List<ProjectDeploymentWorkflowConnection> connections, Long environmentId);

    void updateProjectDeployment(
        ProjectDeployment projectDeployment, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows,
        List<Tag> tags);

    void updateProjectDeploymentTags(long id, List<Tag> tags);

    Optional<ChatWorkflow> findWorkspaceChatWorkflow(long workspaceId, String workflowExecutionId);

    void saveProjectDeploymentWorkflow(ProjectDeploymentWorkflow projectDeploymentWorkflow);

    void updateProjectDeploymentWorkflow(ProjectDeploymentWorkflow projectDeploymentWorkflow);

    record ChatWorkflow(
        long projectDeploymentId, long projectId, String projectName, long projectWorkflowId,
        String workflowExecutionId, String workflowId, String workflowLabel) {
    }

    record DeployedProject(long projectDeploymentId, List<DeployedWorkflow> workflows) {

        public DeployedProject {
            workflows = List.copyOf(workflows);
        }
    }

    record DeployedWorkflow(String workflow, boolean enabled, List<String> missing) {

        public DeployedWorkflow {
            missing = List.copyOf(missing);

            if (enabled != missing.isEmpty()) {
                throw new IllegalArgumentException("A workflow is enabled only when nothing is missing");
            }
        }

        public static DeployedWorkflow of(String workflow, List<String> missing) {
            return new DeployedWorkflow(workflow, missing.isEmpty(), missing);
        }
    }
}
