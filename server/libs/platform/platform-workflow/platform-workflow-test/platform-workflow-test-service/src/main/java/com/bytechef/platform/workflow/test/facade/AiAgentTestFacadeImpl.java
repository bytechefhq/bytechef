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

package com.bytechef.platform.workflow.test.facade;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.constant.AiAgentSimulationConstants;
import com.bytechef.platform.ai.util.TokenUsageHolder;
import com.bytechef.platform.ai.util.TokenUsageHolder.TokenUsage;
import com.bytechef.platform.ai.util.ToolCallHolder;
import com.bytechef.platform.ai.util.ToolCallHolder.ToolCall;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import com.bytechef.platform.workflow.test.util.TestAttachmentUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public class AiAgentTestFacadeImpl implements AiAgentTestFacade {

    /**
     * The caller waits for the whole answer, so an action that streams it is replaced by the one that returns it.
     */
    private static final Map<String, String> STREAMED_ACTION_NAMES = Map.of("streamChat", "chat", "streamRun", "run");

    private static final String ATTACHMENTS = "attachments";
    private static final Pattern FIELD_PATTERN = Pattern.compile("\\$\\{(\\w+(?:\\.\\w+)+)}");
    private static final String USER_PROMPT = "userPrompt";

    private final ActionDefinitionFacade actionDefinitionFacade;
    private final Evaluator evaluator;
    private final EditorTempFileStorage editorTempFileStorage;
    private final TestWorkflowExecutor testWorkflowExecutor;
    private final TransientTestWorkflows transientTestWorkflows;
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public AiAgentTestFacadeImpl(
        ActionDefinitionFacade actionDefinitionFacade, Evaluator evaluator, EditorTempFileStorage editorTempFileStorage,
        TestWorkflowExecutor testWorkflowExecutor, TransientTestWorkflows transientTestWorkflows,
        WorkflowNodeOutputFacade workflowNodeOutputFacade, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        this.actionDefinitionFacade = actionDefinitionFacade;
        this.evaluator = evaluator;
        this.editorTempFileStorage = editorTempFileStorage;
        this.testWorkflowExecutor = testWorkflowExecutor;
        this.transientTestWorkflows = transientTestWorkflows;
        this.workflowNodeOutputFacade = workflowNodeOutputFacade;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @Override
    public Object executeAiAgentAction(
        String workflowId, String workflowNodeName, long environmentId, String conversationId, String message,
        List<Object> attachments, Map<String, Map<String, String>> toolSimulations) {

        WorkflowTask workflowTask = getAiAgentWorkflowTask(workflowId, workflowNodeName);

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        Map<String, Object> taskParameters = getTaskParameters(workflowTask, conversationId, message, attachments);

        if (toolSimulations != null && !toolSimulations.isEmpty()) {
            taskParameters.put(AiAgentSimulationConstants.TOOL_SIMULATIONS, toolSimulations);
        }

        Map<String, Object> context = getContext(workflowId, workflowTask, message, environmentId);

        Map<String, Object> evaluatedParameters = evaluator.evaluate(taskParameters, context);

        if (evaluatedParameters.containsKey(ATTACHMENTS)) {
            evaluatedParameters.put(
                ATTACHMENTS, TestAttachmentUtils.getFileEntries(editorTempFileStorage, evaluatedParameters));
        }

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowNodeName, environmentId);

        Map<String, Long> connectionIds = MapUtils.toMap(
            workflowTestConfigurationConnections, WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
            WorkflowTestConfigurationConnection::getConnectionId);

        Map<String, Object> evaluatedExtensions = MemberExpressions.evaluate(
            workflowTask.getType(), workflowTask.getExtensions(), context, evaluator);

        return actionDefinitionFacade.executePerform(
            workflowNodeType.name(), workflowNodeType.version(),
            STREAMED_ACTION_NAMES.getOrDefault(workflowNodeType.operation(), workflowNodeType.operation()), null, null,
            null, null, workflowId, evaluatedParameters, connectionIds, evaluatedExtensions, environmentId, null,
            true, null, null, null);
    }

    @Override
    public AiAgentTestResult executeAiAgentActionWithUsage(
        String workflowId, String workflowNodeName, long environmentId, String conversationId, String message,
        List<Object> attachments, Map<String, Map<String, String>> toolSimulations) {

        TokenUsageHolder.start();
        ToolCallHolder.start();

        try {
            Object result = executeAiAgentAction(
                workflowId, workflowNodeName, environmentId, conversationId, message, attachments, toolSimulations);

            TokenUsage tokenUsage = TokenUsageHolder.getAndClear();

            List<AiAgentReply> agentReplies = ToolCallHolder.getAgentReplies()
                .stream()
                .map(agentReply -> new AiAgentReply(agentReply.agentName(), agentReply.reply()))
                .toList();

            List<ToolCall> recordedToolCalls = ToolCallHolder.getAndClear();

            List<AiAgentToolCall> toolCalls = recordedToolCalls.stream()
                .map(
                    toolCall -> new AiAgentToolCall(
                        toolCall.agentName(), toolCall.name(), toolCall.input(), toolCall.output()))
                .toList();

            return new AiAgentTestResult(
                result, tokenUsage.promptTokens(), tokenUsage.completionTokens(), toolCalls, agentReplies);
        } finally {
            TokenUsageHolder.getAndClear();
            ToolCallHolder.getAndClear();
        }
    }

    @Override
    public void startAiAgentTest(
        String workflowId, String workflowNodeName, long environmentId, String conversationId, String message,
        List<Object> attachments, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback) {

        WorkflowTask workflowTask = getAiAgentWorkflowTask(workflowId, workflowNodeName);
        Map<String, Object> inputs = getContext(workflowId, workflowTask, message, environmentId);
        List<FileEntry> fileEntries = TestAttachmentUtils.getFileEntries(
            editorTempFileStorage, Map.of(ATTACHMENTS, attachments));

        String transientWorkflowId = transientTestWorkflows.register(
            getDefinition(workflowTask, getTaskParameters(workflowTask, conversationId, message, fileEntries)));

        try {
            testWorkflowExecutor.executeTransientAsync(
                transientWorkflowId, inputs, workflowId, environmentId, key -> {}, sseStreamBridgeFactory,
                afterFutureCallback, whenCompleteCallback);
        } catch (RuntimeException runtimeException) {
            transientTestWorkflows.remove(transientWorkflowId);

            throw runtimeException;
        }
    }

    private WorkflowTask getAiAgentWorkflowTask(String workflowId, String workflowNodeName) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        return workflow.getTasks(true)
            .stream()
            .filter(task -> Objects.equals(task.getName(), workflowNodeName))
            .findFirst()
            .orElseThrow(
                () -> new IllegalArgumentException("Workflow task not found: %s".formatted(workflowNodeName)));
    }

    /**
     * The message replaces the prompt of the task. When that prompt is a field of an earlier step, such as the message
     * of a chat trigger, the field gets the message too, because the agents of a Spring Agent can use it in their own
     * prompts.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> getContext(
        String workflowId, WorkflowTask workflowTask, String message, long environmentId) {

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflowId, environmentId);

        Map<String, ?> outputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, workflowTask.getName(), environmentId);

        Map<String, Object> context = MapUtils.concat((Map<String, Object>) inputs, (Map<String, Object>) outputs);

        Map<String, ?> parameters = workflowTask.getParameters();

        if (parameters.get(USER_PROMPT) instanceof String userPrompt) {
            Matcher matcher = FIELD_PATTERN.matcher(userPrompt.trim());

            if (matcher.matches()) {
                String path = matcher.group(1);

                return putValue(context, List.of(path.split("\\.")), message);
            }
        }

        return context;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> putValue(Map<String, ?> map, List<String> path, String value) {
        Map<String, Object> result = new HashMap<>(map);
        String key = path.getFirst();

        if (path.size() == 1) {
            result.put(key, value);
        } else {
            Map<String, ?> childMap = result.get(key) instanceof Map<?, ?> child ? (Map<String, ?>) child : Map.of();

            result.put(key, putValue(childMap, path.subList(1, path.size()), value));
        }

        return result;
    }

    private static String getDefinition(WorkflowTask workflowTask, Map<String, Object> taskParameters) {
        Map<String, Object> taskMap = new HashMap<>(workflowTask.toMap());

        taskMap.remove(WorkflowConstants.DISABLED);
        taskMap.put(WorkflowConstants.PARAMETERS, taskParameters);

        return JsonUtils.write(Map.of(WorkflowConstants.TASKS, List.of(taskMap)));
    }

    private static Map<String, Object> getTaskParameters(
        WorkflowTask workflowTask, String conversationId, String message, List<?> attachments) {

        Map<String, Object> taskParameters = new HashMap<>(workflowTask.getParameters());

        taskParameters.put(ATTACHMENTS, attachments);
        taskParameters.put("conversationId", conversationId);
        taskParameters.put(USER_PROMPT, message);

        return taskParameters;
    }
}
