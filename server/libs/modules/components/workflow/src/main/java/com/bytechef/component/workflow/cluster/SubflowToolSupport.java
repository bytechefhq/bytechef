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

package com.bytechef.component.workflow.cluster;

import static com.bytechef.platform.component.constant.WorkflowConstants.NEW_WORKFLOW_CALL;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
final class SubflowToolSupport {

    private static final Logger log = LoggerFactory.getLogger(SubflowToolSupport.class);

    private static final String WORKFLOW = "workflow";

    static final String ERROR_RESOLVE_FAILED_PREFIX =
        "Error: could not resolve the requested sub-workflow: ";

    static final String ERROR_SYNC_EXECUTION_FAILED_PREFIX = "Error: the sub-workflow failed: ";

    private SubflowToolSupport() {
    }

    sealed interface AgentContextCheck {

        record Passed(ActionContextAware actionContextAware) implements AgentContextCheck {
        }

        record Rejected(String error) implements AgentContextCheck {
        }
    }

    static String notAgentContextError(String toolLabel) {
        return "Error: the " + toolLabel + " tool can only be used by an AI agent.";
    }

    static String alreadySuspendedError(String toolLabel) {
        return "Error: another tool already suspended the agent in this turn; only one suspending tool call "
            + "(including " + toolLabel + ") is supported per turn.";
    }

    static String agentFailedErrorPrefix(@Nullable String agentName) {
        return agentName == null || agentName.isBlank()
            ? "Error: the sub-agent failed: " : "Error: the sub-agent '" + agentName + "' failed: ";
    }

    static AgentContextCheck checkAgentContext(
        ClusterElementContext context, String clusterElementName, String toolLabel) {

        ActionContext agentActionContext = resolveAgentActionContext(context, clusterElementName);

        if (!(agentActionContext instanceof ActionContextAware actionContextAware)) {
            log.warn("{} tool invoked outside an AI agent context (contract violation)", toolLabel);

            return new AgentContextCheck.Rejected(notAgentContextError(toolLabel));
        }

        ActionContext.Suspend suspend = actionContextAware.getSuspend();

        if (suspend != null && !ToolSuspension.isSubflowBatch(suspend)) {
            log.warn(
                "{} tool invoked after another tool already suspended the agent (jobId={})", toolLabel,
                actionContextAware.getJobId());

            return new AgentContextCheck.Rejected(alreadySuspendedError(toolLabel));
        }

        return new AgentContextCheck.Passed(actionContextAware);
    }

    static boolean isPausableTestRun(ClusterElementContext context, String clusterElementName) {
        ActionContext agentActionContext = resolveAgentActionContext(context, clusterElementName);

        return agentActionContext instanceof ActionContextAware actionContextAware &&
            actionContextAware.isPausableTestRun();
    }

    static boolean isSyncJob(ActionContextAware actionContextAware, SubflowSyncExecutor subflowSyncExecutor) {
        Long jobId = actionContextAware.getJobId();

        return jobId != null && subflowSyncExecutor.isSyncJob(jobId);
    }

    static @Nullable Long findCallerJobId(ClusterElementContext context, String clusterElementName) {
        ActionContext agentActionContext = resolveAgentActionContext(context, clusterElementName);

        if (agentActionContext instanceof ActionContextAware actionContextAware) {
            return actionContextAware.getJobId();
        }

        return null;
    }

    static @Nullable Long findCallerEnvironmentId(ClusterElementContext context, String clusterElementName) {
        ActionContext agentActionContext = resolveAgentActionContext(context, clusterElementName);

        if (agentActionContext instanceof ActionContextAware actionContextAware) {
            return actionContextAware.getEnvironmentId();
        }

        return null;
    }

    static @Nullable String findCallerWorkflowId(ClusterElementContext context, String clusterElementName) {
        ActionContext agentActionContext = resolveAgentActionContext(context, clusterElementName);

        if (agentActionContext instanceof ActionContextAware actionContextAware) {
            return actionContextAware.getWorkflowId();
        }

        return null;
    }

