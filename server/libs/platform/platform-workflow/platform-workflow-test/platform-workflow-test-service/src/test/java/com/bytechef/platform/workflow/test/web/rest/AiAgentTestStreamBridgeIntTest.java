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

import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.AI_AGENT_RESPONSE;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.PROVIDER_ERROR_MESSAGE;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.STREAMED_CHUNK;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.TOOL_NAME;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.TOOL_OUTPUT;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.createAwaitGatedJobSyncExecutor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.AiAgentCalls;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacade;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = TestWorkflowExecutorIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.execution.agent.max-subflow-depth=3", "bytechef.workflow.repository.jdbc.enabled=true"
    })
class AiAgentTestStreamBridgeIntTest {

    @Autowired
    private AiAgentCalls aiAgentCalls;

    @Autowired
    private AiAgentTestFacade aiAgentTestFacade;

    private MockMvc mockMvc;

    @Autowired
    private TestWorkflowExecutor testWorkflowExecutor;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        mockMvc = MockMvcBuilders.standaloneSetup(
            new AiAgentTestApiController(aiAgentTestFacade, testWorkflowExecutor))
            .build();
    }

    @AfterEach
    void afterEach() {
        aiAgentCalls.reset();

        for (Workflow workflow : workflowCrudRepository.findAll()) {
            workflowCrudRepository.deleteById(Objects.requireNonNull(workflow.getId()));
        }
    }

    @Test
    void testRunWithAToolCallSendsOneCardAndTheResult() throws Exception {
        List<SseEvent> sseEvents = getFinishedSseEvents(startRun());

        assertThat(sseEvents)
            .extracting(SseEvent::name)
            .containsExactly("start", "stream", AiAgentSseEventType.TOOL_EXECUTION, "result");
        assertThat(getEventData(sseEvents, "stream")).isEqualTo(STREAMED_CHUNK);
        assertThat(getEventData(sseEvents, "result")).isEqualTo(STREAMED_CHUNK);
        assertThat(getEventData(sseEvents, AiAgentSseEventType.TOOL_EXECUTION))
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsEntry("inputs", Map.of("query", "weather"))
            .containsEntry("output", TOOL_OUTPUT)
            .containsEntry("toolName", TOOL_NAME);
    }

    @Test
    void testPausedRunSendsTheResultAfterTheResume() throws Exception {
        aiAgentCalls.suspendNextCall();

        List<SseEvent> pausedSseEvents = getFinishedSseEvents(startRun());

        assertThat(pausedSseEvents)
            .extracting(SseEvent::name)
            .containsExactly("start", "stream", AiAgentSseEventType.APPROVAL_REQUEST, "suspended");

        String testId = getTestId(pausedSseEvents);

        List<ClusterElementCallEvent> resumedCallEvents = new CopyOnWriteArrayList<>();
        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        List<SseEvent> resumedSseEvents;

        try (AutoCloseable ignored = clusterElementCallRecorder.addListener(
            Long.parseLong(testId), resumedCallEvents::add)) {

            resumedSseEvents = getFinishedSseEvents(
                startStream(
                    post("/internal/ai-agent-tests/{testId}/resume", testId).content("{\"approved\": true}")));
        }

        assertThat(resumedSseEvents).containsExactly(
            new SseEvent("start", Map.of("testId", testId, "resumed", true)),
            new SseEvent("stream", AI_AGENT_RESPONSE), new SseEvent("result", AI_AGENT_RESPONSE));
        assertThat(resumedCallEvents)
            .extracting(ClusterElementCallEvent::record)
            .singleElement()
            .satisfies(callRecord -> {
                assertThat(callRecord.status()).isEqualTo(ClusterElementCallRecord.Status.COMPLETED);
                assertThat(callRecord.output()).isEqualTo(TOOL_OUTPUT);
                assertThat(callRecord.toolName()).isNull();
            });
    }

    @Test
    void testStoppedRunSendsAborted() throws Exception {
        aiAgentCalls.blockNextCall();

        MvcResult mvcResult = startRun();

        await().until(() -> getSseEvents(mvcResult).size() == 2);

        mockMvc.perform(post("/internal/ai-agent-tests/{testId}/stop", getTestId(getSseEvents(mvcResult))))
            .andExpect(status().isOk());

        List<SseEvent> sseEvents = getFinishedSseEvents(mvcResult);

        assertThat(sseEvents)
            .extracting(SseEvent::name)
            .containsExactly("start", "stream", "error");
        assertThat(getEventData(sseEvents, "error")).isEqualTo("Aborted");
    }

    @Test
    void testStopCancelsTheStreamBeforeItsNextToolStep() throws Exception {
        aiAgentCalls.streamNextCallUntilToolStep();

        MvcResult mvcResult = startRun();

        await().until(() -> getSseEvents(mvcResult).size() == 2);

        mockMvc.perform(post("/internal/ai-agent-tests/{testId}/stop", getTestId(getSseEvents(mvcResult))))
            .andExpect(status().isOk());

        List<SseEvent> sseEvents = getFinishedSseEvents(mvcResult);

        assertThat(sseEvents)
            .extracting(SseEvent::name)
            .containsExactly("start", "stream", "error");
        assertThat(getEventData(sseEvents, "error")).isEqualTo("Aborted");

        assertStreamCancelledBeforeItsToolStep();
    }

    @Test
    void testRunPublishesNoProgress() throws Exception {
        aiAgentCalls.streamNextCallUntilToolStep();

        List<Object> progressEvents = new CopyOnWriteArrayList<>();

        mockMvc = MockMvcBuilders.standaloneSetup(
            new AiAgentTestApiController(
                createBridgeWrappingFacade(
                    sseStreamBridge -> new ProgressRecordingSseStreamBridge(sseStreamBridge, progressEvents)),
                testWorkflowExecutor))
            .build();

        MvcResult mvcResult = startRun();

        await().until(() -> getSseEvents(mvcResult).size() == 2);

        await().during(Duration.ofMillis(1500))
            .atMost(Duration.ofSeconds(5))
            .until(progressEvents::isEmpty);

        mockMvc.perform(post("/internal/ai-agent-tests/{testId}/stop", getTestId(getSseEvents(mvcResult))))
            .andExpect(status().isOk());

        getFinishedSseEvents(mvcResult);
    }

    @Test
    void testTimeLimitCancelsTheStreamBeforeItsNextToolStep() throws Exception {
        aiAgentCalls.streamNextCallUntilToolStep();

        JobSyncExecutor jobSyncExecutor = (JobSyncExecutor) Objects.requireNonNull(
            ReflectionTestUtils.getField(testWorkflowExecutor, "jobSyncExecutor"));

        JobSyncExecutor awaitGatedJobSyncExecutor = createAwaitGatedJobSyncExecutor(
            jobSyncExecutor, () -> await().until(aiAgentCalls::isStreamStarted));

        ReflectionTestUtils.setField(awaitGatedJobSyncExecutor, "timeout", 1L);
        ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", awaitGatedJobSyncExecutor);

        List<SseEvent> sseEvents;

        try {
            sseEvents = getFinishedSseEvents(startRun());
        } finally {
            ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", jobSyncExecutor);
        }

        assertThat(sseEvents)
            .extracting(SseEvent::name)
            .containsExactly("start", "stream", "error");
        assertThat(getEventData(sseEvents, "error")).asString()
            .startsWith("The test run was stopped after");

        assertStreamCancelledBeforeItsToolStep();
    }

    @Test
    void testStreamFailureSendsTheErrorOfTheProvider() throws Exception {
        aiAgentCalls.failNextCall();

        List<SseEvent> sseEvents = getFinishedSseEvents(startRun());

        assertThat(sseEvents)
            .extracting(SseEvent::name)
            .containsExactly("start", "stream", "error");
        assertThat(getEventData(sseEvents, "error")).isEqualTo(PROVIDER_ERROR_MESSAGE);
    }

    private void assertStreamCancelledBeforeItsToolStep() throws InterruptedException {
        boolean streamCancelled = aiAgentCalls.awaitStreamCancelled(10, TimeUnit.SECONDS);

        assertThat(aiAgentCalls.releaseToolStep()).isZero();
        assertThat(streamCancelled).isTrue();
    }

    private AiAgentTestFacade createBridgeWrappingFacade(UnaryOperator<SseStreamBridge> sseStreamBridgeWrapper) {
        AiAgentTestFacade bridgeWrappingFacade = mock(AiAgentTestFacade.class);

        doAnswer(invocation -> {
            Function<String, SseStreamBridge> sseStreamBridgeFactory = invocation.getArgument(6);

            aiAgentTestFacade.startAiAgentTest(
                invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                invocation.getArgument(3), invocation.getArgument(4), invocation.getArgument(5),
                key -> sseStreamBridgeWrapper.apply(sseStreamBridgeFactory.apply(key)),
                invocation.getArgument(7), invocation.getArgument(8));

            return null;
        }).when(bridgeWrappingFacade)
            .startAiAgentTest(any(), any(), anyLong(), any(), any(), any(), any(), any(), any());

        return bridgeWrappingFacade;
    }

    private static @Nullable Object getEventData(List<SseEvent> sseEvents, String name) {
        return sseEvents.stream()
            .filter(sseEvent -> name.equals(sseEvent.name()))
            .map(SseEvent::data)
            .findFirst()
            .orElseThrow();
    }

    private static List<SseEvent> getFinishedSseEvents(MvcResult mvcResult) throws Exception {
        mvcResult.getAsyncResult(20000);

        return getSseEvents(mvcResult);
    }

    private static List<SseEvent> getSseEvents(MvcResult mvcResult) throws Exception {
        MockHttpServletResponse response = mvcResult.getResponse();

        String body = response.getContentAsString(StandardCharsets.UTF_8);

        List<SseEvent> sseEvents = new ArrayList<>();
        int blockStart = 0;

        for (int blockEnd = body.indexOf("\n\n"); blockEnd >= 0; blockEnd = body.indexOf("\n\n", blockStart)) {
            String block = body.substring(blockStart, blockEnd);

            String[] lines = block.split("\n");

            sseEvents.add(
                new SseEvent(
                    lines[0].substring("event:".length()), JsonUtils.read(lines[1].substring("data:".length()))));

            blockStart = blockEnd + 2;
        }

        return sseEvents;
    }

    private static String getTestId(List<SseEvent> sseEvents) {
        Map<?, ?> startData = (Map<?, ?>) Objects.requireNonNull(getEventData(sseEvents, "start"));

        return (String) startData.get("testId");
    }

    private MvcResult startRun() throws Exception {
        Workflow workflow = workflowService.create(
            """
                {
                    "tasks": [
                        {"name": "aiAgent1", "type": "aiAgent/v1/streamChat", "parameters": {}}
                    ]
                }
                """,
            Workflow.Format.JSON, Workflow.SourceType.JDBC);

        String content = JsonUtils.write(
            Map.of(
                "workflowId", Objects.requireNonNull(workflow.getId()), "workflowNodeName", "aiAgent1",
                "environmentId", Environment.STAGING.ordinal(), "conversationId", "conversation-1", "message", "Hello",
                "attachments", List.of()));

        return startStream(post("/internal/ai-agent-tests").content(content));
    }

    private MvcResult startStream(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        return mockMvc.perform(
            requestBuilder.contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andReturn();
    }

    private record ProgressRecordingSseStreamBridge(SseStreamBridge sseStreamBridge, List<Object> progressEvents)
        implements SseStreamBridge {

        @Override
        public void onError(Throwable throwable) {
            sseStreamBridge.onError(throwable);
        }

        @Override
        public void onEvent(Object payload) {
            if (payload instanceof Map<?, ?> event && "progress".equals(event.get("event"))) {
                progressEvents.add(payload);
            }

            sseStreamBridge.onEvent(payload);
        }

        @Override
        public boolean receivesProgress() {
            return sseStreamBridge.receivesProgress();
        }
    }

    private record SseEvent(String name, @Nullable Object data) {
    }
}
