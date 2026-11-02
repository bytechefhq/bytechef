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

import static com.bytechef.platform.workflow.test.dto.TaskStatusEventDTO.Status.COMPLETED;
import static com.bytechef.platform.workflow.test.dto.TaskStatusEventDTO.Status.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.test.dto.ExecutionErrorEventDTO;
import com.bytechef.platform.workflow.test.dto.JobStatusEventDTO;
import com.bytechef.platform.workflow.test.dto.TaskStatusEventDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.facade.TestRunResumeOutcome;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import com.bytechef.platform.workflow.test.web.rest.model.WorkflowTestExecutionModel;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.github.benmanes.caffeine.cache.Cache;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockReset;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@WebMvcTest(value = WorkflowTestApiController.class)
class WorkflowTestApiControllerIntTest {

    private static final String TOO_LONG_JOB_ID = "99999999999999999999";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EditorTempFileStorage editorTempFileStorage;

    @MockitoBean
    private TestWorkflowExecutor testWorkflowExecutor;

    @MockitoBean
    private WorkflowService workflowService;

    @Autowired
    private WorkflowTestApiController controller;

    @BeforeEach
    public void beforeEach() {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getExtensions(anyString(), any(), any())).thenReturn(List.of());
        when(workflowService.getWorkflow(anyString())).thenReturn(workflow);
    }

    @Test
    void testStartStoresTheAttachmentsWhereTheTestRunReadsThem() throws Exception {
        FileEntry fileEntry = new FileEntry("note.txt", "base64://note");
        Workflow workflow = mock(Workflow.class);

        when(editorTempFileStorage.storeFileContent("note.txt", "Hello from a file")).thenReturn(fileEntry);
        when(workflow.getExtensions(anyString(), any(), any()))
            .thenReturn(List.of(new WorkflowTrigger(Map.of("name", "trigger_1", "type", "chat/v1/newChatRequest"))));
        when(workflowService.getWorkflow("wf-attachments")).thenReturn(workflow);

        mockMvc.perform(
            post("/internal/workflows/{id}/tests", "wf-attachments")
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content(
                    """
                        {"inputs": {"trigger_1": {"attachments": [{
                            "contentType": "text/plain", "name": "note.txt",
                            "content": [{"text": "<attachment name=note.txt>Hello from a file</attachment>"}]
                        }]}}}
                        """))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted());

        verify(testWorkflowExecutor).executeAsync(
            eq("wf-attachments"), eq(Map.of("trigger_1", Map.of("attachments", List.of(fileEntry)))), any(), eq(1L),
            any(), any(), any(), any(), eq(false));
    }

    @Test
    void testStartStreamPassesTriggerNameToExecutor() throws Exception {
        mockMvc.perform(
            post("/internal/workflows/{id}/tests", "wf-trigger")
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{\"triggerName\": \"trigger_2\"}"))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted());

        verify(testWorkflowExecutor).executeAsync(
            eq("wf-trigger"), any(), eq("trigger_2"), eq(1L), any(), any(), any(), any(), eq(false));
    }

    @Test
    void testStartStreamWithoutTriggerNamePassesNullToExecutor() throws Exception {
        mockMvc.perform(
            post("/internal/workflows/{id}/tests", "wf-no-trigger")
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted());

        verify(testWorkflowExecutor).executeAsync(
            eq("wf-no-trigger"), any(), isNull(), eq(1L), any(), any(), any(), any(), eq(false));
    }

    @Test
    void testStartStreamEmitsStartAndResult() throws Exception {
        doAnswer(inv -> {
            Consumer<String> afterStartCallback = inv.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = inv.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback = inv.getArgument(6);
            Consumer<String> whenCompleteCallback = inv.getArgument(7);

            String key = "test-key";

            afterStartCallback.accept(key);

            SseStreamBridge bridge = sseStreamBridgeFactory.apply(key);

            CompletableFuture<WorkflowTestExecutionDTO> future = CompletableFuture.completedFuture(
                new WorkflowTestExecutionDTO(new JobDTO(new Job()), null));

            afterFutureCallback.accept(key, future);
            bridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", "123")));
            bridge.onEvent(
                Map.of("event", "result", "payload", new WorkflowTestExecutionDTO(new JobDTO(new Job()), null)));
            whenCompleteCallback.accept(key);

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq("wf-1"), any(), any(), eq(1L), any(), any(), any(), any(), eq(false));

        var mvcResult = mockMvc.perform(
            post("/internal/workflows/{id}/tests", "wf-1")
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();

        mvcResult.getAsyncResult(10000);

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());

        MockHttpServletResponse response = mvcResult.getResponse();

        String body = response.getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).contains("event:start");
        assertThat(body).contains("\"jobId\":\"123\"");
        assertThat(body).contains("event:result");
    }

    @Test
    void testStartStreamSendsEventTypeAsNamedEventWithoutDiscriminator() throws Exception {
        doAnswer(inv -> {
            Consumer<String> afterStartCallback = inv.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = inv.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback = inv.getArgument(6);
            Consumer<String> whenCompleteCallback = inv.getArgument(7);

            String key = "test-key-event-type";

            afterStartCallback.accept(key);

            SseStreamBridge bridge = sseStreamBridgeFactory.apply(key);

            CompletableFuture<WorkflowTestExecutionDTO> future = CompletableFuture.completedFuture(
                new WorkflowTestExecutionDTO(new JobDTO(new Job()), null));

            afterFutureCallback.accept(key, future);
            bridge.onEvent(
                Map.of(
                    AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.ASK_USER_QUESTION,
                    "questions", List.of(Map.of("question", "Which library?")),
                    "resumeUrl", "https://example.com/api/job/resume/abc"));
            bridge.onEvent(Map.of(AiAgentSseEventType.EVENT_TYPE, 42, "text", "non-string-event-type"));
            whenCompleteCallback.accept(key);

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq("wf-event-type"), any(), any(), eq(1L), any(), any(), any(), any(), eq(false));

        MvcResult mvcResult = mockMvc.perform(
            post("/internal/workflows/{id}/tests", "wf-event-type")
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();

        mvcResult.getAsyncResult(10000);

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());

        MockHttpServletResponse response = mvcResult.getResponse();

        String body = response.getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).contains("event:" + AiAgentSseEventType.ASK_USER_QUESTION);
        assertThat(body).contains("\"resumeUrl\":\"https://example.com/api/job/resume/abc\"");
        assertThat(body).contains("Which library?");
        assertThat(body).contains("event:stream");
        assertThat(body).contains("non-string-event-type");
        assertThat(body).doesNotContain("\"" + AiAgentSseEventType.EVENT_TYPE + "\":\"");
    }

    @Test
    void testStopAbortsActiveStreamAndInvokesFacade() throws Exception {
        long jobId = 456L;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> keyRef = new AtomicReference<>();

        doAnswer(inv -> {
            Consumer<String> afterStartCallback = inv.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = inv.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback = inv.getArgument(6);
            Consumer<String> whenCompleteCallback = inv.getArgument(7);

            String key = "test-key-" + jobId;

            keyRef.set(key);

            afterStartCallback.accept(key);

            SseStreamBridge bridge = sseStreamBridgeFactory.apply(key);

            CompletableFuture<WorkflowTestExecutionDTO> future = CompletableFuture.supplyAsync(() -> {
                try {
                    latch.await(1, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }

                return new WorkflowTestExecutionDTO(new JobDTO(new Job()), null);
            });

            future.whenComplete((result, throwable) -> whenCompleteCallback.accept(key));
            afterFutureCallback.accept(key, future);
            bridge.onEvent(Map.of("event", "start", "jobId", String.valueOf(jobId)));

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq("wf-2"), any(), any(), eq(1L), any(), any(), any(), any(), eq(false));

        CompletableFuture<MvcResult> startFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return mockMvc.perform(
                    post("/internal/workflows/{id}/tests", "wf-2")
                        .queryParam("environmentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        Duration duration = Duration.ofMillis(50);

        Thread.sleep(duration.toMillis());

        mockMvc.perform(post("/internal/workflow-tests/{jobId}/stop", jobId))
            .andExpect(status().isOk());

        Thread.sleep(duration.toMillis());

        latch.countDown();

        MvcResult mvcResult = startFuture.get(10, TimeUnit.SECONDS);

        mvcResult.getAsyncResult(10000);

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());

        String bodyAfterStop = mvcResult.getResponse()
            .getContentAsString(StandardCharsets.UTF_8);

        String captured = normalizeSse(bodyAfterStop);

        assertThat(captured).contains("event:");

        verify(testWorkflowExecutor, times(1)).stop(eq(jobId));
    }

    @Test
    void testStopWorkflowTestWithUndefinedJobId() throws Exception {
        mockMvc.perform(
            post("/internal/workflow-tests/{jobId}/stop", "undefined"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void testStopRejectsAJobIdTooLongForALong() throws Exception {
        mockMvc.perform(
            post("/internal/workflow-tests/{jobId}/stop", TOO_LONG_JOB_ID))
            .andExpect(status().isBadRequest());

        verify(testWorkflowExecutor, never()).stop(anyLong());
    }

    @Test
    void testAttachWhenNotRunningEmitsErrorNotRunning() throws Exception {
        var mvcResult = mockMvc.perform(get("/internal/workflow-tests/{jobId}/attach", 999L)
            .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        String body = response.getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).contains("event:error");
        assertThat(body).contains("Not running");
    }

    @Test
    void testListenerForwardingEmitsJobTaskAndErrorEvents() throws Exception {
        long jobId = 777L;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<SseStreamBridge> bridgeRef = new AtomicReference<>();

        doAnswer(inv -> {
            Consumer<String> afterStartCallback = inv.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = inv.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback = inv.getArgument(6);
            Consumer<String> whenCompleteCallback = inv.getArgument(7);

            String key = "test-key-" + jobId;

            afterStartCallback.accept(key);

            SseStreamBridge bridge = sseStreamBridgeFactory.apply(key);

            bridgeRef.set(bridge);

            CompletableFuture<WorkflowTestExecutionDTO> future = CompletableFuture.supplyAsync(() -> {
                try {
                    latch.await(1, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }

                return new WorkflowTestExecutionDTO(new JobDTO(new Job()), null);
            });

            future.whenComplete((result, throwable) -> whenCompleteCallback.accept(key));
            afterFutureCallback.accept(key, future);
            bridge.onEvent(Map.of("event", "start", "jobId", String.valueOf(jobId)));

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq("wf-3"), any(), any(), eq(1L), any(), any(), any(), any(), eq(false));

        CompletableFuture<MvcResult> startFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return mockMvc.perform(
                    post("/internal/workflows/{id}/tests", "wf-3")
                        .queryParam("environmentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        for (int i = 0; i < 10; i++) {
            if (bridgeRef.get() != null) {
                break;
            }

            Thread.sleep(50);
        }

        SseStreamBridge sseStreamBridge = bridgeRef.get();

        assertThat(sseStreamBridge).isNotNull();

        sseStreamBridge
            .onEvent(Map.of("event", "job", "payload", new JobStatusEventDTO(jobId, "STARTED", Instant.now())));
        sseStreamBridge.onEvent(Map.of("event", "task", "payload",
            new TaskStatusEventDTO(jobId, 1L, STARTED, null, null, Instant.now(), null)));
        sseStreamBridge.onEvent(Map.of("event", "task", "payload",
            new TaskStatusEventDTO(jobId, 1L, COMPLETED, "t", "type", null, Instant.now())));
        sseStreamBridge.onEvent(Map.of("event", "error", "payload", new ExecutionErrorEventDTO(jobId, "Oops")));
        sseStreamBridge.onEvent("Chunk 1");

        Duration duration = Duration.ofMillis(50);

        Thread.sleep(duration.toMillis());

        latch.countDown();

        MvcResult mvcResult = startFuture.get(3, TimeUnit.SECONDS);

        mvcResult.getAsyncResult(10000);

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());

        String finalBody = mvcResult.getResponse()
            .getContentAsString(StandardCharsets.UTF_8);

        String captured = normalizeSse(finalBody);

        assertThat(captured).contains("event:");
        assertThat(captured).contains("\"Chunk 1\"");
    }

    @Test
    void testPendingEventsBoundedAndFlushedOnAttach() throws Exception {
        long jobId = 888L;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> actualKeyRef = new AtomicReference<>();

        doAnswer(inv -> {
            Consumer<String> afterStartCallback = inv.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = inv.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback = inv.getArgument(6);
            Consumer<String> whenCompleteCallback = inv.getArgument(7);

            String key = String.valueOf(jobId);

            actualKeyRef.set(key);

            afterStartCallback.accept(key);

            SseStreamBridge actualBridge = sseStreamBridgeFactory.apply(key);

            CompletableFuture<WorkflowTestExecutionDTO> future = CompletableFuture.supplyAsync(() -> {
                try {
                    latch.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }

                return new WorkflowTestExecutionDTO(new JobDTO(new Job()), null);
            });

            future.whenComplete((result, throwable) -> whenCompleteCallback.accept(key));
            actualBridge.onEvent(Map.of("event", "start", "jobId", String.valueOf(jobId)));
            afterFutureCallback.accept(key, future);

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq("wf-4"), any(), any(), eq(1L), any(), any(), any(), any(), eq(false));

        CompletableFuture<Void> startFuture = CompletableFuture.runAsync(() -> {
            try {
                mockMvc.perform(
                    post("/internal/workflows/{id}/tests", "wf-4")
                        .queryParam("environmentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{}"))
                    .andExpect(status().isOk());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        Duration duration = Duration.ofMillis(150);

        Thread.sleep(duration.toMillis());

        String key = waitForRunKey(String.valueOf(jobId));

        Object emitter = ReflectionTestUtils.getField(controller, "emitter");

        assertThat(emitter).isNotNull();

        if (emitter instanceof Cache<?, ?> cache) {
            @SuppressWarnings("unchecked")
            Cache<String, SseEmitter> emitterCache = (Cache<String, SseEmitter>) cache;

            emitterCache.invalidate(key);
        } else if (emitter instanceof ConcurrentMap<?, ?>) {
            @SuppressWarnings("unchecked")
            ConcurrentMap<String, SseEmitter> emitterMap = (ConcurrentMap<String, SseEmitter>) emitter;

            emitterMap.remove(key);
        }

        for (int i = 1; i <= 5; i++) {
            SseEmitter.SseEventBuilder eventBuilder = SseEmitter.event()
                .name("log")
                .data("B" + i);

            ReflectionTestUtils.invokeMethod(controller, "sendToEmitter", key, eventBuilder);
        }

        Object pendingEvents = ReflectionTestUtils.getField(controller, "pendingEvents");

        assertThat(pendingEvents).isNotNull();

        List<SseEmitter.SseEventBuilder> eventBuilders = null;

        if (pendingEvents instanceof Cache<?, ?> cache) {
            @SuppressWarnings("unchecked")
            Cache<String, List<SseEmitter.SseEventBuilder>> c = (Cache<String, List<SseEmitter.SseEventBuilder>>) cache;

            eventBuilders = c.getIfPresent(key);
        } else if (pendingEvents instanceof ConcurrentMap<?, ?>) {
            @SuppressWarnings("unchecked")
            ConcurrentMap<String, List<SseEmitter.SseEventBuilder>> m =
                (ConcurrentMap<String, List<SseEmitter.SseEventBuilder>>) pendingEvents;

            eventBuilders = m.get(key);
        }
        assertThat(eventBuilders).hasSize(3);

        var attachResult = mockMvc.perform(get("/internal/workflow-tests/{key}/attach", key)
            .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk())
            .andReturn();

        latch.countDown();

        MockHttpServletResponse response = attachResult.getResponse();

        String body = response.getContentAsString(StandardCharsets.UTF_8);

        String normalized = normalizeSse(body);

        assertThat(normalized).isNotEmpty();

        startFuture.get(3, TimeUnit.SECONDS);
    }

    @Test
    void testPendingEventsClearedOnStop() throws Exception {
        long jobId = 889L;
        String key = TenantCacheKeyUtils.getKey(String.valueOf(jobId));
        CountDownLatch latch = new CountDownLatch(1);

        doAnswer(inv -> {
            Consumer<String> afterStartCallback = inv.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = inv.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback = inv.getArgument(6);
            Consumer<String> whenCompleteCallback = inv.getArgument(7);

            afterStartCallback.accept(key);

            SseStreamBridge bridge = sseStreamBridgeFactory.apply(key);

            bridge.onEvent(Map.of("event", "start", "jobId", String.valueOf(jobId)));

            CompletableFuture<WorkflowTestExecutionDTO> future = CompletableFuture.supplyAsync(() -> {
                try {
                    latch.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }

                return new WorkflowTestExecutionDTO(new JobDTO(new Job()), null);
            });

            future.whenComplete((result, throwable) -> whenCompleteCallback.accept(key));
            afterFutureCallback.accept(key, future);

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq("wf-5"), any(), any(), eq(1L), any(), any(), any(), any(), eq(false));

        CompletableFuture<Void> startFuture = CompletableFuture.runAsync(() -> {
            try {
                mockMvc.perform(
                    post("/internal/workflows/{id}/tests", "wf-5")
                        .queryParam("environmentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{}"))
                    .andExpect(status().isOk());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        @SuppressWarnings("unchecked")
        Cache<String, CompletableFuture<WorkflowTestExecutionDTO>> workflowExecutions =
            (Cache<String, CompletableFuture<WorkflowTestExecutionDTO>>) ReflectionTestUtils.getField(
                controller, "workflowExecutions");
        @SuppressWarnings("unchecked")
        Cache<String, SseEmitter> emitters = (Cache<String, SseEmitter>) ReflectionTestUtils.getField(
            controller, "emitter");
        @SuppressWarnings("unchecked")
        Cache<String, List<SseEmitter.SseEventBuilder>> pendingEvents =
            (Cache<String, List<SseEmitter.SseEventBuilder>>) ReflectionTestUtils.getField(
                controller, "pendingEvents");

        assertThat(workflowExecutions).isNotNull();
        assertThat(emitters).isNotNull();
        assertThat(pendingEvents).isNotNull();

        await().atMost(Duration.ofSeconds(5))
            .until(() -> workflowExecutions.getIfPresent(key) != null);

        emitters.invalidate(key);

        ReflectionTestUtils.invokeMethod(
            controller, "sendToEmitter", key, SseEmitter.event()
                .name("log")
                .data("X1"));

        assertThat(pendingEvents.getIfPresent(key)).hasSize(1);

        mockMvc.perform(post("/internal/workflow-tests/{jobId}/stop", jobId))
            .andExpect(status().isOk());

        assertThat(pendingEvents.getIfPresent(key)).isNull();
        assertThat(workflowExecutions.getIfPresent(key)).isNull();

        latch.countDown();
        startFuture.get(3, TimeUnit.SECONDS);
    }

    private static String normalizeSse(String body) {
        if (body == null || body.isEmpty()) {
            return body;
        }

        return body.replaceAll("(?m)^(event:)(\\s*)", "$1 ");
    }

    @Configuration
    public static class WorkflowTestApiControllerTestConfiguration {

        @Bean
        Converter<WorkflowTestExecutionDTO, WorkflowTestExecutionModel> workflowTestExecutionDtoToModelConverter() {
            return source -> new WorkflowTestExecutionModel();
        }

        @Bean
        WorkflowTestApiController workflowTestApiController(
            EditorTempFileStorage editorTempFileStorage, TestWorkflowExecutor testWorkflowExecutor,
            WorkflowService workflowService) {

            return new WorkflowTestApiController(editorTempFileStorage, testWorkflowExecutor, workflowService, 3);
        }
    }

    @Test
    void testFutureCancellationMechanism() throws Exception {
        long jobId = 999L;
        CountDownLatch executionStarted = new CountDownLatch(1);
        CountDownLatch futureRegistered = new CountDownLatch(1);
        CountDownLatch allowCancellation = new CountDownLatch(1);
        AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> futureRef = new AtomicReference<>();

        doAnswer(inv -> {
            Consumer<String> afterStartCallback = inv.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = inv.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback = inv.getArgument(6);
            Consumer<String> whenCompleteCallback = inv.getArgument(7);

            String key = "test-key-" + jobId;

            afterStartCallback.accept(key);

            SseStreamBridge bridge = sseStreamBridgeFactory.apply(key);

            CompletableFuture<WorkflowTestExecutionDTO> future = CompletableFuture.supplyAsync(() -> {
                executionStarted.countDown();

                try {
                    allowCancellation.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                }

                return new WorkflowTestExecutionDTO(new JobDTO(new Job()), null);
            });

            future.whenComplete((result, throwable) -> {
                if (throwable instanceof CancellationException) {
                    bridge.onEvent(Map.of("event", "error", "payload", "Cancelled"));
                }

                whenCompleteCallback.accept(key);
            });

            futureRef.set(future);
            futureRegistered.countDown();
            afterFutureCallback.accept(key, future);
            bridge.onEvent(Map.of("event", "start", "jobId", String.valueOf(jobId)));

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq("wf-cancel-test"), any(), any(), eq(1L), any(), any(), any(), any(), eq(false));

        CompletableFuture<MvcResult> startFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return mockMvc.perform(
                    post("/internal/workflows/{id}/tests", "wf-cancel-test")
                        .queryParam("environmentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        boolean registered = futureRegistered.await(5, TimeUnit.SECONDS);

        assertThat(registered).isTrue();

        boolean started = executionStarted.await(5, TimeUnit.SECONDS);

        assertThat(started).isTrue();

        CompletableFuture<WorkflowTestExecutionDTO> future = futureRef.get();

        assertThat(future).isNotNull();

        boolean cancelled = future.cancel(true);

        assertThat(cancelled).isTrue();

        allowCancellation.countDown();

        Thread.sleep(Duration.ofMillis(200)
            .toMillis());

        startFuture.get(5, TimeUnit.SECONDS);

        assertThat(future.isCancelled()).isTrue();
    }

    private String waitForRunKey(String expectedKey) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 1000;

        while (System.currentTimeMillis() < deadline) {
            @SuppressWarnings("unchecked")
            Cache<String, CompletableFuture<WorkflowTestExecutionModel>> workflowExecutions =
                (Cache<String, CompletableFuture<WorkflowTestExecutionModel>>) ReflectionTestUtils.getField(
                    controller, "workflowExecutions");

            if (workflowExecutions != null && workflowExecutions.getIfPresent(expectedKey) != null) {
                return expectedKey;
            }

            Thread.sleep(10);
        }

        throw new AssertionError("Run key not available in time");
    }

    @Test
    void testStartPassesPausable() throws Exception {
        mockMvc.perform(
            post("/internal/workflows/{id}/tests", "wf-pausable")
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{\"pausable\": true}"))
            .andExpect(status().isOk());

        verify(testWorkflowExecutor).executeAsync(
            eq("wf-pausable"), any(), isNull(), eq(1L), any(), any(), any(), any(), eq(true));

        mockMvc.perform(
            post("/internal/workflows/{id}/tests", "wf-no-body")
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        verify(testWorkflowExecutor).executeAsync(
            eq("wf-no-body"), any(), isNull(), eq(1L), any(), any(), any(), any(), eq(false));
    }

    @Test
    void testResumeStreamsWhenResumed() throws Exception {
        long jobId = 1001L;

        TestStream resumeStream = resumeRun(jobId);

        MvcResult mvcResult = resumeStream.mvcResult();

        assertThat(getBody(mvcResult)).contains("event:start", "\"resumed\":true");

        resumeStream.send("task");

        assertThat(getBody(mvcResult)).contains("event:task");

        resumeStream.send("result");
        resumeStream.complete();

        mvcResult.getAsyncResult(5000);

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));

        assertThat(getBody(mvcResult)).contains("event:result");
        assertNoStreamRegistered(jobId);

        verify(testWorkflowExecutor).resumeAsync(eq(jobId), eq(Map.of("approved", true)), any(), any(), any());
    }

    @Test
    void testResumeAnswersGone() throws Exception {
        testResumeRefused(1002L, TestRunResumeOutcome.GONE, 410, content().string(""));
    }

    @Test
    void testResumeNamesTheOwnershipRefusal() throws Exception {
        testResumeRefused(
            1003L, TestRunResumeOutcome.FORBIDDEN, 403, content().contentType(MediaType.APPLICATION_PROBLEM_JSON),
            jsonPath("$.errorCode").value("TEST_RUN_OWNER_REQUIRED"),
            jsonPath("$.title").value("Test run owner required"),
            jsonPath("$.detail").value("Only the person who started this test run can answer it."));
    }

    @Test
    void testResumeNamesTheMissingApprovalInput() throws Exception {
        long jobId = 1014L;

        TestStream firstStream = startRun(jobId);

        doThrow(new ApprovalInputException(List.of("'Reason' is required"))).when(testWorkflowExecutor)
            .resumeAsync(eq(jobId), any(), any(), any(), any());

        performResume(jobId)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value("INVALID_APPROVAL_INPUT"))
            .andExpect(jsonPath("$.detail").value("The approval form is incomplete: 'Reason' is required."))
            .andExpect(jsonPath("$.errors[0]").value("'Reason' is required"));

        assertOnlyFirstStreamRegistered(firstStream);
    }

    @Test
    void testResumeRejectsANonNumericJobId() throws Exception {
        performResume("undefined")
            .andExpect(status().isBadRequest());

        verify(testWorkflowExecutor, never()).resumeAsync(anyLong(), any(), any(), any(), any());
    }

    @Test
    void testResumeRejectsAJobIdTooLongForALong() throws Exception {
        performResume(TOO_LONG_JOB_ID)
            .andExpect(status().isBadRequest());

        verify(testWorkflowExecutor, never()).resumeAsync(anyLong(), any(), any(), any(), any());
    }

    @Test
    void testResumeThatThrowsLeavesTheFirstStreamRegistered() throws Exception {
        long jobId = 1004L;

        TestStream firstStream = startRun(jobId);

        doAnswer(invocation -> {
            Function<String, SseStreamBridge> sseStreamBridgeFactory = invocation.getArgument(2);

            SseStreamBridge sseStreamBridge = sseStreamBridgeFactory.apply(firstStream.key());

            sseStreamBridge.onEvent(getEvent("start", jobId));

            throw new IllegalStateException("Resume failed");
        }).when(testWorkflowExecutor)
            .resumeAsync(eq(jobId), any(), any(), any(), any());

        assertThatThrownBy(() -> performResume(jobId)).hasRootCauseMessage("Resume failed");

        assertOnlyFirstStreamRegistered(firstStream);
    }

    @Test
    void testFirstStreamCompletionLeavesTheResumeEmitterOpen() throws Exception {
        long jobId = 1005L;

        TestStream firstStream = startRun(jobId);
        TestStream resumeStream = resumeRun(jobId);

        firstStream.send("suspended");
        firstStream.complete();

        MvcResult firstMvcResult = firstStream.mvcResult();

        firstMvcResult.getAsyncResult(5000);

        assertThat(getBody(firstMvcResult)).contains("event:suspended");

        resumeStream.send("task");

        assertThat(getBody(resumeStream.mvcResult()))
            .contains("event:task")
            .doesNotContain("event:suspended");

        performStop(jobId);

        assertThat(resumeStream.future()).isCancelled();
        assertThat(firstStream.future()).isNotCancelled();

        verify(testWorkflowExecutor, never()).stop(jobId);
    }

    @Test
    void testAttachWhileRunningTakesOverTheFirstStream() throws Exception {
        long jobId = 1006L;

        TestStream firstStream = startRun(jobId);

        MvcResult attachMvcResult = performAttach(jobId);

        firstStream.send("suspended");
        firstStream.complete();

        attachMvcResult.getAsyncResult(5000);

        assertThat(getBody(attachMvcResult)).contains("event:suspended");
    }

    @Test
    void testAttachAfterResumeReachesTheResumedStream() throws Exception {
        long jobId = 1007L;

        TestStream firstStream = startRun(jobId);
        TestStream resumeStream = resumeRun(jobId);

        MvcResult attachMvcResult = performAttach(jobId);

        firstStream.send("suspended");
        firstStream.complete();
        resumeStream.send("result");
        resumeStream.complete();

        attachMvcResult.getAsyncResult(5000);

        assertThat(getBody(attachMvcResult))
            .contains("event:result")
            .doesNotContain("event:suspended");
    }

    @Test
    void testStopWhilePausedReachesTheExecutor() throws Exception {
        long jobId = 1008L;

        TestStream firstStream = startRun(jobId);

        firstStream.complete();

        performStop(jobId);

        verify(testWorkflowExecutor).stop(jobId);

        TestStream resumeStream = resumeRun(jobId);

        resumeStream.complete();

        performStop(jobId);

        verify(testWorkflowExecutor, times(2)).stop(jobId);
        assertThat(resumeStream.future()).isNotCancelled();
    }

    @Test
    void testStopOfARunThatEndsDuringTheCancelReachesTheExecutor() throws Exception {
        long jobId = 1012L;

        TestStream testStream = startRun(jobId, new CompletableFuture<>() {

            @Override
            public boolean cancel(boolean mayInterruptIfRunning) {
                complete(null);

                return super.cancel(mayInterruptIfRunning);
            }
        });

        performStop(jobId);

        verify(testWorkflowExecutor).stop(jobId);
        assertThat(testStream.future()).isNotCancelled();
        assertNoStreamRegistered(jobId);
    }

    @Test
    void testStopOfARunningRunSendsOneError() throws Exception {
        long jobId = 1013L;

        TestStream testStream = startRun(jobId);
        CompletableFuture<WorkflowTestExecutionDTO> future = testStream.future();
        SseStreamBridge sseStreamBridge = testStream.sseStreamBridge();

        future.whenComplete(
            (result, throwable) -> sseStreamBridge.onEvent(Map.of("event", "error", "payload", "Aborted")));

        performStop(jobId);

        assertThat(StringUtils.countMatches(getBody(testStream.mvcResult()), "event:error")).isEqualTo(1);
        verify(testWorkflowExecutor, never()).stop(jobId);
    }

    @Test
    void testLosingResumeLeavesTheWinningStreamRegistered() throws Exception {
        long jobId = 1009L;

        TestStream resumeStream = resumeRun(jobId);

        doReturn(TestRunResumeOutcome.GONE).when(testWorkflowExecutor)
            .resumeAsync(eq(jobId), any(), any(), any(), any());

        performResume(jobId)
            .andExpect(status().isGone());

        resumeStream.send("task");

        assertThat(getBody(resumeStream.mvcResult())).contains("event:task");

        performStop(jobId);

        assertThat(resumeStream.future()).isCancelled();
    }

    @Test
    void testEndOfAnEarlierResumeLeavesTheLaterResumeRegistered() throws Exception {
        long jobId = 1010L;

        TestStream earlierResumeStream = resumeRun(jobId);
        TestStream laterResumeStream = resumeRun(jobId);

        earlierResumeStream.send("suspended");
        earlierResumeStream.complete();

        laterResumeStream.send("task");

        assertThat(getBody(laterResumeStream.mvcResult()))
            .contains("event:task")
            .doesNotContain("event:suspended");

        performStop(jobId);

        assertThat(laterResumeStream.future()).isCancelled();
    }

    @Test
    void testStopInAnotherTenantLeavesTheResumeRunning() throws Exception {
        long jobId = 1011L;

        TestStream resumeStream = resumeRun(jobId);

        TenantContext.runWithTenantId("other", () -> performStop(jobId));

        assertThat(resumeStream.future()).isNotCancelled();

        resumeStream.complete();
    }

    private void testResumeRefused(
        long jobId, TestRunResumeOutcome testRunResumeOutcome, int status, ResultMatcher... resultMatchers)
        throws Exception {

        TestStream firstStream = startRun(jobId);

        doReturn(testRunResumeOutcome).when(testWorkflowExecutor)
            .resumeAsync(eq(jobId), any(), any(), any(), any());

        performResume(jobId)
            .andExpect(status().is(status))
            .andExpectAll(resultMatchers);

        assertOnlyFirstStreamRegistered(firstStream);
    }

    private void assertNoStreamRegistered(long jobId) {
        assertThat(getRegisteredKeys("emitter", jobId)).isEmpty();
        assertThat(getRegisteredKeys("pendingEvents", jobId)).isEmpty();
        assertThat(getRegisteredKeys("resumedStreamKeys", jobId)).isEmpty();
        assertThat(getRegisteredKeys("workflowExecutions", jobId)).isEmpty();
    }

    private void assertOnlyFirstStreamRegistered(TestStream firstStream) throws Exception {
        long jobId = firstStream.jobId();

        assertThat(getRegisteredKeys("emitter", jobId)).containsExactly(firstStream.key());
        assertThat(getRegisteredKeys("pendingEvents", jobId)).isEmpty();
        assertThat(getRegisteredKeys("resumedStreamKeys", jobId)).isEmpty();
        assertThat(getRegisteredKeys("workflowExecutions", jobId)).containsExactly(firstStream.key());

        firstStream.send("task");

        assertThat(getBody(firstStream.mvcResult())).contains("event:task");

        performStop(jobId);

        assertThat(firstStream.future()).isCancelled();
    }

    private static String getBody(MvcResult mvcResult) throws Exception {
        MockHttpServletResponse response = mvcResult.getResponse();

        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static Map<String, Object> getEvent(String event, long jobId) {
        return Map.of("event", event, "payload", Map.of("jobId", String.valueOf(jobId), "resumed", true));
    }

    @SuppressWarnings("unchecked")
    private List<String> getRegisteredKeys(String cacheName, long jobId) {
        Cache<String, ?> cache = (Cache<String, ?>) ReflectionTestUtils.getField(controller, cacheName);

        assertThat(cache).isNotNull();

        ConcurrentMap<String, ?> cacheMap = cache.asMap();

        return cacheMap.keySet()
            .stream()
            .filter(key -> key.contains(String.valueOf(jobId)))
            .toList();
    }

    private MvcResult performAttach(long jobId) throws Exception {
        MvcResult mvcResult = mockMvc.perform(
            get("/internal/workflow-tests/{jobId}/attach", jobId)
                .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();

        await().atMost(Duration.ofSeconds(5))
            .until(() -> getBody(mvcResult).contains("event:start"));

        return mvcResult;
    }

    private ResultActions performResume(Object jobId) throws Exception {
        return mockMvc.perform(
            post("/internal/workflow-tests/{jobId}/resume", jobId)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{\"approved\": true}"));
    }

    private void performStop(long jobId) throws Exception {
        mockMvc.perform(post("/internal/workflow-tests/{jobId}/stop", jobId))
            .andExpect(status().isOk());
    }

    private TestStream resumeRun(long jobId) throws Exception {
        String key = TenantCacheKeyUtils.getKey(jobId);
        CompletableFuture<WorkflowTestExecutionDTO> future = new CompletableFuture<>();
        AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        doAnswer(invocation -> {
            Function<String, SseStreamBridge> sseStreamBridgeFactory = invocation.getArgument(2);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback =
                invocation.getArgument(3);

            SseStreamBridge sseStreamBridge = sseStreamBridgeFactory.apply(key);

            sseStreamBridge.onEvent(getEvent("start", jobId));

            afterFutureCallback.accept(key, future);

            Consumer<String> whenCompleteCallback = invocation.getArgument(4);

            future.whenComplete((result, throwable) -> whenCompleteCallback.accept(key));

            sseStreamBridgeReference.set(sseStreamBridge);

            return TestRunResumeOutcome.RESUMED;
        }).when(testWorkflowExecutor)
            .resumeAsync(eq(jobId), any(), any(), any(), any());

        MvcResult mvcResult = performResume(jobId)
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();

        return new TestStream(jobId, key, future, mvcResult, sseStreamBridgeReference.get());
    }

    private TestStream startRun(long jobId) throws Exception {
        return startRun(jobId, new CompletableFuture<>());
    }

    private TestStream startRun(long jobId, CompletableFuture<WorkflowTestExecutionDTO> future) throws Exception {
        String key = TenantCacheKeyUtils.getKey(jobId);
        String workflowId = "wf-" + jobId;
        AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        doAnswer(invocation -> {
            Consumer<String> afterStartCallback = invocation.getArgument(4);
            Function<String, SseStreamBridge> sseStreamBridgeFactory = invocation.getArgument(5);
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback =
                invocation.getArgument(6);

            afterStartCallback.accept(key);

            sseStreamBridgeReference.set(sseStreamBridgeFactory.apply(key));

            afterFutureCallback.accept(key, future);

            Consumer<String> whenCompleteCallback = invocation.getArgument(7);

            future.whenComplete((result, throwable) -> whenCompleteCallback.accept(key));

            return null;
        }).when(testWorkflowExecutor)
            .executeAsync(eq(workflowId), any(), any(), eq(1L), any(), any(), any(), any(), eq(true));

        MvcResult mvcResult = mockMvc.perform(
            post("/internal/workflows/{id}/tests", workflowId)
                .queryParam("environmentId", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{\"pausable\": true}"))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();

        return new TestStream(jobId, key, future, mvcResult, sseStreamBridgeReference.get());
    }

    private record TestStream(
        long jobId, String key, CompletableFuture<WorkflowTestExecutionDTO> future, MvcResult mvcResult,
        SseStreamBridge sseStreamBridge) {

        private void complete() {
            future.complete(null);
        }

        private void send(String event) {
            sseStreamBridge.onEvent(getEvent(event, jobId));
        }
    }

    @ContextConfiguration(classes = {
        WorkflowTestApiControllerTestConfiguration.class, MethodSecurityEnforcement.MethodSecurityConfiguration.class
    })
    @Nested
    class MethodSecurityEnforcement {

        private static final long JOB_ID = 7L;

        @Autowired
        private PermissionService permissionService;

        @BeforeEach
        void beforeEach() {
            SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

            securityContext.setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "credentials", List.of()));

            SecurityContextHolder.setContext(securityContext);
        }

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testAttachWorkflowTestDeniesWhenTheTestJobEditScopeIsRefused() {
            assertThatThrownBy(() -> controller.attachWorkflowTest(JOB_ID))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionService).hasResourceScope(JOB_ID, "TestJob", "WORKFLOW_EDIT");
        }

        @Test
        void testAttachWorkflowTestAllowsWhenTheTestJobEditScopeIsGranted() {
            when(permissionService.hasResourceScope(JOB_ID, "TestJob", "WORKFLOW_EDIT")).thenReturn(true);

            assertThat(controller.attachWorkflowTest(JOB_ID)).isNotNull();
        }

        @Test
        void testEveryGuardedMethodHasAnEvaluatedCase() {
            Set<String> guardedMethodNames = Arrays.stream(WorkflowTestApiController.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PreAuthorize.class))
                .map(Method::getName)
                .collect(Collectors.toSet());

            // Starting and stopping a test are checked on TestWorkflowExecutor; attaching reads only this controller's
            // own state, so its check stays here.
            Set<String> coveredMethodNames = Set.of("attachWorkflowTest");

            assertThat(coveredMethodNames).isEqualTo(guardedMethodNames);
        }

        @EnableMethodSecurity(proxyTargetClass = true)
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        static class MethodSecurityConfiguration {

            @Bean
            PermissionService permissionService() {
                return mock(PermissionService.class, MockReset.withSettings(MockReset.AFTER));
            }
        }
    }
}