    static @Nullable Object executeSynchronously(
        SubflowSyncExecutor subflowSyncExecutor, String workflowUuid, Map<String, ?> inputs,
        boolean editorEnvironment, @Nullable Long callerJobId, @Nullable Long environmentId, String errorPrefix) {

        try {
            return subflowSyncExecutor.execute(
                workflowUuid, NEW_WORKFLOW_CALL, inputs, editorEnvironment, callerJobId, environmentId);
        } catch (RuntimeException exception) {
            log.warn("Synchronous sub-workflow {} failed", workflowUuid, exception);

            return errorPrefix + describe(exception);
        }
    }

    static String describe(RuntimeException exception) {
        String message = exception.getMessage();

        if (message != null) {
            return message;
        }

        Class<? extends RuntimeException> exceptionClass = exception.getClass();

        return exceptionClass.getSimpleName();
    }

    static String tooManyParallelSubflowsError(int maxParallelAgentSubflows) {
        return "Error: at most %d sub-workflow calls can run in parallel in one turn; call the rest after these finish."
            .formatted(maxParallelAgentSubflows);
    }

    /**
     * @return the marker of the registered call, or an error message for the model
     */
    static Object suspendForSubflow(
        ActionContextAware actionContextAware, Subflow subflow, Map<String, ?> inputs, int maxParallelAgentSubflows,
        String toolLabel) {

        int cap = Math.max(1, maxParallelAgentSubflows);

        ActionContext.Suspend suspend = actionContextAware.getSuspend();

        List<Object> pendingSubflows = new ArrayList<>();
        List<String> suspendedToolResults = new ArrayList<>();
        Map<String, Object> continueParameters = new HashMap<>();

        if (suspend != null) {
            if (cap == 1) {
                return alreadySuspendedError(toolLabel);
            }

            continueParameters.putAll(suspend.continueParameters());

            if (continueParameters.get(SubflowRequestConstants.PENDING_SUBFLOWS) instanceof List<?> existing) {
                pendingSubflows.addAll(existing);
            }

            suspendedToolResults.addAll(ToolSuspension.getSuspendedToolResults(suspend));

            if (pendingSubflows.size() >= cap) {
                return tooManyParallelSubflowsError(cap);
            }
        }

        if (actionContextAware.mustDeferSuspend()) {
            return ToolSuspension.deferredToolResult();
        }

        String suspendedToolResult = ToolSuspension.newSuspendedToolResult();

        pendingSubflows.add(
            new PendingSubflowRequest(suspendedToolResult, subflow.workflowId(), subflow.inputsName(), inputs));
        suspendedToolResults.add(suspendedToolResult);

        continueParameters.put(MetadataConstants.SUBFLOW_RESUME, true);
        continueParameters.put(SubflowRequestConstants.PENDING_SUBFLOWS, pendingSubflows);

        if (cap > 1) {
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULTS, suspendedToolResults);
        }

        if (pendingSubflows.size() == 1) {
            continueParameters.put(SubflowRequestConstants.PENDING_SUBFLOW, pendingSubflows.getFirst());
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULT, suspendedToolResult);
        } else {
            continueParameters.remove(SubflowRequestConstants.PENDING_SUBFLOW);
            continueParameters.remove(ToolSuspension.SUSPENDED_TOOL_RESULT);
        }

        actionContextAware.suspend(
            new ActionContext.Suspend(continueParameters, suspend == null ? null : suspend.expiresAt()));

        return suspendedToolResult;
    }

    private static @Nullable ActionContext resolveAgentActionContext(
        ClusterElementContext context, String clusterElementName) {

        if (context instanceof ClusterElementContextAware clusterElementContextAware) {
            return clusterElementContextAware.toActionContext(WORKFLOW, 1, clusterElementName, null);
        }

        return null;
    }
}
