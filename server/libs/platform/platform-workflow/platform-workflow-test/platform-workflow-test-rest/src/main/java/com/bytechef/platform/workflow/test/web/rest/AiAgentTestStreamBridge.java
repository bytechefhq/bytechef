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

package com.bytechef.platform.workflow.test.web.rest;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.apache.commons.lang3.ClassUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @author Ivica Cardic
 */
class AiAgentTestStreamBridge implements SseStreamBridge {

    private static final Logger log = LoggerFactory.getLogger(AiAgentTestStreamBridge.class);

    private static final String ABORTED_MESSAGE = "Aborted";
    private static final String CLUSTER_ELEMENT_EVENT_PREFIX = "cluster_element_";
    private static final String DEFAULT_ERROR_MESSAGE = "An error occurred";
    private static final String GUARDRAIL = "guardrail";
    private static final String RESPONSE = "response";
    private static final Set<String> RESPONSE_KEYS = Set.of(GUARDRAIL, RESPONSE, "toolExecutions");
    private static final String UNEXPECTED_ERROR_MESSAGE = "An unexpected error occurred: ";
    private static final Set<String> WARNED_EVENTS = Set.of(
        AiAgentSseEventType.APPROVAL_REQUEST, AiAgentSseEventType.ASK_USER_QUESTION, "error", "result", "suspended");

    private boolean ended;
    private volatile @Nullable CompletableFuture<WorkflowTestExecutionDTO> future;
    private final Object lock = new Object();
    private final SseEmitter sseEmitter;
    private final Map<String, Map<String, ?>> startedCallInputs = new HashMap<>();
    private final StringBuilder streamedText = new StringBuilder();
    private @Nullable String streamErrorMessage;
    private final Map<ToolExecutionKey, Integer> unmatchedToolExecutionCounts = new HashMap<>();

    AiAgentTestStreamBridge(SseEmitter sseEmitter) {
        this.sseEmitter = sseEmitter;
    }

    boolean cancelRun() {
        CompletableFuture<WorkflowTestExecutionDTO> currentFuture = future;

        return currentFuture != null && currentFuture.cancel(true);
    }

    void completeEmitter() {
        try {
            sseEmitter.complete();
        } catch (Exception exception) {
            if (log.isTraceEnabled()) {
                log.trace(exception.getMessage(), exception);
            }
        }
    }

    void fail(Throwable throwable) {
        synchronized (lock) {
            if (!ended) {
                sendLastEvent("error", getRootCauseMessage(throwable));
            }
        }

        completeEmitter();
    }

    void setFuture(CompletableFuture<WorkflowTestExecutionDTO> future) {
        this.future = future;
    }

    @Override
    public void onError(Throwable throwable) {
        synchronized (lock) {
            streamErrorMessage = getRootCauseMessage(throwable);
        }
    }

    @Override
    public void onEvent(Object payload) {
        synchronized (lock) {
            if (ended) {
                return;
            }

            if (payload instanceof Map<?, ?> map) {
                if (map.get(AiAgentSseEventType.EVENT_TYPE) instanceof String eventType) {
                    handleAgentEvent(eventType, map);

                    return;
                }

                Object runEventPayload = map.get("payload");

                if (map.get("event") instanceof String event && runEventPayload != null) {
                    handleRunEvent(event, runEventPayload);

                    return;
                }
            }

            if (payload instanceof String text) {
                streamedText.append(text);
            }

            sendEvent("stream", payload);
        }
    }

    @Override
    public boolean receivesProgress() {
        return false;
    }

    private int countToolExecution(@Nullable Object toolName, @Nullable String cappedOutput, int increment) {
        ToolExecutionKey toolExecutionKey = new ToolExecutionKey(String.valueOf(toolName), cappedOutput);

        return unmatchedToolExecutionCounts.merge(toolExecutionKey, increment, Integer::sum);
    }

    private static String getErrorMessage(JobDTO jobDTO) {
        ExecutionError executionError = jobDTO.error();

        if (executionError == null) {
            TaskExecutionDTO taskExecutionDTO = getTaskExecution(jobDTO);

            executionError = taskExecutionDTO == null ? null : taskExecutionDTO.error();
        }

        if (executionError == null) {
            return DEFAULT_ERROR_MESSAGE;
        }

        String message = executionError.getMessage();

        return message == null ? getExceptionClassMessage(executionError.getStackTrace()) : message;
    }

    private static String getExceptionClassMessage(List<String> stackTrace) {
        if (stackTrace.isEmpty()) {
            return DEFAULT_ERROR_MESSAGE;
        }

        String exceptionClassName = StringUtils.substringBefore(stackTrace.getFirst(), ":");

        return UNEXPECTED_ERROR_MESSAGE + ClassUtils.getShortClassName(exceptionClassName.trim());
    }

    private static Map<String, ?> getInputs(@Nullable String input) {
        if (input == null) {
            return Map.of();
        }

        try {
            Map<String, ?> inputs = JsonUtils.readMap(input);

            return inputs == null ? Map.of() : inputs;
        } catch (RuntimeException exception) {
            if (log.isTraceEnabled()) {
                log.trace("Failed to parse a tool input: {}", exception.getMessage(), exception);
            }

            return Map.of("rawInput", input);
        }
    }

    private static @Nullable Object getResponse(@Nullable Object output) {
        if (output instanceof Map<?, ?> map && map.containsKey(GUARDRAIL) && map.containsKey(RESPONSE) &&
            RESPONSE_KEYS.containsAll(map.keySet())) {

            return map.get(RESPONSE);
        }

        return output;
    }

