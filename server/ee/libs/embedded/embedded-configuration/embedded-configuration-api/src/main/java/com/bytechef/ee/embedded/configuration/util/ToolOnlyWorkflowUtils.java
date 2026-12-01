/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.util;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.platform.component.constant.WorkflowConstants;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.configuration.dto.WorkflowTriggerDTO;
import com.bytechef.platform.definition.WorkflowNodeType;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ToolOnlyWorkflowUtils {

    private ToolOnlyWorkflowUtils() {
    }

    public static boolean isToolOnly(@Nullable WorkflowDTO workflow) {
        if (workflow == null || workflow.getTriggers() == null) {
            return false;
        }

        boolean workflowCallTriggerFound = false;

        for (WorkflowTriggerDTO workflowTrigger : workflow.getTriggers()) {
            if (workflowTrigger.disabled()) {
                continue;
            }

            if (!isWorkflowCallTrigger(workflowTrigger)) {
                return false;
            }

            workflowCallTriggerFound = true;
        }

        return workflowCallTriggerFound;
    }

    public static boolean isToolOnly(Workflow workflow) {
        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.ofEnabled(workflow);

        return !workflowTriggers.isEmpty() && workflowTriggers.stream()
            .allMatch(workflowTrigger -> isWorkflowCallType(workflowTrigger.getType()));
    }

    private static boolean isWorkflowCallTrigger(WorkflowTriggerDTO workflowTrigger) {
        return isWorkflowCallType(workflowTrigger.type());
    }

    private static boolean isWorkflowCallType(String type) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        return Objects.equals(workflowNodeType.name(), WorkflowConstants.WORKFLOW) &&
            Objects.equals(workflowNodeType.operation(), WorkflowConstants.NEW_WORKFLOW_CALL);
    }
}
