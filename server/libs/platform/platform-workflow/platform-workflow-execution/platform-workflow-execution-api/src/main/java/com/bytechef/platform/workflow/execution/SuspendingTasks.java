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

package com.bytechef.platform.workflow.execution;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class SuspendingTasks {

    private static final String APPROVAL_COMPONENT_NAME = "approval";
    private static final String APPROVAL_TOOL_GATE = "approvalToolGate";
    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String REQUEST_APPROVAL = "requestApproval";
    private static final List<String> SUSPENDING_TASK_TYPE_PREFIXES = List.of("approval/", "wait/", "waitForApproval/");

    private SuspendingTasks() {
    }

    public static boolean isSuspending(WorkflowTask workflowTask) {
        String type = workflowTask.getType();

        if (type != null) {
            for (String suspendingTaskTypePrefix : SUSPENDING_TASK_TYPE_PREFIXES) {
                if (type.startsWith(suspendingTaskTypePrefix)) {
                    return true;
                }
            }
        }

        Map<String, ?> extensions = workflowTask.getExtensions();

        return containsSuspendingElement(extensions.get(CLUSTER_ELEMENTS));
    }

    private static boolean containsSuspendingElement(@Nullable Object clusterElements) {
        if (clusterElements instanceof Collection<?> clusterElementCollection) {
            return clusterElementCollection.stream()
                .anyMatch(SuspendingTasks::containsSuspendingElement);
        }

        if (clusterElements instanceof Map<?, ?> clusterElementMap) {
            if (clusterElementMap.get(WorkflowConstants.TYPE) instanceof String type) {
                String[] typeParts = type.split("/");

                return (typeParts.length == 3 && isSuspendingElement(typeParts)) ||
                    containsSuspendingElement(clusterElementMap.get(CLUSTER_ELEMENTS));
            }

            return clusterElementMap.values()
                .stream()
                .anyMatch(SuspendingTasks::containsSuspendingElement);
        }

        return false;
    }

    private static boolean isSuspendingElement(String[] typeParts) {
        return APPROVAL_TOOL_GATE.equals(typeParts[2]) ||
            (APPROVAL_COMPONENT_NAME.equals(typeParts[0]) && REQUEST_APPROVAL.equals(typeParts[2]));
    }
}