    private Object getResult(JobDTO jobDTO) {
        TaskExecutionDTO taskExecutionDTO = getTaskExecution(jobDTO);

        Object response = taskExecutionDTO == null ? null : getResponse(taskExecutionDTO.output());

        if (!streamedText.isEmpty() && (response == null || response instanceof String)) {
            return streamedText.toString();
        }

        return response == null ? "" : response;
    }

    private static String getRootCauseMessage(Throwable throwable) {
        Throwable rootCause = throwable;

        while (rootCause.getCause() != null) {
            rootCause = rootCause.getCause();
        }

        String message = rootCause.getMessage();

        if (message != null) {
            return message;
        }

        Class<? extends Throwable> rootCauseClass = rootCause.getClass();

        return UNEXPECTED_ERROR_MESSAGE + rootCauseClass.getSimpleName();
    }

    private static Map<String, Object> getStartData(Map<?, ?> payload) {
        Map<String, Object> startData = new LinkedHashMap<>();

        startData.put("testId", String.valueOf(payload.get("jobId")));

        if (Boolean.TRUE.equals(payload.get("resumed"))) {
            startData.put("resumed", true);
        }

        return startData;
    }

    private static @Nullable TaskExecutionDTO getTaskExecution(JobDTO jobDTO) {
        List<TaskExecutionDTO> taskExecutionDTOs = jobDTO.taskExecutions();

        return taskExecutionDTOs.isEmpty() ? null : taskExecutionDTOs.getFirst();
    }

    private void handleAgentEvent(String eventType, Map<?, ?> event) {
        Map<Object, Object> eventData = new LinkedHashMap<>(event);

        eventData.remove(AiAgentSseEventType.EVENT_TYPE);

        switch (eventType) {
            case AiAgentSseEventType.APPROVAL_REQUEST, AiAgentSseEventType.ASK_USER_QUESTION ->
                sendEvent(eventType, eventData);
            case AiAgentSseEventType.TOOL_EXECUTION -> {
                String output = Objects.toString(eventData.get("output"), null);

                if (countToolExecution(
                    eventData.get("toolName"), ClusterElementCallRecord.cap(output), 1) > 0) {

                    sendEvent(eventType, eventData);
                }
            }
            default -> sendEvent("stream", event);
        }
    }

    private void handleClusterElementCall(Map<?, ?> call) {
        String callId = String.valueOf(call.get("callId"));
        String callStatus = String.valueOf(call.get("callStatus"));

        if (callStatus.equals(ClusterElementCallRecord.Status.STARTED.name())) {
            startedCallInputs.put(callId, getInputs((String) call.get("input")));

            return;
        }

        Map<String, ?> inputs = startedCallInputs.remove(callId);
        Object toolName = call.get("toolName");

        if (toolName == null || !callStatus.equals(ClusterElementCallRecord.Status.COMPLETED.name()) ||
            startedCallInputs.containsKey(String.valueOf(call.get("parentCallId")))) {

            return;
        }

        Object output = call.get("output");

        if (countToolExecution(toolName, Objects.toString(output, null), -1) < 0) {
            Map<String, @Nullable Object> toolExecution = new LinkedHashMap<>();

            toolExecution.put("confidence", null);
            toolExecution.put("inputs", inputs == null ? Map.of() : inputs);
            toolExecution.put("output", output);
            toolExecution.put("reasoning", null);
            toolExecution.put("toolName", toolName);

            sendEvent(AiAgentSseEventType.TOOL_EXECUTION, toolExecution);
        }
    }

    private void handleResult(JobDTO jobDTO) {
        if (jobDTO.status() == Job.Status.STOPPED) {
            sendLastEvent("error", ABORTED_MESSAGE);
        } else if (streamErrorMessage != null) {
            sendLastEvent("error", streamErrorMessage);
        } else if (jobDTO.status() == Job.Status.COMPLETED) {
            sendLastEvent("result", getResult(jobDTO));
        } else {
            sendLastEvent("error", getErrorMessage(jobDTO));
        }
    }

    private void handleRunEvent(String event, Object payload) {
        switch (event) {
            case "start" -> sendEvent("start", getStartData((Map<?, ?>) payload));
            case AiAgentSseEventType.APPROVAL_REQUEST, AiAgentSseEventType.ASK_USER_QUESTION ->
                sendEvent(event, payload);
            case "suspended" -> sendLastEvent(event, payload);
            case "result" -> {
                WorkflowTestExecutionDTO workflowTestExecutionDTO = (WorkflowTestExecutionDTO) payload;

                handleResult(workflowTestExecutionDTO.job());
            }
            case "error" -> sendLastEvent(event, isCancelled() ? ABORTED_MESSAGE : payload);
            default -> {
                if (event.startsWith(CLUSTER_ELEMENT_EVENT_PREFIX)) {
                    handleClusterElementCall((Map<?, ?>) payload);
                }
            }
        }
    }

    private static boolean isAbortedEvent(String name, Object data) {
        return name.equals("error") && data.equals(ABORTED_MESSAGE);
    }

    private boolean isCancelled() {
        CompletableFuture<WorkflowTestExecutionDTO> currentFuture = future;

        return currentFuture != null && currentFuture.isCancelled();
    }

    private void sendEvent(String name, Object data) {
        try {
            sseEmitter.send(
                SseEmitter.event()
                    .name(name)
                    .data(data instanceof String ? JsonUtils.write(data) : data));
        } catch (Exception exception) {
            if (WARNED_EVENTS.contains(name) && !isAbortedEvent(name, data)) {
                log.warn("Failed to send SSE '{}' event", name, exception);
            } else if (log.isTraceEnabled()) {
                log.trace("Failed to send SSE '{}' event: {}", name, exception.getMessage(), exception);
            }
        }
    }

    private void sendLastEvent(String name, Object data) {
        ended = true;

        sendEvent(name, data);
    }

    private record ToolExecutionKey(String toolName, @Nullable String output) {
    }
}
