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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacade;
import com.bytechef.platform.workflow.test.facade.TestRunResumeOutcome;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockReset;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
@WebMvcTest(value = AiAgentTestApiController.class)
class AiAgentTestApiControllerIntTest {

    private static final long JOB_ID = 123L;
    private static final String TEST_ID = String.valueOf(JOB_ID);
    private static final String TOO_LONG_TEST_ID = "99999999999999999999";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AiAgentTestFacade aiAgentTestFacade;

    @MockitoBean
    private TestWorkflowExecutor testWorkflowExecutor;

    @BeforeEach
    void beforeEach() {
        JsonMapper objectMapper = JsonMapper.builder()
            .build();

        JsonUtils.setObjectMapper(objectMapper);
        MapUtils.setObjectMapper(objectMapper);
    }

    @Test
    void testAiAgentRoutesEventTypesAndAccumulatesStringChunks() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            "Hello ",
            Map.of(
                AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.ASK_USER_QUESTION,
                "questions", List.of(Map.of("question", "Which library?"))),
            Map.of(AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.TOOL_EXECUTION, "toolName", "search"),
            Map.of("text", "plain-map"),
            "world",
            createResultEvent(Job.Status.COMPLETED, null));

        assertThat(sseEvents).containsExactly(
            createStartSseEvent(),
            new SseEvent("stream", "Hello "),
            new SseEvent(
                AiAgentSseEventType.ASK_USER_QUESTION,
                Map.of("questions", List.of(Map.of("question", "Which library?")))),
            new SseEvent(AiAgentSseEventType.TOOL_EXECUTION, Map.of("toolName", "search")),
            new SseEvent("stream", Map.of("text", "plain-map")),
            new SseEvent("stream", "world"),
            new SseEvent("result", "Hello world"));
    }

    @Test
    void testStartSendsTheJobIdAsTestId() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(createResultEvent(Job.Status.COMPLETED, "Test response"));

        assertThat(sseEvents).containsExactly(
            new SseEvent("start", Map.of("testId", TEST_ID)), new SseEvent("result", "Test response"));

        verify(aiAgentTestFacade).startAiAgentTest(
            eq("wf-1"), eq("node-1"), eq(1L), eq("conv-1"), eq("Hello"), eq(List.of()), any(), any(), any());
    }

    @Test
    void testResultIsTheAgentResponse() throws Exception {
        assertThat(getResult("Test response")).isEqualTo("Test response");
        assertThat(getResult(Map.of("response", "Test response", "guardrail", Map.of("blocked", true))))
            .isEqualTo("Test response");
        assertThat(
            getResult(
                Map.of(
                    "response", "Test response", "guardrail", Map.of("blocked", true), "toolExecutions", List.of())))
                        .isEqualTo("Test response");
        assertThat(getResult(null)).isEqualTo("");
    }

    @Test
    void testStructuredOutputWithAResponseFieldIsSentWhole() throws Exception {
        assertThat(getResult(Map.of("response", "yes"))).isEqualTo(Map.of("response", "yes"));
        assertThat(getResult(Map.of("response", "yes", "score", 3))).isEqualTo(Map.of("response", "yes", "score", 3));
        assertThat(getResult(Map.of("response", "yes", "guardrail", "none", "score", 3)))
            .isEqualTo(Map.of("response", "yes", "guardrail", "none", "score", 3));
    }

    @Test
    void testStreamedTextBeforeAToolCallStaysInTheResult() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            "Let me check.", "\n\nIt is sunny.", createResultEvent(Job.Status.COMPLETED, "It is sunny."));

        assertThat(sseEvents)
            .last()
            .isEqualTo(new SseEvent("result", "Let me check.\n\nIt is sunny."));
    }

    @Test
    void testStreamedStructuredOutputIsSentAsTheResult() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            "{\"score\":", "3}", createResultEvent(Job.Status.COMPLETED, Map.of("score", 3)));

        assertThat(sseEvents)
            .last()
            .isEqualTo(new SseEvent("result", Map.of("score", 3)));
    }

    @Test
    void testFailedJobSendsError() throws Exception {
        assertThat(
            runToTheEnd(
                createResultEvent(Job.Status.FAILED, null, new ExecutionError("The time limit passed", List.of()),
                    null)))
                        .containsExactly(createStartSseEvent(), new SseEvent("error", "The time limit passed"));
        assertThat(
            runToTheEnd(
                createResultEvent(Job.Status.FAILED, null, null, new ExecutionError("The model failed", List.of()))))
                    .containsExactly(createStartSseEvent(), new SseEvent("error", "The model failed"));
    }

    @Test
    void testFailedJobWithoutAMessageSendsTheExceptionClass() throws Exception {
        assertThat(
            runToTheEnd(
                createResultEvent(
                    Job.Status.FAILED, null, null,
                    new ExecutionError(
                        null, List.of("java.lang.NullPointerException", "\tat com.example.Model.call(Model.java:7)")))))
                            .containsExactly(
                                createStartSseEvent(),
                                new SseEvent("error", "An unexpected error occurred: NullPointerException"));
        assertThat(
            runToTheEnd(createResultEvent(Job.Status.FAILED, null, null, new ExecutionError(null, List.of()))))
                .containsExactly(createStartSseEvent(), new SseEvent("error", "An error occurred"));
    }

    @Test
    void testStartFailureAfterTheRunEndedSendsNoSecondLastEvent() throws Exception {
        doAnswer(invocation -> {
            Function<String, SseStreamBridge> sseStreamBridgeFactory = invocation.getArgument(6);

            SseStreamBridge sseStreamBridge = sseStreamBridgeFactory.apply(TEST_ID);

            sseStreamBridge.onEvent(createEvent("start", Map.of("jobId", TEST_ID)));
            sseStreamBridge.onEvent(createResultEvent(Job.Status.COMPLETED, "Done"));

            throw new IllegalStateException("Too late");
        }).when(aiAgentTestFacade)
            .startAiAgentTest(any(), any(), eq(1L), any(), any(), any(), any(), any(), any());

        assertThat(getSseEvents(performStart()))
            .containsExactly(createStartSseEvent(), new SseEvent("result", "Done"));
    }

    @Test
    void testUndeliveredInteractionAndLastEventsAreLoggedAsWarnings(CapturedOutput capturedOutput) throws Exception {
        assertUndeliveredEventIsLogged(
            capturedOutput, AiAgentSseEventType.APPROVAL_REQUEST,
            createEvent(AiAgentSseEventType.APPROVAL_REQUEST, Map.of("jobId", TEST_ID)));
        assertUndeliveredEventIsLogged(
            capturedOutput, AiAgentSseEventType.ASK_USER_QUESTION,
            createEvent(AiAgentSseEventType.ASK_USER_QUESTION, Map.of("jobId", TEST_ID)));
        assertUndeliveredEventIsLogged(
            capturedOutput, "suspended", createEvent("suspended", Map.of("jobId", TEST_ID)));
        assertUndeliveredEventIsLogged(
            capturedOutput, "result", createResultEvent(Job.Status.COMPLETED, "Done"));
        assertUndeliveredEventIsLogged(capturedOutput, "error", createEvent("error", "Failed"));

        sendToClosedStream("chunk");
        sendToClosedStream(createEmitterToolExecution("sun"));

        assertThat(capturedOutput.getAll())
            .doesNotContain("Failed to send SSE 'stream' event")
            .doesNotContain("Failed to send SSE 'tool_execution' event");
    }

    @Test
    void testUndeliveredResultWithTheTextAbortedIsLoggedAsAWarning(CapturedOutput capturedOutput) throws Exception {
        assertUndeliveredEventIsLogged(
            capturedOutput, "result", createResultEvent(Job.Status.COMPLETED, "Aborted"));
    }

    @Test
    void testUndeliveredLastEventOfAStoppedRunIsNotLoggedAsAWarning(CapturedOutput capturedOutput) throws Exception {
        TestStream testStream = startRun();

        AiAgentTestStreamBridge streamBridge = (AiAgentTestStreamBridge) testStream.sseStreamBridge();

        streamBridge.completeEmitter();

        performStop(TEST_ID);

        testStream.send(createEvent("error", "cancelled"));

        sendToClosedStream(createResultEvent(Job.Status.STOPPED, null));

        assertThat(capturedOutput.getAll()).doesNotContainPattern("WARN .*Failed to send SSE");
    }

    @Test
    void testStoppedJobSendsAborted() throws Exception {
        assertThat(runToTheEnd(createResultEvent(Job.Status.STOPPED, null)))
            .containsExactly(createStartSseEvent(), new SseEvent("error", "Aborted"));
    }

    @Test
    void testAiAgentStreamingEmitsErrorOnHandlerFailure() throws Exception {
        TestStream testStream = startRun();

        testStream.send("partial");

        SseStreamBridge sseStreamBridge = testStream.sseStreamBridge();

        sseStreamBridge.onError(new RuntimeException(new IllegalStateException("Stream failed")));

        testStream.send(
            createResultEvent(
                Job.Status.FAILED, null, null, new ExecutionError("java.lang.RuntimeException: failed", List.of())));
        testStream.complete();

        assertThat(testStream.getSseEvents()).containsExactly(
            createStartSseEvent(), new SseEvent("stream", "partial"), new SseEvent("error", "Stream failed"));
    }

    @Test
    void testRunThatCannotBeAwaitedSendsError() throws Exception {
        assertThat(runToTheEnd(createEvent("error", "The job could not be read")))
            .containsExactly(createStartSseEvent(), new SseEvent("error", "The job could not be read"));
    }

    @Test
    void testAiAgentEmitsErrorOnException() throws Exception {
        mockFailedStart(new RuntimeException("Something went wrong"));

        assertThat(getSseEvents(performStart())).containsExactly(new SseEvent("error", "Something went wrong"));
    }

    @Test
    void testAiAgentEmitsRootCauseMessageOnWrappedException() throws Exception {
        mockFailedStart(new RuntimeException(new NullPointerException("Unknown value for : url")));

        assertThat(getSseEvents(performStart())).containsExactly(new SseEvent("error", "Unknown value for : url"));
    }

    @Test
    void testJobEventsAreDropped() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            createEvent("job_status", Map.of("jobId", TEST_ID, "status", "STARTED")),
            createEvent("task_started", Map.of("name", "node-1")),
            createEvent("progress", Map.of()),
            createEvent("task_completed", Map.of("name", "node-1")),
            createEvent("task_failed", Map.of("name", "node-1")),
            createCallEvent("cluster_element_failed", "call-1", "FAILED", Map.of("callError", "No access")),
            createCallEvent("cluster_element_blocked", "call-2", "BLOCKED", Map.of()),
            createCallEvent("cluster_element_completed", "call-3", "APPROVED", Map.of("output", "{}")),
            createEvent("job_status", Map.of("jobId", TEST_ID, "status", "COMPLETED")),
            createResultEvent(Job.Status.COMPLETED, "Done"));

        assertThat(sseEvents).containsExactly(createStartSseEvent(), new SseEvent("result", "Done"));
    }

    @Test
    void testChatToolCallsArriveAsToolExecution() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            createStartedCallEvent("call-1", "{\"query\": \"weather\"}"),
            createStartedCallEvent("call-2", "not json"),
            createCompletedCallEvent("call-2", "rain"),
            createCallEvent("cluster_element_started", "call-1", "COMPLETED", Map.of("output", "sun")),
            createResultEvent(Job.Status.COMPLETED, "Done"));

        assertThat(sseEvents).containsExactly(
            createStartSseEvent(), createToolExecutionSseEvent(Map.of("rawInput", "not json"), "rain"),
            createToolExecutionSseEvent(Map.of("query", "weather"), "sun"), new SseEvent("result", "Done"));
    }

    @Test
    void testStreamChatToolCallArrivesOnce() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            createStartedCallEvent("call-1", "{\"query\": \"weather\"}"),
            createEmitterToolExecution("sun"),
            createCompletedCallEvent("call-1", "sun"),
            createStartedCallEvent("call-2", "{\"query\": \"weather\"}"),
            createEmitterToolExecution("sun"),
            createCompletedCallEvent("call-2", "sun"),
            createResultEvent(Job.Status.COMPLETED, "Done"));

        SseEvent toolExecutionSseEvent = createToolExecutionSseEvent(Map.of("query", "weather"), "sun");

        assertThat(sseEvents).containsExactly(
            createStartSseEvent(), toolExecutionSseEvent, toolExecutionSseEvent, new SseEvent("result", "Done"));
    }

    @Test
    void testStreamChatToolCallWithAnOutputOverTheRecordLimitArrivesOnce() throws Exception {
        String output = "x".repeat(70_000);

        List<SseEvent> sseEvents = runToTheEnd(
            createStartedCallEvent("call-1", "{\"query\": \"weather\"}"),
            createEmitterToolExecution(output),
            createCompletedCallEvent("call-1", ClusterElementCallRecord.cap(output)),
            createResultEvent(Job.Status.COMPLETED, "Done"));

        assertThat(sseEvents).containsExactly(
            createStartSseEvent(), createToolExecutionSseEvent(Map.of("query", "weather"), output),
            new SseEvent("result", "Done"));
    }

    @Test
    void testToolCallReportedByTheEmitterAfterItCompletedArrivesOnce() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            createStartedCallEvent("call-1", "{\"query\": \"weather\"}"),
            createCompletedCallEvent("call-1", "sun"),
            createEmitterToolExecution("sun"),
            createResultEvent(Job.Status.COMPLETED, "Done"));

        assertThat(sseEvents).containsExactly(
            createStartSseEvent(), createToolExecutionSseEvent(Map.of("query", "weather"), "sun"),
            new SseEvent("result", "Done"));
    }

    @Test
    void testToolCallsInsideAnotherToolCallAreDropped() throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(
            createStartedCallEvent("call-1", "{}"),
            createCallEvent(
                "cluster_element_started", "call-2", "STARTED", Map.of("input", "{}", "parentCallId", "call-1")),
            createCallEvent(
                "cluster_element_completed", "call-2", "COMPLETED",
                Map.of("output", "inner", "parentCallId", "call-1")),
            createCompletedCallEvent("call-1", "outer"),
            createResultEvent(Job.Status.COMPLETED, "Done"));

        assertThat(sseEvents).containsExactly(
            createStartSseEvent(), createToolExecutionSseEvent(Map.of(), "outer"), new SseEvent("result", "Done"));
    }

    @Test
    void testPauseSendsTheInteractionWithoutAResult() throws Exception {
        assertThat(startPausedRun().getSseEvents()).containsExactly(
            createStartSseEvent(),
            new SseEvent(
                AiAgentSseEventType.APPROVAL_REQUEST, Map.of("jobId", TEST_ID, "resumeId", "resume-1")),
            new SseEvent("suspended", Map.of("jobId", TEST_ID)));
    }

    @Test
    void testResumeUsesThePlaygroundShape() throws Exception {
        startPausedRun();

        TestStream resumeStream = resumeRun();

        resumeStream.send("Resumed");
        resumeStream.send(createResultEvent(Job.Status.COMPLETED, "Resumed"));
        resumeStream.complete();

        assertThat(resumeStream.getSseEvents()).containsExactly(
            new SseEvent("start", Map.of("testId", TEST_ID, "resumed", true)), new SseEvent("stream", "Resumed"),
            new SseEvent("result", "Resumed"));

        verify(testWorkflowExecutor).resumeAsync(eq(JOB_ID), eq(Map.of("approved", true)), any(), any(), any());
    }

    @Test
    void testApprovedToolCallArrivesAfterResume() throws Exception {
        TestStream resumeStream = resumeRun();

        resumeStream.send(
            createCallEvent(
                "cluster_element_started", "call-2", "STARTED",
                Map.of("input", "{\"query\": \"weather\"}", "parentCallId", "call-1")));
        resumeStream.send(
            createCallEvent(
                "cluster_element_completed", "call-2", "COMPLETED", Map.of("output", "sun", "parentCallId", "call-1")));
        resumeStream.send(createResultEvent(Job.Status.COMPLETED, "Done"));
        resumeStream.complete();

        assertThat(resumeStream.getSseEvents())
            .contains(createToolExecutionSseEvent(Map.of("query", "weather"), "sun"));
    }

    @Test
    void testResumeAnswersGone() throws Exception {
        testResumeRefused(TestRunResumeOutcome.GONE, 410, content().string(""));
    }

    @Test
    void testResumeNamesTheOwnershipRefusal() throws Exception {
        testResumeRefused(
            TestRunResumeOutcome.FORBIDDEN, 403, content().contentType(MediaType.APPLICATION_PROBLEM_JSON),
            jsonPath("$.errorCode").value("TEST_RUN_OWNER_REQUIRED"),
            jsonPath("$.title").value("Test run owner required"),
            jsonPath("$.detail").value("Only the person who started this test run can answer it."));
    }

    @Test
    void testResumeNamesTheMissingApprovalInput() throws Exception {
        TestStream firstStream = resumeRun();

        doThrow(new ApprovalInputException(List.of("'Reason' is required"))).when(testWorkflowExecutor)
            .resumeAsync(eq(JOB_ID), any(), any(), any(), any());

        performResume(TEST_ID)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errorCode").value("INVALID_APPROVAL_INPUT"))
            .andExpect(jsonPath("$.detail").value("The approval form is incomplete: 'Reason' is required."))
            .andExpect(jsonPath("$.errors[0]").value("'Reason' is required"));

        performStop(TEST_ID);

        assertThat(firstStream.future()).isCancelled();
    }

    @Test
    void testResumeRejectsANonNumericTestId() throws Exception {
        performResume("undefined")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(testWorkflowExecutor);
    }

    @Test
    void testResumeRejectsATestIdTooLongForALong() throws Exception {
        performResume(TOO_LONG_TEST_ID)
            .andExpect(status().isBadRequest());

        verifyNoInteractions(testWorkflowExecutor);
    }

    @Test
    void testStopReturnsOkForATestIdTooLongForALong() throws Exception {
        performStop(TOO_LONG_TEST_ID);

        verifyNoInteractions(testWorkflowExecutor);
    }

    @Test
    void testStopReturnsOk() throws Exception {
        performStop("non-existent-test-id");

        verifyNoInteractions(testWorkflowExecutor);
    }

    @Test
    void testStopWhileRunningSendsAborted() throws Exception {
        TestStream testStream = startRun();

        testStream.send("partial");

        performStop(TEST_ID);

        testStream.send("late");

        assertThat(testStream.future()).isCancelled();
        assertThat(testStream.getSseEvents()).containsExactly(
            createStartSseEvent(), new SseEvent("stream", "partial"), new SseEvent("error", "Aborted"));

        verify(testWorkflowExecutor, never()).stop(JOB_ID);
    }

    @Test
    void testStopWhileResumedSendsAborted() throws Exception {
        startPausedRun();

        TestStream resumeStream = resumeRun();

        performStop(TEST_ID);

        assertThat(resumeStream.future()).isCancelled();
        assertThat(resumeStream.getSseEvents())
            .last()
            .isEqualTo(new SseEvent("error", "Aborted"));
    }

    @Test
    void testStopWhilePausedDeletesTheRun() throws Exception {
        startPausedRun();

        performStop(TEST_ID);

        verify(testWorkflowExecutor).stop(JOB_ID);
    }

    @Test
    void testStopInAnotherTenantLeavesTheRunRunning() throws Exception {
        TestStream testStream = startRun();

        TenantContext.runWithTenantId("other", () -> performStop(TEST_ID));

        assertThat(testStream.future()).isNotCancelled();

        testStream.complete();
    }

    @Test
    void testEndOfAnEarlierStreamLeavesTheResumeRegistered() throws Exception {
        TestStream testStream = startRun();
        TestStream resumeStream = resumeRun();

        testStream.complete();

        performStop(TEST_ID);

        assertThat(resumeStream.future()).isCancelled();
    }

    @Test
    void testResumeThatThrowsLeavesTheFirstStreamRegistered() throws Exception {
        TestStream testStream = startRun();

        doThrow(new IllegalStateException("Resume failed")).when(testWorkflowExecutor)
            .resumeAsync(eq(JOB_ID), any(), any(), any(), any());

        assertThatThrownBy(() -> performResume(TEST_ID)).hasRootCauseMessage("Resume failed");

        performStop(TEST_ID);

        assertThat(testStream.future()).isCancelled();

        verify(testWorkflowExecutor, never()).stop(JOB_ID);
    }

    private void assertUndeliveredEventIsLogged(CapturedOutput capturedOutput, String name, Object payload)
        throws Exception {

        sendToClosedStream(payload);

        assertThat(capturedOutput.getAll())
            .containsPattern("WARN .*Failed to send SSE '%s' event".formatted(name));
    }

    private void sendToClosedStream(Object payload) throws Exception {
        TestStream testStream = startRun();

        AiAgentTestStreamBridge streamBridge = (AiAgentTestStreamBridge) testStream.sseStreamBridge();

        streamBridge.completeEmitter();

        testStream.send(payload);
    }

    private void testResumeRefused(
        TestRunResumeOutcome testRunResumeOutcome, int status, ResultMatcher... resultMatchers) throws Exception {
        TestStream winningStream = resumeRun();

        doReturn(testRunResumeOutcome).when(testWorkflowExecutor)
            .resumeAsync(eq(JOB_ID), any(), any(), any(), any());

        performResume(TEST_ID)
            .andExpect(status().is(status))
            .andExpectAll(resultMatchers);

        performStop(TEST_ID);

        assertThat(winningStream.future()).isCancelled();
    }

    private static Map<String, Object> createCallEvent(
        String event, String callId, String callStatus, Map<String, Object> additionalPayload) {

        Map<String, Object> payload = new LinkedHashMap<>(additionalPayload);

        payload.put("callId", callId);
        payload.put("callStatus", callStatus);
        payload.put("toolName", "search");

        return createEvent(event, payload);
    }

    private static Map<String, Object> createCompletedCallEvent(String callId, String output) {
        return createCallEvent("cluster_element_completed", callId, "COMPLETED", Map.of("output", output));
    }

    private static Map<String, Object> createEmitterToolExecution(String output) {
        Map<String, Object> toolExecution = createToolExecution(Map.of("query", "weather"), output);

        toolExecution.put(AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.TOOL_EXECUTION);

        return toolExecution;
    }

    private static Map<String, Object> createEvent(String event, Object payload) {
        return Map.of("event", event, "payload", payload);
    }

    private static String createRequestJson() {
        return """
            {
                "workflowId": "wf-1",
                "workflowNodeName": "node-1",
                "environmentId": 1,
                "conversationId": "conv-1",
                "message": "Hello"
            }
            """;
    }

    private static Map<String, Object> createResultEvent(Job.Status status, @Nullable Object output) {
        return createResultEvent(status, output, null, null);
    }

    private static Map<String, Object> createResultEvent(
        Job.Status status, @Nullable Object output, @Nullable ExecutionError jobError,
        @Nullable ExecutionError taskExecutionError) {

        Job job = new Job();

        job.setError(jobError);
        job.setId(JOB_ID);
        job.setStatus(status);

        TaskExecution taskExecution = TaskExecution.builder()
            .id(1L)
            .jobId(JOB_ID)
            .workflowTask(new WorkflowTask(Map.of("name", "node-1", "type", "aiAgent/v1/chat")))
            .build();

        taskExecution.setError(taskExecutionError);

        TaskExecutionDTO taskExecutionDTO = new TaskExecutionDTO(
            taskExecution, "AI Agent", null, Map.of(), output, null);

        return createEvent(
            "result", new WorkflowTestExecutionDTO(new JobDTO(job, Map.of(), List.of(taskExecutionDTO)), null));
    }

    private static Map<String, Object> createStartedCallEvent(String callId, String input) {
        return createCallEvent("cluster_element_started", callId, "STARTED", Map.of("input", input));
    }

    private static SseEvent createStartSseEvent() {
        return new SseEvent("start", Map.of("testId", TEST_ID));
    }

    private static Map<String, Object> createToolExecution(Map<String, Object> inputs, String output) {
        Map<String, Object> toolExecution = new LinkedHashMap<>();

        toolExecution.put("confidence", null);
        toolExecution.put("inputs", inputs);
        toolExecution.put("output", output);
        toolExecution.put("reasoning", null);
        toolExecution.put("toolName", "search");

        return toolExecution;
    }

    private static SseEvent createToolExecutionSseEvent(Map<String, Object> inputs, String output) {
        return new SseEvent(AiAgentSseEventType.TOOL_EXECUTION, createToolExecution(inputs, output));
    }

    private @Nullable Object getResult(@Nullable Object output) throws Exception {
        List<SseEvent> sseEvents = runToTheEnd(createResultEvent(Job.Status.COMPLETED, output));

        assertThat(sseEvents).hasSize(2);

        SseEvent sseEvent = sseEvents.getLast();

        assertThat(sseEvent.name()).isEqualTo("result");

        return sseEvent.data();
    }

    private static List<SseEvent> getSseEvents(MvcResult mvcResult) throws Exception {
        mvcResult.getAsyncResult(10000);

        MockHttpServletResponse response = mvcResult.getResponse();

        String body = response.getContentAsString(StandardCharsets.UTF_8);

        List<SseEvent> sseEvents = new ArrayList<>();

        for (String block : body.split("\n\n")) {
            String[] lines = block.split("\n");

            assertThat(lines).hasSize(2);

            sseEvents.add(
                new SseEvent(
                    lines[0].substring("event:".length()), JsonUtils.read(lines[1].substring("data:".length()))));
        }

        return sseEvents;
    }

    private void mockFailedStart(RuntimeException runtimeException) {
        doThrow(runtimeException).when(aiAgentTestFacade)
            .startAiAgentTest(any(), any(), eq(1L), any(), any(), any(), any(), any(), any());
    }

    private ResultActions performResume(String testId) throws Exception {
        return mockMvc.perform(
            post("/internal/ai-agent-tests/{testId}/resume", testId)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content("{\"approved\": true}"));
    }

    private MvcResult performStart() throws Exception {
        return mockMvc.perform(
            post("/internal/ai-agent-tests")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content(createRequestJson()))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();
    }

    private void performStop(String testId) throws Exception {
        mockMvc.perform(post("/internal/ai-agent-tests/{testId}/stop", testId))
            .andExpect(status().isOk());
    }

    private TestStream resumeRun() throws Exception {
        TestStreamStarter testStreamStarter = new TestStreamStarter();

        doAnswer(invocation -> {
            testStreamStarter.start(
                Map.of("jobId", TEST_ID, "resumed", true), invocation.getArgument(2), invocation.getArgument(3),
                invocation.getArgument(4));

            return TestRunResumeOutcome.RESUMED;
        }).when(testWorkflowExecutor)
            .resumeAsync(eq(JOB_ID), any(), any(), any(), any());

        MvcResult mvcResult = performResume(TEST_ID)
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();

        return testStreamStarter.toTestStream(mvcResult);
    }

    private List<SseEvent> runToTheEnd(Object... payloads) throws Exception {
        TestStream testStream = startRun();

        for (Object payload : payloads) {
            testStream.send(payload);
        }

        testStream.complete();

        return testStream.getSseEvents();
    }

    private TestStream startPausedRun() throws Exception {
        TestStream testStream = startRun();

        testStream.send(createEvent("job_status", Map.of("jobId", TEST_ID, "status", "STOPPED")));
        testStream.send(
            createEvent(AiAgentSseEventType.APPROVAL_REQUEST, Map.of("jobId", TEST_ID, "resumeId", "resume-1")));
        testStream.send(createEvent("suspended", Map.of("jobId", TEST_ID)));
        testStream.complete();

        return testStream;
    }

    private TestStream startRun() throws Exception {
        TestStreamStarter testStreamStarter = new TestStreamStarter();

        doAnswer(invocation -> {
            testStreamStarter.start(
                Map.of("jobId", TEST_ID), invocation.getArgument(6), invocation.getArgument(7),
                invocation.getArgument(8));

            return null;
        }).when(aiAgentTestFacade)
            .startAiAgentTest(any(), any(), eq(1L), any(), any(), any(), any(), any(), any());

        return testStreamStarter.toTestStream(performStart());
    }

    @Configuration
    static class AiAgentTestApiControllerTestConfiguration {

        @Bean
        AiAgentTestApiController aiAgentTestApiController(
            AiAgentTestFacade aiAgentTestFacade, TestWorkflowExecutor testWorkflowExecutor) {

            return new AiAgentTestApiController(aiAgentTestFacade, testWorkflowExecutor);
        }
    }

    private record SseEvent(String name, @Nullable Object data) {
    }

    private record TestStream(
        CompletableFuture<WorkflowTestExecutionDTO> future, MvcResult mvcResult, SseStreamBridge sseStreamBridge) {

        private void complete() {
            future.complete(null);
        }

        private List<SseEvent> getSseEvents() throws Exception {
            return AiAgentTestApiControllerIntTest.getSseEvents(mvcResult);
        }

        private void send(Object payload) {
            sseStreamBridge.onEvent(payload);
        }
    }

    private static final class TestStreamStarter {

        private final CompletableFuture<WorkflowTestExecutionDTO> future = new CompletableFuture<>();
        private final AtomicReference<SseStreamBridge> sseStreamBridgeReference = new AtomicReference<>();

        private void start(
            Map<String, Object> startPayload, Function<String, SseStreamBridge> sseStreamBridgeFactory,
            BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
            Consumer<String> whenCompleteCallback) {

            String key = TenantCacheKeyUtils.getKey(JOB_ID);

            SseStreamBridge sseStreamBridge = sseStreamBridgeFactory.apply(key);

            sseStreamBridge.onEvent(createEvent("start", startPayload));

            afterFutureCallback.accept(key, future);

            future.whenComplete((result, throwable) -> {
                if (throwable != null) {
                    sseStreamBridge.onEvent(createEvent("error", "An error occurred"));
                }

                whenCompleteCallback.accept(key);
            });

            sseStreamBridgeReference.set(sseStreamBridge);
        }

        private TestStream toTestStream(MvcResult mvcResult) {
            SseStreamBridge sseStreamBridge = sseStreamBridgeReference.get();

            assertThat(sseStreamBridge).isNotNull();

            return new TestStream(future, mvcResult, sseStreamBridge);
        }
    }

    @ContextConfiguration(classes = {
        AiAgentTestApiControllerTestConfiguration.class, MethodSecurityEnforcement.MethodSecurityConfiguration.class
    })
    @Nested
    class MethodSecurityEnforcement {

        private static final String WORKFLOW_ID = "workflow-1";

        @Autowired
        private AiAgentTestApiController aiAgentTestApiController;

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
        void testTestAiAgentDeniesWhenTheWorkflowEditScopeInTheRequestedEnvironmentIsRefused() {
            AiAgentTestRequest aiAgentTestRequest = createRequest(Environment.PRODUCTION.ordinal());

            assertThatThrownBy(() -> aiAgentTestApiController.testAiAgent(aiAgentTestRequest))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionService).hasWorkflowScopeIfProjectWorkflow(
                WORKFLOW_ID, "WORKFLOW_EDIT", Environment.PRODUCTION);
            verifyNoInteractions(aiAgentTestFacade);
        }

        @Test
        void testTestAiAgentAllowsWhenTheWorkflowEditScopeInTheRequestedEnvironmentIsGranted() {
            when(permissionService.hasWorkflowScopeIfProjectWorkflow(
                WORKFLOW_ID, "WORKFLOW_EDIT", Environment.PRODUCTION)).thenReturn(true);

            SseEmitter sseEmitter = aiAgentTestApiController.testAiAgent(
                createRequest(Environment.PRODUCTION.ordinal()));

            assertThat(sseEmitter).isNotNull();

            verify(aiAgentTestFacade, timeout(5000)).executeAiAgentAction(
                WORKFLOW_ID, "aiAgent_1", Environment.PRODUCTION.ordinal(), "conversation-1", "hello", List.of());
        }

        @Test
        void testTestAiAgentDeniesAnEnvironmentOutsideTheEnum() {
            when(permissionService.hasWorkflowScopeIfProjectWorkflow(anyString(), anyString(), any()))
                .thenReturn(true);

            AiAgentTestRequest aiAgentTestRequest = createRequest(Environment.values().length);

            assertThatThrownBy(() -> aiAgentTestApiController.testAiAgent(aiAgentTestRequest))
                .isInstanceOf(AccessDeniedException.class);

            verify(permissionService, never()).hasWorkflowScopeIfProjectWorkflow(anyString(), anyString(), any());
            verifyNoInteractions(aiAgentTestFacade);
        }

        private static AiAgentTestRequest createRequest(long environmentId) {
            return new AiAgentTestRequest(WORKFLOW_ID, "aiAgent_1", environmentId, "conversation-1", "hello", null);
        }

        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        static class MethodSecurityConfiguration {

            @Bean
            PermissionService permissionService() {
                return mock(PermissionService.class, MockReset.withSettings(MockReset.AFTER));
            }
        }
    }
}
