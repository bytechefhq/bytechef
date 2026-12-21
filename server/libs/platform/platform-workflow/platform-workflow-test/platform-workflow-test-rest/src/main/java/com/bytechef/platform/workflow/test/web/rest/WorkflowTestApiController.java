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

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.facade.TestRunResumeOutcome;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import com.bytechef.platform.workflow.test.util.TestAttachmentUtils;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.platform:}/internal")
@ConditionalOnCoordinator
public class WorkflowTestApiController implements WorkflowTestApi {

    private static final Logger log = LoggerFactory.getLogger(WorkflowTestApiController.class);

    private final Cache<String, SseEmitter> emitter = createCache();
    private final int maxPendingEvents;
    private final Cache<String, List<SseEmitter.SseEventBuilder>> pendingEvents = createCache();

    /**
     * The stream key of the resumed run of a job, by the key of the job. The first stream of a run uses the key of the
     * job itself and has no entry here.
     */
    private final Cache<String, String> resumedStreamKeys = createCache();
    private final Cache<String, CompletableFuture<WorkflowTestExecutionDTO>> workflowExecutions = createCache();
    private final TempFileStorage tempFileStorage;
    private final TestWorkflowExecutor testWorkflowExecutor;
    private final WorkflowService workflowService;

    @Autowired
    @SuppressFBWarnings("EI")
    public WorkflowTestApiController(
        TempFileStorage tempFileStorage, TestWorkflowExecutor testWorkflowExecutor,
        WorkflowService workflowService) {

        this(tempFileStorage, testWorkflowExecutor, workflowService, 100);
    }

    @SuppressFBWarnings("EI")
    public WorkflowTestApiController(
        TempFileStorage tempFileStorage, TestWorkflowExecutor testWorkflowExecutor,
        WorkflowService workflowService, int maxPendingEvents) {

        this.tempFileStorage = tempFileStorage;
        this.testWorkflowExecutor = testWorkflowExecutor;
        this.workflowService = workflowService;
        this.maxPendingEvents = Math.max(1, maxPendingEvents);
    }

