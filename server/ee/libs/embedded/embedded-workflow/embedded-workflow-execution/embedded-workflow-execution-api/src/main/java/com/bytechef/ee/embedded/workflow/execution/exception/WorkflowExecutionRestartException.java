/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.exception;

/**
 * A run cannot be restarted in its current state. The reason tells the caller what has to change first.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WorkflowExecutionRestartException extends RuntimeException {

    private final Reason reason;

    public WorkflowExecutionRestartException(long workflowExecutionId, Reason reason) {
        super(getMessage(workflowExecutionId, reason));

        this.reason = reason;
    }

    public WorkflowExecutionRestartException(long workflowExecutionId, Reason reason, Throwable cause) {
        super(getMessage(workflowExecutionId, reason), cause);

        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    private static String getMessage(long workflowExecutionId, Reason reason) {
        return "Workflow execution %s cannot be restarted: %s".formatted(workflowExecutionId, reason);
    }

    public enum Reason {

        /**
         * A connection the run needs is missing or its credentials are invalid.
         */
        CONNECTION_INVALID,

        /**
         * The integration instance, its configuration or the project deployment is disabled.
         */
        INSTANCE_DISABLED,

        /**
         * The run is not failed, or it was restarted after it was checked.
         */
        NOT_FAILED,

        PAYMENT_REQUIRED,

        /**
         * The run was started by a step or an AI agent of another run, so only that run can start it again.
         */
        SUBFLOW_EXECUTION,

        WORKFLOW_DISABLED,

        /**
         * The workflow version the run was started from is no longer deployed.
         */
        WORKFLOW_VERSION_UNAVAILABLE
    }
}
