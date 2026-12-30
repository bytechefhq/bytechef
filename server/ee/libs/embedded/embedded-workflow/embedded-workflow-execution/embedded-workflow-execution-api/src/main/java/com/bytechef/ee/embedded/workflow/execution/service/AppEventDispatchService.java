/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.service;

import com.bytechef.ee.embedded.workflow.execution.domain.AppEventDispatch;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppEventDispatchService {

    AppEventDispatch create(long appEventRequestId, WorkflowExecutionId workflowExecutionId, long jobId);

    Optional<AppEventDispatch> fetchAppEventDispatch(long appEventRequestId, WorkflowExecutionId workflowExecutionId);

    /**
     * Returns the dispatches whose run is still created and whose start requested date is before the given time, the
     * oldest first. The date is set when the dispatch is created and by each resend of the background job.
     */
    List<AppEventDispatch> getDispatchesToStart(Instant startRequestedBefore, int limit);

    void updateStartRequestedDate(long id, Instant startRequestedDate);
}
