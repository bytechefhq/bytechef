/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.util.OptionalLong;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppEventJobFacade {

    /**
     * Creates the run of one subscribed trigger, together with its dispatch row and its completed trigger execution, in
     * a transaction of its own. The run is not started. A workflow can be released while its subscribers are being
     * started, so the version that the run gets is checked again.
     *
     * @return the id of the created job, or empty if the trigger does not select the event any more
     * @throws org.springframework.dao.DuplicateKeyException if the request already has a run for this trigger
     */
    OptionalLong createJob(
        long appEventRequestId, long appEventId, WorkflowExecutionId workflowExecutionId, Object payload);
}