    /**
     * Attaches a workflow test to the provided job identifier, enabling real-time streaming of workflow events to the
     * client via a Server-Sent Events (SSE) emitter.
     *
     * @param jobId the unique identifier of the job for which the workflow test is being attached
     * @return an {@link SseEmitter} instance that streams events such as start, error, and result to the client
     */
    @GetMapping(value = "/workflow-tests/{jobId}/attach", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @SuppressFBWarnings(
        value = "CRLF_INJECTION_LOGS",
        justification = "jobId is Long (no CRLF), exception messages sanitized with StringUtils.sanitize")
    public SseEmitter attachWorkflowTest(@PathVariable Long jobId) {
        final String key = getStreamKey(TenantCacheKeyUtils.getKey(jobId));
        final SseEmitter emitter = new SseEmitter(TimeUnit.MINUTES.toMillis(30));

        CompletableFuture<WorkflowTestExecutionDTO> future = workflowExecutions.getIfPresent(key);

        if (future == null) {
            List<SseEmitter.SseEventBuilder> bufferedEvents = pendingEvents.getIfPresent(key);

            if (bufferedEvents != null && !bufferedEvents.isEmpty()) {
                pendingEvents.invalidate(key);

                try {
                    for (SseEmitter.SseEventBuilder eventBuilder : bufferedEvents) {
                        try {
                            emitter.send(eventBuilder);
                        } catch (IOException exception) {
                            if (log.isTraceEnabled()) {
                                log.trace(
                                    "Failed to send buffered SSE event for job {}: {}", jobId,
                                    StringUtils.sanitize(exception.getMessage()), exception);
                            }

                            try {
                                emitter.send(createEvent("error", "Failed to deliver buffered events"));
                            } catch (IOException ioException) {
                                if (log.isTraceEnabled()) {
                                    log.trace(
                                        "Failed to send SSE error event for job {}: {}", jobId,
                                        StringUtils.sanitize(ioException.getMessage()), ioException);
                                }

                                break;
                            }
                        }
                    }
                } finally {
                    emitter.complete();
                }
            } else {
                if (bufferedEvents != null) {
                    pendingEvents.invalidate(key);
                }

                try {
                    emitter.send(createEvent("error", "Not running"));
                } catch (Exception exception) {
                    if (log.isTraceEnabled()) {
                        log.trace(exception.getMessage(), exception);
                    }
                } finally {
                    emitter.complete();
                }
            }

            return emitter;
        }

        registerEmitter(key, emitter);

        CompletableFuture.runAsync(() -> sendToEmitter(
            key, createEvent("start", Map.of("jobId", String.valueOf(jobId)))));

        return emitter;
    }

    /**
     * Resumes a paused workflow test and streams the rest of its events. The resumed run streams under its own key, so
     * the stream that paused can still end after this one is registered without closing it.
     *
     * @param jobId      the unique identifier of the paused workflow test job
     * @param resumeData the data the paused step resumes with
     * @return the stream of the resumed run, 410 when the run is not paused, 403 when the current user did not start
     *         it, or 400 when the job identifier is not a number
     */
    @PostMapping(
        value = "/workflow-tests/{jobId}/resume", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> resumeWorkflowTest(
        @PathVariable String jobId, @RequestBody Map<String, Object> resumeData) {

        if (!jobId.matches("\\d+")) {
            return ResponseEntity.badRequest()
                .build();
        }

        String key = TenantCacheKeyUtils.getKey(jobId);
        String streamKey = TenantCacheKeyUtils.getKey(jobId, UUID.randomUUID());
        SseEmitter emitter = new SseEmitter(TimeUnit.MINUTES.toMillis(30));

        registerEmitter(streamKey, emitter);

        TestRunResumeOutcome testRunResumeOutcome = null;

        try {
            testRunResumeOutcome = testWorkflowExecutor.resumeAsync(
                Long.parseLong(jobId), resumeData, jobKey -> new WebhookSseStreamBridge(streamKey),
                (jobKey, future) -> {
                    workflowExecutions.put(streamKey, future);
                    resumedStreamKeys.put(key, streamKey);
                },
                jobKey -> whenResumedStreamComplete(key, streamKey));
        } finally {
            if (testRunResumeOutcome != TestRunResumeOutcome.RESUMED) {
                whenResumedStreamComplete(key, streamKey);
            }
        }

        return switch (testRunResumeOutcome) {
            case RESUMED -> ResponseEntity.ok(emitter);
            case GONE -> ResponseEntity.status(HttpStatus.GONE)
                .build();
            case FORBIDDEN -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                .build();
        };
    }

    /**
     * Stops a running workflow test associated with the specified job ID. The method performs a best-effort attempt to
     * stop the test, invalidates associated resources, and notifies subscribers of the stop event.
     *
     * @param jobId The unique identifier of the workflow test job to stop.
     * @return A ResponseEntity with no content, indicating the stop operation has been processed.
     */
    @Override
    @PostMapping(value = "/workflow-tests/{jobId}/stop")
    public ResponseEntity<Void> stopWorkflowTest(@PathVariable String jobId) {
        if (!jobId.matches("\\d+")) {
            return ResponseEntity.badRequest()
                .build();
        }

        final String key = getStreamKey(TenantCacheKeyUtils.getKey(jobId));

        CompletableFuture<WorkflowTestExecutionDTO> future = workflowExecutions.getIfPresent(key);

        if (future != null && !future.isDone()) {
            future.cancel(true);
        } else {
            testWorkflowExecutor.stop(Long.parseLong(jobId));

            try {
                sendToEmitter(key, createEvent("error", "Aborted"));
            } finally {
                whenComplete(key);
            }
        }

        return ResponseEntity.ok()
            .build();
    }

    /**
     * Initiates a test execution for a specified workflow and returns an {@code SseEmitter} to stream real-time events
     * related to the workflow testing process, such as the start, results, or errors.
     *
     * @param id                  the identifier of the workflow to test
     * @param environmentId       the identifier of the environment in which the test is to be run
     * @param testWorkflowRequest an optional request object containing inputs for the test execution and the name of
     *                            the trigger to start from; if null or missing inputs, defaults will be applied, and
     *                            without a trigger name the first trigger is used. With {@code pausable} set to true, a
     *                            step that suspends the run pauses it until it is resumed
     * @return an {@code SseEmitter} to stream events related to the workflow testing process
     */
    @PostMapping(
        value = "/workflows/{id}/tests", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter startWorkflowTest(
        @PathVariable String id, @RequestParam("environmentId") Long environmentId,
        @Nullable @RequestBody TestWorkflowRequest testWorkflowRequest) {

        Map<String, Object> inputs = getInputs(testWorkflowRequest);

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflowService.getWorkflow(id));

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            String triggerName = workflowTrigger.getName();

            if (inputs.containsKey(triggerName)) {
                Map<String, Object> triggerInputs = MapUtils.getRequiredMap(
                    inputs, triggerName, new TypeReference<>() {});

                if (triggerInputs.containsKey("attachments")) {
                    try {
                        triggerInputs.put(
                            "attachments", TestAttachmentUtils.getFileEntries(tempFileStorage, triggerInputs));
                    } catch (Exception exception) {
                        throw new IllegalArgumentException("Failed to process test attachments", exception);
                    }
                } else {
                    triggerInputs.put("attachments", List.of());
                }

                inputs.put(triggerName, triggerInputs);
            }
        }

        SseEmitter emitter = new SseEmitter(TimeUnit.MINUTES.toMillis(30));

        testWorkflowExecutor.executeAsync(
            id, inputs, testWorkflowRequest == null ? null : testWorkflowRequest.triggerName(), environmentId,
            (key) -> registerEmitter(key, emitter), WebhookSseStreamBridge::new, workflowExecutions::put,
            this::whenComplete,
            testWorkflowRequest != null && Boolean.TRUE.equals(testWorkflowRequest.pausable()));

        return emitter;
    }

    private static Map<String, Object> getInputs(@Nullable TestWorkflowRequest testWorkflowRequest) {
        return (testWorkflowRequest != null && testWorkflowRequest.inputs() != null)
            ? testWorkflowRequest.inputs() : Map.of();
    }

    private void completeAndClearEmitter(String key) {
        SseEmitter emitter = this.emitter.getIfPresent(key);

        if (emitter != null) {
            this.emitter.invalidate(key);

            try {
                emitter.complete();
            } catch (Exception exception) {
                if (log.isTraceEnabled()) {
                    log.trace(exception.getMessage(), exception);
                }
            }
        }
    }

    private static <K, V> Cache<K, V> createCache() {
        return Caffeine.newBuilder()
            .expireAfterAccess(10, TimeUnit.MINUTES)
            .maximumSize(1000)
            .build();
    }

    private SseEmitter.SseEventBuilder createEvent(String name, Object data) {
        return SseEmitter.event()
            .name(name)
            .data(data instanceof String ? JsonUtils.write(data) : data);
    }

    private String getStreamKey(String key) {
        String resumedStreamKey = resumedStreamKeys.getIfPresent(key);

        return resumedStreamKey == null ? key : resumedStreamKey;
    }

    private void registerEmitter(String key, SseEmitter emitter) {
        this.emitter.put(key, emitter);

        List<SseEmitter.SseEventBuilder> bufferedEvents = pendingEvents.getIfPresent(key);

        if (bufferedEvents != null) {
            pendingEvents.invalidate(key);

            for (SseEmitter.SseEventBuilder eventBuilder : bufferedEvents) {
                sendToEmitter(key, eventBuilder);
            }
        }
    }

    private void sendToEmitter(String key, SseEmitter.SseEventBuilder event) {
        sendToEmitter(key, event, false);
    }

    private void sendToEmitter(String key, SseEmitter.SseEventBuilder event, boolean warnOnFailure) {
        SseEmitter emitter = this.emitter.getIfPresent(key);

        if (emitter == null) {
            List<SseEmitter.SseEventBuilder> sseEventBuilders = Objects.requireNonNull(
                pendingEvents.get(key, k -> new ArrayList<>()));

            if (sseEventBuilders.size() >= maxPendingEvents) {
                sseEventBuilders.removeFirst();
            }

            sseEventBuilders.add(event);

            return;
        }

        try {
            emitter.send(event);
        } catch (Exception exception) {
            if (warnOnFailure) {
                log.warn("Failed to send an SSE event for {}", key, exception);
            } else if (log.isTraceEnabled()) {
                log.trace(exception.getMessage(), exception);
            }

            this.emitter.invalidate(key);
        }
    }

    private void whenComplete(String key) {
        workflowExecutions.invalidate(key);
        pendingEvents.invalidate(key);
        completeAndClearEmitter(key);
    }

    private void whenResumedStreamComplete(String key, String streamKey) {
        ConcurrentMap<String, String> resumedStreamKeyMap = resumedStreamKeys.asMap();

        resumedStreamKeyMap.remove(key, streamKey);

        whenComplete(streamKey);
    }

    @SuppressFBWarnings("EI")
    public record TestWorkflowRequest(
        @Nullable Map<String, Object> inputs, @Nullable String triggerName, @Nullable Boolean pausable) {
    }

    /**
     * Bridge that broadcasts streamed payloads to all currently attached SSE clients for this job key.
     */
    private class WebhookSseStreamBridge implements SseStreamBridge {

        private final String key;

        private WebhookSseStreamBridge(String key) {
            this.key = key;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void onEvent(Object payload) {
            if (payload instanceof Map<?, ?> map) {
                if (map.get(AiAgentSseEventType.EVENT_TYPE) instanceof String eventType) {
                    Map<String, Object> eventData = new LinkedHashMap<>((Map<String, Object>) map);

                    eventData.remove(AiAgentSseEventType.EVENT_TYPE);

                    sendToEmitter(
                        key, createEvent(eventType, eventData),
                        AiAgentSseEventType.ASK_USER_QUESTION.equals(eventType));

                    return;
                }

                if (map.containsKey("event")) {
                    String event = (String) map.get("event");
                    Object data = map.entrySet()
                        .stream()
                        .filter(entry -> !"event".equals(entry.getKey()))
                        .findFirst()
                        .map(Map.Entry::getValue)
                        .orElse(null);

                    sendToEmitter(key, createEvent(event, data));

                    return;
                }
            }

            sendToEmitter(key, createEvent("stream", payload));
        }

        @Override
        public void onComplete() {
            // do not complete overall SSE; a single action stream completion should not close the job stream
        }
    }
}
