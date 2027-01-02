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

package com.bytechef.platform.webhook.executor;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.workflow.execution.SuspendingTasks;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class CalledWorkflowSuspendDetector {

    private static final Logger log = LoggerFactory.getLogger(CalledWorkflowSuspendDetector.class);

    private static final String AGENT_UUID = "agentUuid";
    private static final String CALL_AI_AGENT = "callAiAgent";
    private static final String CALL_WORKFLOW = "callWorkflow";
    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String NEW_WORKFLOW_CALL =
        com.bytechef.platform.component.constant.WorkflowConstants.NEW_WORKFLOW_CALL;
    private static final String SUBFLOW = "subflow";
    private static final String WORKFLOW = "workflow";
    private static final String WORKFLOW_UUID = "workflowUuid";

    private final SubflowAiAgentDataSource subflowAiAgentDataSource;
    private final SubflowResolver subflowResolver;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public CalledWorkflowSuspendDetector(
        SubflowAiAgentDataSource subflowAiAgentDataSource, SubflowResolver subflowResolver,
        WorkflowService workflowService) {

        this.subflowAiAgentDataSource = subflowAiAgentDataSource;
        this.subflowResolver = subflowResolver;
        this.workflowService = workflowService;
    }

    public boolean callsSuspendingWorkflow(String workflowId, boolean editorEnvironment) {
        Set<String> visitedWorkflowIds = new HashSet<>();

        visitedWorkflowIds.add(workflowId);

        return callsSuspendingWorkflow(workflowService.getWorkflow(workflowId), editorEnvironment, visitedWorkflowIds);
    }

    private boolean callsSuspendingWorkflow(
        Workflow workflow, boolean editorEnvironment, Set<String> visitedWorkflowIds) {

        for (Call call : getCalls(workflow)) {
            if (call.isDynamic()) {
                return true;
            }

            Optional<Workflow> calledWorkflowOptional = fetchCalledWorkflow(
                call, workflow.getId(), editorEnvironment, visitedWorkflowIds);

            if (calledWorkflowOptional.isEmpty()) {
                continue;
            }

            Workflow calledWorkflow = calledWorkflowOptional.get();

            if (isSuspending(calledWorkflow) ||
                callsSuspendingWorkflow(calledWorkflow, editorEnvironment, visitedWorkflowIds)) {

                return true;
            }
        }

        return false;
    }

    private Optional<Workflow> fetchCalledWorkflow(
        Call call, @Nullable String callerWorkflowId, boolean editorEnvironment, Set<String> visitedWorkflowIds) {

        try {
            String workflowUuid = call.uuid();

            if (call.agent()) {
                ResolvedAiAgent resolvedAiAgent = subflowAiAgentDataSource.resolveAgent(
                    call.uuid(), callerWorkflowId, editorEnvironment);

                workflowUuid = resolvedAiAgent.workflowUuid();
            }

            Subflow subflow = subflowResolver.resolveSubflow(workflowUuid, NEW_WORKFLOW_CALL, editorEnvironment);

            return visitedWorkflowIds.add(subflow.workflowId())
                ? Optional.of(workflowService.getWorkflow(subflow.workflowId())) : Optional.empty();
        } catch (RuntimeException exception) {
            if (log.isDebugEnabled()) {
                log.debug("Could not look into the workflow or agent {} that is called", call.uuid(), exception);
            }

            return Optional.empty();
        }
    }

    private static List<Call> getCalls(Workflow workflow) {
        List<Call> calls = new ArrayList<>();

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            String[] typeParts = splitType(workflowTask.getType());

            if (SUBFLOW.equals(typeParts[0])) {
                addCall(calls, false, workflowTask.getParameters());
            } else if (CALL_AI_AGENT.equals(typeParts[0])) {
                addCall(calls, true, workflowTask.getParameters());
            }

            Map<String, ?> extensions = workflowTask.getExtensions();

            addToolCalls(calls, extensions.get(CLUSTER_ELEMENTS));
        }

        return calls;
    }

    private static void addToolCalls(List<Call> calls, @Nullable Object clusterElements) {
        if (clusterElements instanceof Collection<?> clusterElementCollection) {
            for (Object clusterElement : clusterElementCollection) {
                addToolCalls(calls, clusterElement);
            }
        } else if (clusterElements instanceof Map<?, ?> clusterElementMap) {
            if (!(clusterElementMap.get(WorkflowConstants.TYPE) instanceof String type)) {
                addToolCalls(calls, clusterElementMap.values());

                return;
            }

            String[] typeParts = splitType(type);

            if (typeParts.length == 3 && WORKFLOW.equals(typeParts[0]) &&
                clusterElementMap.get(WorkflowConstants.PARAMETERS) instanceof Map<?, ?> parameters) {

                if (CALL_WORKFLOW.equals(typeParts[2])) {
                    addCall(calls, false, parameters);
                } else if (CALL_AI_AGENT.equals(typeParts[2])) {
                    addCall(calls, true, parameters);
                }
            }

            addToolCalls(calls, clusterElementMap.get(CLUSTER_ELEMENTS));
        }
    }

    private static void addCall(List<Call> calls, boolean agent, Map<?, ?> parameters) {
        if (parameters.get(agent ? AGENT_UUID : WORKFLOW_UUID) instanceof String uuid && !uuid.isBlank()) {
            calls.add(new Call(agent, uuid));
        }
    }

    private static boolean isSuspending(Workflow workflow) {
        return workflow.getTasks(true)
            .stream()
            .anyMatch(SuspendingTasks::isSuspending);
    }

    private static String[] splitType(@Nullable String type) {
        return type == null ? new String[] {
            ""
        } : type.split("/");
    }

    private record Call(boolean agent, String uuid) {

        private boolean isDynamic() {
            String strippedUuid = uuid.strip();

            return strippedUuid.startsWith("=") || strippedUuid.contains("${");
        }
    }
}
