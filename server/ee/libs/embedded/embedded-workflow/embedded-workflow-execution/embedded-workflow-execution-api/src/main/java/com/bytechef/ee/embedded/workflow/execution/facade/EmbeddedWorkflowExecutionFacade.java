/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO.Source;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EmbeddedWorkflowExecutionFacade {

    /**
     * An integration run or an automation run of the connected user. A run of another connected user or environment and
     * an unknown id are all refused with an {@code AccessDeniedException}. Its message names the cause for the log and
     * must not reach the caller.
     */
    EmbeddedWorkflowExecutionDTO getConnectedUserWorkflowExecution(String externalUserId, long environmentId, long id);

    /**
     * The runs of one source. Automation trigger executions that started no run are left out, since their ids belong to
     * another id space. {@code integrationInstanceConfigurationId} matches no automation run.
     */
    Page<EmbeddedWorkflowExecutionDTO> getConnectedUserWorkflowExecutions(
        String externalUserId, long environmentId, Source source, @Nullable Status jobStatus,
        @Nullable Instant jobStartDate, @Nullable Instant jobEndDate, @Nullable Long integrationInstanceConfigurationId,
        int pageNumber);

    Page<EmbeddedWorkflowExecutionDTO> getWorkflowExecutions(
        @Nullable Long environmentId, @Nullable Status jobStatus, @Nullable Instant jobStartDate,
        @Nullable Instant jobEndDate, @Nullable Long connectedUserId, long workspaceId, int pageNumber);

    /**
     * Runs a failed run of the connected user again from its failed step. It must not be called in a transaction. A run
     * of another connected user is refused as in {@link #getConnectedUserWorkflowExecution}, and one that cannot run
     * again with a {@code WorkflowExecutionRestartException}.
     */
    void restartConnectedUserWorkflowExecution(
        String externalUserId, long environmentId, long id, long apiKeyId);
}
