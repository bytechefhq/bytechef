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

package com.bytechef.platform.component.context;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.datastream.ClusterElementResolverFunction;
import com.bytechef.platform.constant.PlatformType;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ContextFactory {

    default ActionContext createActionContext(
        String componentName, int componentVersion, String actionName, @Nullable Long jobPrincipalId,
        @Nullable Long jobPrincipalWorkflowId, @Nullable Long jobId, @Nullable Long taskExecutionId,
        @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment) {

        return createActionContext(
            componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
            taskExecutionId, workflowId, componentConnection, environmentId, type, editorEnvironment, false, null);
    }

    default ActionContext createActionContext(
        String componentName, int componentVersion, String actionName, @Nullable Long jobPrincipalId,
        @Nullable Long jobPrincipalWorkflowId, @Nullable Long jobId, @Nullable Long taskExecutionId,
        @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment,
        boolean pausableTestRun) {

        return createActionContext(
            componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
            taskExecutionId, workflowId, componentConnection, environmentId, type, editorEnvironment, pausableTestRun,
            null);
    }

    /**
     * Creates the context an action runs with.
     *
     * @param idempotencyKey the idempotency key of the step, or {@code null} to give the context a random one
     */
    ActionContext createActionContext(
        String componentName, int componentVersion, String actionName, @Nullable Long jobPrincipalId,
        @Nullable Long jobPrincipalWorkflowId, @Nullable Long jobId, @Nullable Long taskExecutionId,
        @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment,
        boolean pausableTestRun, @Nullable String idempotencyKey);

    Context createContext(String componentName, @Nullable ComponentConnection componentConnection);

    ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, boolean editorEnvironment);

    ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, boolean editorEnvironment,
        ClusterElementResolverFunction clusterElementResolverFunction);

    ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, @Nullable String workflowId, boolean editorEnvironment,
        ClusterElementResolverFunction clusterElementResolverFunction);

    ClusterElementContext createClusterElementContext(
        String componentName, int componentVersion, String clusterElementName,
        @Nullable ComponentConnection componentConnection, @Nullable Long environmentId, @Nullable PlatformType type,
        boolean editorEnvironment);

    TriggerContext createTriggerContext(
        String componentName, int componentVersion, String triggerName, @Nullable Long jobPrincipalId,
        @Nullable String workflowUuid, @Nullable ComponentConnection componentConnection, @Nullable Long environmentId,
        @Nullable PlatformType type, boolean editorEnvironment);

    TriggerContext createTriggerContext(
        String componentName, int componentVersion, String triggerName, @Nullable Long jobPrincipalId,
        @Nullable String workflowUuid, @Nullable String workflowId, @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment);

    /**
     * Creates a trigger context for a trigger that is actually running for a persisted trigger execution. Log entries
     * written through it are stored under that execution.
     */
    TriggerContext createTriggerContext(
        String componentName, int componentVersion, String triggerName, @Nullable Long jobPrincipalId,
        @Nullable String workflowUuid, @Nullable ComponentConnection componentConnection, @Nullable Long environmentId,
        @Nullable PlatformType type, boolean editorEnvironment, @Nullable Long triggerExecutionId);
}
