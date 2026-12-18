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

package com.bytechef.automation.workflow.execution.facade;

import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionSource;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionChildrenPageDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionScopeDTO;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @author Ivica Cardic
 */
public interface ProjectWorkflowExecutionFacade {

    default WorkflowExecutionDTO getWorkflowExecution(long id) {
        return getWorkflowExecution(id, false);
    }

    WorkflowExecutionDTO getWorkflowExecution(long id, boolean lazy);

    /**
     * The execution view of a trigger execution that produced no job - a failed webhook or poll - with no job and the
     * trigger execution filled in.
     */
    WorkflowExecutionDTO getTriggerExecutionWorkflowExecution(long triggerExecutionId);

    TaskExecutionDTO getWorkflowExecutionTaskExecution(long id, long taskExecutionId);

    TaskExecutionChildrenPageDTO getWorkflowExecutionTaskExecutionChildren(
        long id, long taskExecutionId, int pageNumber, int pageSize);

    default Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long projectId, Long projectDeploymentId, String workflowId, Integer projectVersion, long workspaceId,
        int pageNumber) {

        return getWorkflowExecutions(
            embedded, environmentId, jobStatus, jobStartDate, jobEndDate, projectId, projectDeploymentId, null,
            workflowId, projectVersion, workspaceId, pageNumber);
    }

    default Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, Status jobStatus, Instant jobStartDate, Instant jobEndDate,
        Long projectId, Long projectDeploymentId, Long connectedUserId, String workflowId, Integer projectVersion,
        long workspaceId, int pageNumber) {

        return getWorkflowExecutions(
            embedded, environmentId, WorkflowExecutionSource.PROJECT_DEPLOYMENT, jobStatus, jobStartDate, jobEndDate,
            projectId,
            projectDeploymentId, connectedUserId, workflowId, projectVersion, workspaceId, pageNumber);
    }

    Page<WorkflowExecutionDTO> getWorkflowExecutions(
        Boolean embedded, Long environmentId, WorkflowExecutionSource workflowExecutionSource, Status jobStatus,
        Instant jobStartDate, Instant jobEndDate, Long projectId, Long projectDeploymentId,
        Long connectedUserId, String workflowId, Integer projectVersion, long workspaceId, int pageNumber);

    List<WorkflowExecutionDTO> getWorkflowExecutions(List<WorkflowExecutionRowDTO> workflowExecutionRowDTOs);

    @Nullable
    WorkflowExecutionScopeDTO getEmbeddedWorkflowExecutionScope(
        @Nullable Long environmentId, @Nullable Status jobStatus, @Nullable Long connectedUserId, long workspaceId);

    WorkflowExecutionDTO getWorkspaceWorkflowExecution(long workspaceId, long environmentId, long id);

    Page<WorkflowExecutionDTO> getWorkspaceWorkflowExecutions(
        long workspaceId, long environmentId, @Nullable Status jobStatus, @Nullable Instant jobStartDate,
        @Nullable Instant jobEndDate, @Nullable Long projectId, @Nullable Long projectDeploymentId,
        @Nullable String workflowId, int pageNumber);
}
