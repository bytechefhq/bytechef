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

package com.bytechef.component.ai.agent.action;

import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createActionContext;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createToolCallingManagerFactory;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.textResponse;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.toolCallResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsTaskTool;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsStreamPerformFunction;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentStopTest {

    private static final String NEXT_WORK_TOOL_NAME = "nextWork";
    private static final String PAUSE_TOOL_NAME = "pause";
    private static final String WORK_TOOL_NAME = "work";

    private static final AtomicInteger JOB_ID_SEQUENCE = new AtomicInteger(839_500);

    private final Map<String, AgentRun> agentRuns = new ConcurrentHashMap<>();
    private ActionDefinition chatActionDefinition;
    private ActionDefinition streamChatActionDefinition;

    @BeforeEach
    void setUp() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService();

        chatActionDefinition = AiAgentChatAction.of(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
            List.of(),
            List.of(), List.of());
        streamChatActionDefinition = AiAgentStreamChatAction.of(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
            List.of(),
            List.of(), List.of());
    }

    @AfterEach
    void tearDown() throws Exception {
        for (AgentRun agentRun : agentRuns.values()) {
            agentRun.close();
        }
    }

    @ParameterizedTest
    @EnumSource(InterruptedWork.class)
    void testABackgroundSubagentCallsNoToolAfterItsRunIsStopped(InterruptedWork interruptedWork) throws Exception {
        AgentRun agentRun = startRun("stopped", true, ParentTurn.WAITS, interruptedWork);

        agentRun.start(false);

        assertStopEndsTheSubagent(agentRun);
    }

    @ParameterizedTest
    @EnumSource(InterruptedWork.class)
    void testABackgroundSubagentCallsNoToolAfterItsStreamedRunIsStopped(InterruptedWork interruptedWork)
        throws Exception {

        AgentRun agentRun = startRun("stopped", true, ParentTurn.WAITS, interruptedWork);

        agentRun.start(true);

        assertStopEndsTheSubagent(agentRun);
    }

    @ParameterizedTest
    @EnumSource(
        value = InterruptedWork.class, names = "HIDES_THE_INTERRUPT_ON_PURPOSE", mode = EnumSource.Mode.EXCLUDE)
    void testAForegroundSubagentCallsNoToolAfterItsRunIsStoppedUnlessAToolHidesTheInterruptOnPurpose(
        InterruptedWork interruptedWork) throws Exception {
        AgentRun agentRun = startRun("stopped", false, ParentTurn.WAITS, interruptedWork);

        agentRun.start(false);

        assertStopEndsTheSubagent(agentRun);
    }

    @ParameterizedTest
    @EnumSource(InterruptedWork.class)
    void testAForegroundSubagentCallsNoToolAfterItsStreamedRunIsStopped(InterruptedWork interruptedWork)
        throws Exception {

        AgentRun agentRun = startRun("stopped", false, ParentTurn.WAITS, interruptedWork);

        agentRun.start(true);

        assertStopEndsTheSubagent(agentRun);
    }

    @Test
    void testABackgroundSubagentCallsNoToolWhileItsStoppedParentIsStillRunning() throws Exception {
        AgentRun agentRun = startRun("running", true, ParentTurn.KEEPS_RUNNING, InterruptedWork.FAILS);

        agentRun.start(false);

        agentRun.awaitWorking();

        agentRun.parentThread.interrupt();

        agentRun.releaseWork.countDown();

        await(agentRun.subagentEnded);

        assertThat(agentRun.parentEnded.getCount()).isEqualTo(1);
        assertThat(agentRun.workInterrupted).isFalse();
        assertThat(agentRun.nextWorkCalls).hasValue(0);

        agentRun.releaseParent.countDown();

        await(agentRun.parentEnded);
    }

    @Test
    void testABackgroundSubagentOfAnotherRunContinues() throws Exception {
        for (boolean streamed : List.of(false, true)) {
            AgentRun stoppedRun = startRun("stopped" + streamed, true, ParentTurn.WAITS, InterruptedWork.FAILS);
            AgentRun otherRun = startRun("other" + streamed, true, ParentTurn.WAITS, InterruptedWork.FAILS);

            stoppedRun.start(streamed);
            otherRun.start(streamed);

            otherRun.awaitWorking();

            assertStopEndsTheSubagent(stoppedRun);

            assertSubagentFinishes(otherRun);
        }
    }

    @Test
    void testABackgroundSubagentContinuesAfterItsParentFinishes() throws Exception {
        for (boolean streamed : List.of(false, true)) {
            AgentRun agentRun = startRun("finished" + streamed, true, ParentTurn.FINISHES, InterruptedWork.FAILS);

            agentRun.start(streamed);

            await(agentRun.parentEnded);

            assertSubagentFinishes(agentRun);
        }
    }

    @Test
    void testABackgroundSubagentContinuesAfterItsParentPauses() throws Exception {
        for (boolean streamed : List.of(false, true)) {
            AgentRun agentRun = startRun("paused" + streamed, true, ParentTurn.PAUSES, InterruptedWork.FAILS);

            agentRun.start(streamed);

            await(agentRun.parentEnded);

            assertThat(agentRun.suspendReference.get()).isNotNull();

            assertSubagentFinishes(agentRun);
        }
    }

    private static void assertStopEndsTheSubagent(AgentRun agentRun) throws Exception {
        agentRun.awaitWorking();

        agentRun.stop();

        agentRun.releaseWork.countDown();

        await(agentRun.subagentEnded);

        assertThat(agentRun.nextWorkCalls).hasValue(0);
        assertThat(agentRun.subagentModelCalls).hasValue(1);

        if (agentRun.parentThread != null) {
            await(agentRun.parentEnded);

            assertThat(agentRun.parentInterrupted).isTrue();

            if (agentRun.background) {
                assertThat(agentRun.parentException).hasRootCauseInstanceOf(InterruptedException.class);
            } else {
                assertThat(agentRun.parentException).isInstanceOf(CancellationException.class);
            }
        }
    }

    private static void assertSubagentFinishes(AgentRun agentRun) throws Exception {
        await(agentRun.workStarted);

        agentRun.releaseWork.countDown();

        await(agentRun.subagentEnded);

        assertThat(agentRun.workInterrupted).isFalse();
        assertThat(agentRun.nextWorkCalls).hasValue(1);
        assertThat(agentRun.subagentModelCalls).hasValue(2);
    }

    private static void await(CountDownLatch latch) throws InterruptedException {
        assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
    }

    private AgentRun startRun(
        String name, boolean background, ParentTurn parentTurn, InterruptedWork interruptedWork) {

        AgentRun agentRun = new AgentRun(name, background, parentTurn, interruptedWork);

        agentRuns.put(name, agentRun);

        return agentRun;
    }

    private AgentRun getAgentRun(Prompt prompt) {
        for (Message message : prompt.getInstructions()) {
            if (message instanceof UserMessage userMessage) {
                AgentRun agentRun = agentRuns.get(Objects.requireNonNull(userMessage.getText()));

                if (agentRun != null) {
                    return agentRun;
                }
            }
        }

        throw new IllegalStateException("No run for " + prompt);
    }

    private static boolean isAfterToolCalls(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();

        return messages.getLast() instanceof ToolResponseMessage;
    }

    private ClusterElementDefinitionService createClusterElementDefinitionService() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        mockModel(clusterElementDefinitionService, "parentModel", new ParentChatModel());
        mockModel(clusterElementDefinitionService, "subagentModel", new SubagentChatModel());

        AiAgentUtilsTaskTool aiAgentUtilsTaskTool = new AiAgentUtilsTaskTool(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, List.of(), List.of());

        when(clusterElementDefinitionService.<MultipleConnectionsToolCallbackProviderFunction>getClusterElement(
            "aiAgentUtils", 1, "taskTool")).thenReturn(aiAgentUtilsTaskTool.clusterElementDefinition.getElement());

        ToolCallbackProviderFunction workToolsFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(
                toolCallback(WORK_TOOL_NAME, toolInput -> getAgentRun(toolInput).work()),
                toolCallback(NEXT_WORK_TOOL_NAME, toolInput -> getAgentRun(toolInput).nextWork()));

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            "testComponent", 1, "workTools")).thenReturn(workToolsFunction);

        ToolCallbackProviderFunction pauseToolFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(
                toolCallback(PAUSE_TOOL_NAME, toolInput -> pause((ActionContext) context)));

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            "testComponent", 1, "pauseTool")).thenReturn(pauseToolFunction);

        return clusterElementDefinitionService;
    }

    private static void mockModel(
        ClusterElementDefinitionService clusterElementDefinitionService, String clusterElementName,
        ChatModel chatModel) throws Exception {

        ModelFunction modelFunction = mock(ModelFunction.class);

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement("testComponent", 1, clusterElementName))
            .thenReturn(modelFunction);
        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> chatModel);
    }

    private AgentRun getAgentRun(String toolInput) {
        for (AgentRun agentRun : agentRuns.values()) {
            if (toolInput.contains("\"" + agentRun.name + "\"")) {
                return agentRun;
            }
        }

        throw new IllegalStateException("No run for " + toolInput);
    }

    private static String pause(ActionContext actionContext) {
        Instant now = Instant.now();

        actionContext.suspend(new ActionContext.Suspend(Map.of(), now.plusSeconds(60)));

        return ToolSuspension.suspendedToolResult(actionContext);
    }

    private static ToolCallback toolCallback(String name, Function<String, String> function) {
        ToolDefinition toolDefinition = ToolDefinition.builder()
            .name(name)
            .description(name)
            .inputSchema("{\"type\":\"object\"}")
            .build();

        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return toolDefinition;
            }

            @Override
            public String call(String toolInput) {
                return function.apply(toolInput);
            }
        };
    }

    private static Parameters createExtensions() {
        Map<String, Object> subagent = Map.of(
            "name", "subagent_1", "type", "aiAgentUtils/v1/subagentTool",
            "parameters", Map.of("subagentName", "Worker", "description", "Works", "instructions", "Work."),
            "clusterElements",
            Map.of(
                "model", Map.of("name", "model_2", "type", "testComponent/v1/subagentModel", "parameters", Map.of()),
                "tools",
                List.of(Map.of("name", "workTools_1", "type", "testComponent/v1/workTools", "parameters", Map.of()))));

        return MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "model",
                    Map.of("name", "model_1", "type", "testComponent/v1/parentModel", "parameters", Map.of()),
                    "tools",
                    List.of(
                        Map.of(
                            "name", "taskTool_1", "type", "aiAgentUtils/v1/taskTool", "parameters", Map.of(),
                            "clusterElements", Map.of("subagent", List.of(subagent))),
                        Map.of(
                            "name", "pauseTool_1", "type", "testComponent/v1/pauseTool", "parameters", Map.of())))));
    }

    private enum InterruptedWork {

        FAILS, HIDES_THE_INTERRUPT_ON_PURPOSE, RETURNS_AND_KEEPS_THE_INTERRUPT
    }

    private enum ParentTurn {

        FINISHES, KEEPS_RUNNING, PAUSES, WAITS
    }

    private final class AgentRun {

        private final boolean background;
        private final InterruptedWork interruptedWork;
        private final long jobId = JOB_ID_SEQUENCE.incrementAndGet();
        private final String name;
        private final AtomicInteger nextWorkCalls = new AtomicInteger();
        private final CountDownLatch parentEnded = new CountDownLatch(1);
        private volatile @Nullable Exception parentException;
        private volatile boolean parentInterrupted;
        private final ParentTurn parentTurn;
        private final CountDownLatch parentWaiting = new CountDownLatch(1);
        private @Nullable Thread parentThread;
        private final AutoCloseable recorderListener;
        private final CountDownLatch releaseParent = new CountDownLatch(1);
        private final CountDownLatch releaseWork = new CountDownLatch(1);
        private final CountDownLatch subagentEnded = new CountDownLatch(1);
        private final AtomicInteger subagentModelCalls = new AtomicInteger();
        private final AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();
        private final List<Runnable> timeoutListeners = new CopyOnWriteArrayList<>();
        private volatile boolean workInterrupted;
        private final CountDownLatch workStarted = new CountDownLatch(1);

        private AgentRun(
            String name, boolean background, ParentTurn parentTurn, InterruptedWork interruptedWork) {

            this.background = background;
            this.interruptedWork = interruptedWork;
            this.name = name;
            this.parentTurn = parentTurn;

            ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

            this.recorderListener = clusterElementCallRecorder.addListener(jobId, event -> {
                String workflowNodeName = event.call()
                    .workflowNodeName();

                if ("subagent_1".equals(workflowNodeName) && event.type() != ClusterElementCallEvent.Type.STARTED) {
                    subagentEnded.countDown();
                }
            });
        }

        private void awaitWorking() throws InterruptedException {
            await(workStarted);

            if (background) {
                await(parentWaiting);
            }
        }

        private void close() throws Exception {
            recorderListener.close();
            releaseParent.countDown();
            releaseWork.countDown();

            Thread thread = parentThread;

            if (thread != null) {
                thread.interrupt();
            }

            timeoutListeners.forEach(Runnable::run);

            ClusterElementCallRecorder.getInstance()
                .drain(jobId);
        }

        private ActionContextAware createRunActionContext() {
            ActionContextAware actionContext = createActionContext(suspendReference);

            when(actionContext.getJobId()).thenReturn(jobId);
            when(actionContext.getTaskExecutionId()).thenReturn(jobId);

            return actionContext;
        }

        private String nextWork() {
            nextWorkCalls.incrementAndGet();

            return "next work done";
        }

        private void start(boolean streamed) throws Exception {
            Parameters inputParameters = MockParametersFactory.create(Map.of("format", "SIMPLE", "userPrompt", name));
            Map<String, ComponentConnection> componentConnections = Map.of(
                "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));
            ActionContextAware actionContext = createRunActionContext();

            if (streamed) {
                MultipleConnectionsStreamPerformFunction performFunction =
                    (MultipleConnectionsStreamPerformFunction) streamChatActionDefinition.getPerform()
                        .orElseThrow();

                SseEmitterHandler sseEmitterHandler = performFunction.apply(
                    inputParameters, componentConnections, createExtensions(), actionContext);

                sseEmitterHandler.handle(new RunSseEmitter(this));

                return;
            }

            MultipleConnectionsPerformFunction performFunction =
                (MultipleConnectionsPerformFunction) chatActionDefinition.getPerform()
                    .orElseThrow();

            parentThread = Thread.ofVirtual()
                .start(() -> {
                    try {
                        performFunction.apply(inputParameters, componentConnections, createExtensions(), actionContext);
                    } catch (Exception exception) {
                        parentException = exception;
                    } finally {
                        Thread thread = Thread.currentThread();

                        parentInterrupted = thread.isInterrupted();

                        parentEnded.countDown();
                    }
                });
        }

        private void stop() throws InterruptedException {
            Thread thread = parentThread;

            if (thread == null) {
                timeoutListeners.forEach(Runnable::run);

                return;
            }

            thread.interrupt();

            if (background) {
                await(parentEnded);
            }
        }

        private String work() {
            workStarted.countDown();

            try {
                releaseWork.await();
            } catch (InterruptedException interruptedException) {
                workInterrupted = true;

                if (interruptedWork == InterruptedWork.FAILS) {
                    throw new IllegalStateException("The work was interrupted", interruptedException);
                }

                if (interruptedWork == InterruptedWork.RETURNS_AND_KEEPS_THE_INTERRUPT) {
                    Thread thread = Thread.currentThread();

                    thread.interrupt();
                }

                return "work was cut short";
            }

            return "work done";
        }
    }

    private final class ParentChatModel implements ChatModel {

        @Override
        public ChatResponse call(Prompt prompt) {
            AgentRun agentRun = getAgentRun(prompt);

            if (isWaiting(prompt, agentRun)) {
                agentRun.parentWaiting.countDown();

                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException interruptedException) {
                    throw new IllegalStateException("The request was interrupted", interruptedException);
                }
            }

            if (isAfterToolCalls(prompt) && agentRun.parentTurn == ParentTurn.KEEPS_RUNNING) {
                agentRun.parentWaiting.countDown();

                while (agentRun.releaseParent.getCount() > 0) {
                    Thread.yield();
                }
            }

            return respond(prompt, agentRun);
        }

        @Override
        public ToolCallingChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            AgentRun agentRun = getAgentRun(prompt);

            if (isWaiting(prompt, agentRun)) {
                return Flux.<ChatResponse>never()
                    .doOnSubscribe(subscription -> agentRun.parentWaiting.countDown());
            }

            return Flux.just(respond(prompt, agentRun));
        }

        private static boolean isWaiting(Prompt prompt, AgentRun agentRun) {
            return isAfterToolCalls(prompt) && agentRun.parentTurn == ParentTurn.WAITS;
        }

        private static ChatResponse respond(Prompt prompt, AgentRun agentRun) {
            if (isAfterToolCalls(prompt)) {
                return textResponse("answer");
            }

            List<AssistantMessage.ToolCall> toolCalls = new ArrayList<>();

            toolCalls.add(
                new AssistantMessage.ToolCall(
                    "call_1", "function", "Task",
                    ("{\"description\": \"Work\", \"prompt\": \"%s\", \"subagent_type\": \"Worker\", " +
                        "\"run_in_background\": %s}")
                            .formatted(agentRun.name, agentRun.background)));

            if (agentRun.parentTurn == ParentTurn.PAUSES) {
                toolCalls.add(new AssistantMessage.ToolCall("call_2", "function", PAUSE_TOOL_NAME, "{}"));
            }

            return toolCallResponse(toolCalls.toArray(AssistantMessage.ToolCall[]::new));
        }
    }

    private static final class RunSseEmitter implements SseEmitter {

        private final AgentRun agentRun;

        private RunSseEmitter(AgentRun agentRun) {
            this.agentRun = agentRun;
        }

        @Override
        public void addTimeoutListener(Runnable timeoutListener) {
            agentRun.timeoutListeners.add(timeoutListener);
        }

        @Override
        public void complete() {
            agentRun.parentEnded.countDown();
        }

        @Override
        public void error(Throwable throwable) {
            agentRun.parentEnded.countDown();
        }

        @Override
        public void send(Object data) {
            assertThat(data).isNotNull();
        }

        @Override
        public void setOutput(Object output) {
            assertThat(output).isNotNull();
        }
    }

    private final class SubagentChatModel implements ChatModel {

        @Override
        public ChatResponse call(Prompt prompt) {
            AgentRun agentRun = getAgentRun(prompt);

            agentRun.subagentModelCalls.incrementAndGet();

            if (isAfterToolCalls(prompt)) {
                return textResponse("worked");
            }

            String toolInput = "{\"run\": \"%s\"}".formatted(agentRun.name);

            return toolCallResponse(
                new AssistantMessage.ToolCall("call_1", "function", WORK_TOOL_NAME, toolInput),
                new AssistantMessage.ToolCall("call_2", "function", NEXT_WORK_TOOL_NAME, toolInput));
        }

        @Override
        public ToolCallingChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }
    }
}
