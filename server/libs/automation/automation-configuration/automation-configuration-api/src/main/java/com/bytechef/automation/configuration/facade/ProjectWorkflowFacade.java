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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.SharedWorkflowDTO;
import com.bytechef.automation.configuration.dto.WorkflowApplyResultDTO;
import com.bytechef.automation.configuration.dto.WorkflowTemplateDTO;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.platform.configuration.dto.VersionWorkflowChange;
import com.bytechef.platform.configuration.dto.VersionWorkflowChanges;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ProjectWorkflowFacade {

    ProjectWorkflow addWorkflow(long projectId, String definition);

    WorkflowApplyResultDTO applyWorkflow(
        String workflowId, String definition, int version, @Nullable WorkflowKind kind, long environmentId,
        @Nullable Set<String> allowedComponentNames);

    void checkDraft(String workflowId);

    void deleteSharedWorkflow(String workflowId);

    void deleteWorkflow(String workflowId);

    String duplicateWorkflow(long projectId, String workflowId);

    /**
     * Returns the workflow behind a project workflow so its definition can be downloaded.
     */
    Workflow exportWorkflow(String workflowId);

    void exportSharedWorkflow(String workflowId, @Nullable String description);

    List<WorkflowTemplateDTO> getPreBuiltWorkflowTemplates(String query, String category);

    ProjectWorkflowDTO getProjectWorkflow(long projectWorkflowId);

    ProjectWorkflowDTO getProjectWorkflow(String workflowId);

    List<ProjectWorkflowDTO> getProjectWorkflows();

    List<ProjectWorkflowDTO> getProjectWorkflows(long projectId);

    List<ProjectWorkflowDTO> getProjectVersionWorkflows(long projectId, int projectVersion, boolean includeAllFields);

    VersionWorkflowChange getProjectVersionWorkflowChange(long projectId, int projectVersion, String workflowUuid);

    VersionWorkflowChanges getProjectVersionWorkflowChanges(long projectId, int projectVersion);

    List<ProjectVersion> getProjectWorkflowVersions(long projectId, String workflowUuid);

    SharedWorkflowDTO getSharedWorkflow(String workflowUuid);

    long getWorkflowProjectId(String workflowId);

    WorkflowTemplateDTO getWorkflowTemplate(String id, boolean sharedWorkflow);

    SampleOutputSaveResult saveWorkflowNodeSampleOutput(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId);

    void saveWorkflowTestConnection(
        String workflowId, String workflowNodeName, String connectionKey, long connectionId, long environmentId);

    long importWorkflowTemplate(long projectId, String id, boolean sharedWorkflow);

    void restoreProjectVersionWorkflow(long projectId, int projectVersion, String workflowUuid);

    ProjectWorkflowDTO updateWorkflow(String workflowId, String definition, int version);
}
