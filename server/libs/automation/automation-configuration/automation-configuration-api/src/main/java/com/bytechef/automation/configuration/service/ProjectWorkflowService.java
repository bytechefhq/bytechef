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

package com.bytechef.automation.configuration.service;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * @author Ivica Cardic
 */
public interface ProjectWorkflowService {

    ProjectWorkflow addWorkflow(long projectId, int projectVersion, String workflowId);

    ProjectWorkflow addWorkflow(
        long projectId, int projectVersion, String workflowId, UUID uuid, ProjectWorkflowType type);

    ProjectWorkflow addWorkflow(long projectId, int projectVersion, String workflowId, ProjectWorkflowType type);

    void delete(List<Long> ids);

    void delete(long projectId, int projectVersion, String workflowId);

    Optional<String> fetchLastProjectWorkflowId(Long projectId, String workflowUuid);

    Optional<ProjectWorkflow> fetchProjectWorkflow(long projectId, int projectVersion, String workflowUuid);

    Optional<ProjectWorkflow> fetchWorkflowProjectWorkflow(String workflowId);

    Optional<String> fetchProjectWorkflowWorkflowId(long projectDeploymentId, String workflowUuid);

    List<String> getDraftWorkflowIds();

    ProjectWorkflow getLastProjectWorkflow(long projectId, String workflowUuid);

    String getLastPublishedWorkflowId(String workflowUuid);

    String getLastWorkflowId(String workflowUuid);

    List<ProjectWorkflow> getLatestProjectWorkflows();

    List<Long> getProjectProjectWorkflowIds(long projectId, int projectVersion);

    ProjectWorkflow getProjectWorkflow(long id);

    List<String> getProjectWorkflowIds(long projectId);

    List<String> getProjectWorkflowIds(long projectId, int projectVersion);

    List<ProjectWorkflow> getProjectWorkflows();

    List<ProjectWorkflow> getProjectWorkflows(List<Long> projectIds);

    List<ProjectWorkflow> getProjectWorkflows(long projectId);

    List<ProjectWorkflow> getProjectWorkflows(long projectId, int projectVersion);

    List<ProjectWorkflow> getProjectWorkflows(Long projectId, String workflowUuid);

    String getProjectWorkflowWorkflowId(long projectDeploymentId, String workflowUuid);

    String getProjectWorkflowUuid(long projectDeploymentId, String workflowId);

    ProjectWorkflow getWorkflowProjectWorkflow(String workflowId);

    List<ProjectWorkflow> getWorkflowProjectWorkflows(List<String> workflowIds);

    List<ProjectWorkflow> getWorkflowUuidProjectWorkflows(String workflowUuid);

    void publishWorkflow(long projectId, int oldProjectVersion, String oldWorkflowId, ProjectWorkflow projectWorkflow);

    ProjectWorkflow update(ProjectWorkflow projectWorkflow);

}
