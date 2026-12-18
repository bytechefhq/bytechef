/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.exception;

import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EmbeddedWorkflowExecutionErrorType extends AbstractErrorType {

    public static final EmbeddedWorkflowExecutionErrorType GET_WORKFLOW_EXECUTION =
        new EmbeddedWorkflowExecutionErrorType(100);
    public static final EmbeddedWorkflowExecutionErrorType LIST_WORKFLOW_EXECUTIONS =
        new EmbeddedWorkflowExecutionErrorType(101);

    private EmbeddedWorkflowExecutionErrorType(int errorKey) {
        super(WorkflowExecutionDTO.class, errorKey);
    }
}
