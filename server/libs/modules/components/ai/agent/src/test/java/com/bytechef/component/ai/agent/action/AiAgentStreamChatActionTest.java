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

import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.COMPONENT_DISABLED_MESSAGE;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.CONVERSATION_ID;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.LOOK_UP_TOOL_NAME;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.LOOK_UP_TOOL_RESULT;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.SUSPENDING_TOOL_NAME;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.SUSPEND_THEN_FAIL_TOOL_NAME;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.USER_PROMPT;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createActionContext;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createChatModel;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createClusterElementDefinitionService;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createConnectionParameters;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createExtensions;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createInputParameters;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createInputParametersWithoutResponse;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createToolCallingManagerFactory;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.disableTestTools;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.findLastToolResponseMessage;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.mockJson;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.textResponse;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.toPersistedContinueParameters;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.toolCallResponse;
import static com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.agent.action.event.ToolExecutionEvent;
import com.bytechef.component.ai.agent.action.event.listener.ToolExecutionListener;
import com.bytechef.component.ai.agent.tool.AgentToolSuspension;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.ai.agent.tool.PendingToolCall;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.Context;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.ai.tool.AiAgentToolContext.SseTransport;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageContextThreadLocalAccessor;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsStreamPerformFunction;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.context.EnvironmentContextThreadLocalAccessor;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.TenantContextThreadLocalAccessor;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.context.ContextRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.reactivestreams.Subscription;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;

/**
 * Tests for {@link AiAgentStreamChatAction#createSseHandler} covering buffered-event replay, cancel-on-send-failure,
 * upstream-error propagation, and timeout-cancel wiring, and for {@link AiAgentStreamChatAction#withCallerContext}
 * carrying the caller's security context onto the late, off-thread subscription that runs tool calls.
 *
 * @author Ivica Cardic
 */
class AiAgentStreamChatActionTest {

    @Test
    void testExecutionContextCarriesTenantToSchedulerThreads() {
        ContextRegistry.getInstance()
            .registerThreadLocalAccessor(new TenantContextThreadLocalAccessor());

        Hooks.enableAutomaticContextPropagation();

        try {
            Flux<Object> tenantIdFlux = TenantContext.callWithTenantId(
                "tenantA", () -> AiAgentStreamChatAction.withExecutionContext(
                    Flux.<Object>just("event")
                        .publishOn(Schedulers.boundedElastic())
                        .map(event -> TenantContext.getCurrentTenantId())));

            assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
            assertThat(tenantIdFlux.blockLast()).isEqualTo("tenantA");
        } finally {
            Hooks.disableAutomaticContextPropagation();

            ContextRegistry.getInstance()
                .removeThreadLocalAccessor(TenantContextThreadLocalAccessor.KEY);
        }
    }

    @Test
    void testExecutionContextCarriesEnvironmentToSchedulerThreads() {
        ContextRegistry contextRegistry = ContextRegistry.getInstance();

        contextRegistry.registerThreadLocalAccessor(new EnvironmentContextThreadLocalAccessor());

        Hooks.enableAutomaticContextPropagation();

        try {
            EnvironmentContext.set(Environment.STAGING);

            Flux<Object> environmentFlux = AiAgentStreamChatAction.withExecutionContext(
                Flux.<Object>just("event")
                    .publishOn(Schedulers.boundedElastic())
                    .map(event -> EnvironmentContext.getCurrentEnvironment()));

            EnvironmentContext.clear();

            assertThat(environmentFlux.blockLast()).isEqualTo(Environment.STAGING);
        } finally {
            EnvironmentContext.clear();

            Hooks.disableAutomaticContextPropagation();

            contextRegistry.removeThreadLocalAccessor(EnvironmentContextThreadLocalAccessor.KEY);
        }
    }

    @Test
    void testExecutionContextCarriesAiUsageToSchedulerThreads() {
        ContextRegistry contextRegistry = ContextRegistry.getInstance();

        contextRegistry.registerThreadLocalAccessor(new AiUsageContextThreadLocalAccessor());

        Hooks.enableAutomaticContextPropagation();

        try {
            AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
                .jobId(5L)
                .build();

            Flux<Object> jobIdFlux = AiUsageContextHolder.callWith(
                aiUsageContext, () -> AiAgentStreamChatAction.withExecutionContext(
                    Flux.<Object>just("event")
                        .publishOn(Schedulers.boundedElastic())
                        .map(event -> {
                            AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

                            return currentAiUsageContext == null ? "none" : currentAiUsageContext.jobId();
                        })));

            assertThat(AiUsageContextHolder.fetchCurrent()).isNull();
            assertThat(jobIdFlux.blockLast()).isEqualTo(5L);
        } finally {
            Hooks.disableAutomaticContextPropagation();

            contextRegistry.removeThreadLocalAccessor(AiUsageContextThreadLocalAccessor.KEY);
        }
    }

    @Test
    void testBufferedEventsAreReplayedOnceEmitterBinds() {
        SseTransport sseTransport = new SseTransport();

        Map<String, @Nullable Object> firstBuffered = new LinkedHashMap<>();
        firstBuffered.put("__eventType", "tool_execution");
        firstBuffered.put("toolName", "lookupCustomer");

        Map<String, @Nullable Object> secondBuffered = new LinkedHashMap<>();
        secondBuffered.put("__eventType", "tool_execution");
        secondBuffered.put("toolName", "createTicket");

        sseTransport.send(firstBuffered);
        sseTransport.send(secondBuffered);

        ActionContext context = mock(ActionContext.class);
        SseEmitter emitter = mock(SseEmitter.class);

        Flux<Object> emptyUpstream = Flux.empty();

        AiAgentStreamChatAction
            .createSseHandler(emptyUpstream, sseTransport, context)
            .handle(emitter);

        InOrder inOrder = inOrder(emitter);

        inOrder.verify(emitter)
            .send(firstBuffered);
        inOrder.verify(emitter)
            .send(secondBuffered);

        Map<String, @Nullable Object> afterBinding = Map.of("toolName", "sendEmail");

        sseTransport.send(afterBinding);

        verify(emitter).send(afterBinding);
    }

    @Test
    void testBufferedEventThatFailsToSendIsLoggedAndTheRestAreStillSent() {
        SseTransport sseTransport = new SseTransport();

        Map<String, @Nullable Object> failingBuffered = Map.of("toolName", "lookupCustomer");
        Map<String, @Nullable Object> nextBuffered = Map.of("toolName", "createTicket");

        sseTransport.send(failingBuffered);
        sseTransport.send(nextBuffered);

        ActionContext context = mock(ActionContext.class);
        SseEmitter emitter = mock(SseEmitter.class);

        doThrow(new RuntimeException("client disconnected"))
            .when(emitter)
            .send(failingBuffered);

        AiAgentStreamChatAction
            .createSseHandler(Flux.empty(), sseTransport, context)
            .handle(emitter);

        verify(emitter).send(nextBuffered);
        verify(context, atLeastOnce()).log(any());
    }

    @Test
    void testSendFailureOnStreamItemCancelsSubscriptionAndLogsAtWarn() {
        SseTransport sseTransport = new SseTransport();
        ActionContext context = mock(ActionContext.class);
        SseEmitter emitter = mock(SseEmitter.class);

        Sinks.Many<Object> sink = Sinks.many()
            .multicast()
            .onBackpressureBuffer();

        doThrow(new RuntimeException("client disconnected"))
            .when(emitter)
            .send("first");

        AiAgentStreamChatAction
            .createSseHandler(sink.asFlux(), sseTransport, context)
            .handle(emitter);

        sink.tryEmitNext("first");
        sink.tryEmitNext("second");

        verify(emitter).send("first");
        verify(emitter, never()).send("second");
        verify(context, atLeastOnce()).log(any());
    }

    @Test
    void testUpstreamErrorPropagatesToEmitterError() {
        SseTransport sseTransport = new SseTransport();
        ActionContext context = mock(ActionContext.class);
        SseEmitter emitter = mock(SseEmitter.class);

        RuntimeException upstreamFailure = new RuntimeException("LLM provider timeout");

        Flux<Object> failingUpstream = Flux.error(upstreamFailure);

        AiAgentStreamChatAction
            .createSseHandler(failingUpstream, sseTransport, context)
            .handle(emitter);

        ArgumentCaptor<Throwable> throwableCaptor = ArgumentCaptor.forClass(Throwable.class);

        verify(emitter).error(throwableCaptor.capture());
        verify(emitter, never()).complete();

        assertThat(throwableCaptor.getValue()).isSameAs(upstreamFailure);
    }

    @Test
    void testErrorAfterTheTimeoutIsNotReported() {
        SseTransport sseTransport = new SseTransport();
        ActionContext context = mock(ActionContext.class);
        SseEmitter emitter = mock(SseEmitter.class);

        Flux<Object> upstream = Flux.from(subscriber -> subscriber.onSubscribe(new Subscription() {

            @Override
            public void request(long count) {
                subscriber.onNext("before-timeout");
            }

            @Override
            public void cancel() {
                subscriber.onError(new CancellationException());
            }
        }));

        ArgumentCaptor<Runnable> timeoutListenerCaptor = ArgumentCaptor.forClass(Runnable.class);

        AiAgentStreamChatAction
            .createSseHandler(upstream, sseTransport, context)
            .handle(emitter);

        verify(emitter).addTimeoutListener(timeoutListenerCaptor.capture());

        Runnable timeoutListener = timeoutListenerCaptor.getValue();

        timeoutListener.run();

        verify(emitter, never()).error(any());
    }

    @Test
    void testTimeoutListenerCancelsUpstreamSubscription() {
        SseTransport sseTransport = new SseTransport();
        ActionContext context = mock(ActionContext.class);
        SseEmitter emitter = mock(SseEmitter.class);

        Sinks.Many<Object> sink = Sinks.many()
            .multicast()
            .onBackpressureBuffer();

        ArgumentCaptor<Runnable> timeoutListenerCaptor = ArgumentCaptor.forClass(Runnable.class);

        AiAgentStreamChatAction
            .createSseHandler(sink.asFlux(), sseTransport, context)
            .handle(emitter);

        verify(emitter).addTimeoutListener(timeoutListenerCaptor.capture());

        sink.tryEmitNext("before-timeout");

        verify(emitter).send("before-timeout");

        timeoutListenerCaptor.getValue()
            .run();

        sink.tryEmitNext("after-timeout");

        verify(emitter, times(1)).send("before-timeout");
        verify(emitter, never()).send("after-timeout");
    }

    @Test
    void testStreamCompletionCallsEmitterComplete() {
        SseTransport sseTransport = new SseTransport();
        ActionContext context = mock(ActionContext.class);
        SseEmitter emitter = mock(SseEmitter.class);

        Flux<Object> finiteUpstream = Flux.just("chunk-1", "chunk-2");

        AiAgentStreamChatAction
            .createSseHandler(finiteUpstream, sseTransport, context)
            .handle(emitter);

        verify(emitter).send("chunk-1");
        verify(emitter).send("chunk-2");
        verify(emitter).complete();
        verify(emitter, never()).error(any());
    }

    @Test
    void testStreamCompletionSetsTheOutputBeforeCompleting() {
        SseEmitter emitter = mock(SseEmitter.class);

        AiAgentStreamChatAction
            .createSseHandler(Flux.just("chunk"), new SseTransport(), () -> "answer", mock(ActionContext.class))
            .handle(emitter);

        InOrder inOrder = inOrder(emitter);

        inOrder.verify(emitter)
            .setOutput("answer");
        inOrder.verify(emitter)
            .complete();
    }

    @Test
    void testStreamCompletionStillCompletesWhenTheOutputCannotBeBuilt() {
        SseEmitter emitter = mock(SseEmitter.class);

        AiAgentStreamChatAction
            .createSseHandler(
                Flux.just("chunk"), new SseTransport(), () -> {
                    throw new IllegalStateException("not valid JSON");
                },
                mock(ActionContext.class))
            .handle(emitter);

        verify(emitter, never()).setOutput(any());
        verify(emitter).complete();
    }

    @Test
    void testAFailedSendSetsNoOutputEvenWhenThePublisherCompletesAfterwards() {
        SseEmitter emitter = mock(SseEmitter.class);

        doThrow(new IllegalStateException("disconnected")).when(emitter)
            .send(any());

        Flux<Object> cancellationIgnoringUpstream = Flux.from(subscriber -> {
            subscriber.onSubscribe(new Subscription() {

                @Override
                public void request(long n) {
                }

                @Override
                public void cancel() {
                }
            });

            subscriber.onNext("chunk");
            subscriber.onComplete();
        });

        AiAgentStreamChatAction
            .createSseHandler(cancellationIgnoringUpstream, new SseTransport(), () -> "answer",
                mock(ActionContext.class))
            .handle(emitter);

        verify(emitter).error(any());
        verify(emitter, never()).setOutput(any());
        verify(emitter, never()).complete();
    }

    @Test
    void testFailedStreamSetsNoOutput() {
        SseEmitter emitter = mock(SseEmitter.class);

        AiAgentStreamChatAction
            .createSseHandler(
                Flux.error(new IllegalStateException("model failed")), new SseTransport(), () -> "answer",
                mock(ActionContext.class))
            .handle(emitter);

        verify(emitter, never()).setOutput(any());
        verify(emitter).error(any());
    }

    @Test
    void testTurnTextSeparatorKeepsOnlyTheTextAfterTheLastToolExecution() {
        AiAgentStreamChatAction.TurnTextSeparator turnTextSeparator = new AiAgentStreamChatAction.TurnTextSeparator();

        turnTextSeparator.apply("I'll look it up.");
        turnTextSeparator.markToolExecuted();
        turnTextSeparator.apply("The answer ");
        turnTextSeparator.apply("is 42.");

        assertThat(turnTextSeparator.getTurnText()).isEqualTo("The answer is 42.");
    }

    @Test
    void testToOutputWrapsTheResponseWithGuardrailMetadata() {
        assertThat(AiAgentStreamChatAction.toOutput("answer", Map.of())).isEqualTo("answer");
        assertThat(AiAgentStreamChatAction.toOutput("answer", Map.of("piiDetected", true)))
            .isEqualTo(Map.of("response", "answer", "guardrail", Map.of("piiDetected", true)));
    }

    @Test
    void testTurnTextSeparatorSeparatesTextAcrossToolExecution() {
        AiAgentStreamChatAction.TurnTextSeparator turnTextSeparator = new AiAgentStreamChatAction.TurnTextSeparator();

        assertThat(turnTextSeparator.apply("I'll load the skill first.")).isEqualTo("I'll load the skill first.");

        turnTextSeparator.markToolExecuted();

        assertThat(turnTextSeparator.apply("**New**")).isEqualTo("\n\n**New**");
        assertThat(turnTextSeparator.apply(" items")).isEqualTo(" items");
    }

    @Test
    void testTurnTextSeparatorDoesNotPrefixFirstText() {
        AiAgentStreamChatAction.TurnTextSeparator turnTextSeparator = new AiAgentStreamChatAction.TurnTextSeparator();

        turnTextSeparator.markToolExecuted();

        assertThat(turnTextSeparator.apply("**New**")).isEqualTo("**New**");
        assertThat(turnTextSeparator.apply(" items")).isEqualTo(" items");
    }

    @Test
    void testToolExecutionSeparatesStreamedTextOfNextTurn() {
        SseTransport sseTransport = new SseTransport();
        ActionContext context = mock(ActionContext.class);
        AiAgentStreamChatAction.TurnTextSeparator turnTextSeparator = new AiAgentStreamChatAction.TurnTextSeparator();

        ToolExecutionListener toolExecutionListener = AiAgentStreamChatAction.createToolExecutionListener(
            sseTransport, turnTextSeparator, context);

        assertThat(
            AiAgentStreamChatAction.toSseEvents(chatResponse("I'll load the skill first."), turnTextSeparator, context))
                .containsExactly("I'll load the skill first.");

        toolExecutionListener.onToolExecution(
            new ToolExecutionEvent("release_notes", Map.of(), "skill instructions", null, null));

        assertThat(AiAgentStreamChatAction.toSseEvents(chatResponse("**New**"), turnTextSeparator, context))
            .containsExactly("\n\n**New**");
        assertThat(AiAgentStreamChatAction.toSseEvents(chatResponse(" items"), turnTextSeparator, context))
            .containsExactly(" items");

        SseEmitter emitter = mock(SseEmitter.class);

        sseTransport.attach(emitter, exception -> {
            throw new AssertionError(exception);
        });

        verify(emitter, times(1)).send(any());
    }

    @Test
    void testStreamRunsUnderTheTenantOfTheCallingThread() throws InterruptedException {
        ContextRegistry contextRegistry = ContextRegistry.getInstance();

        contextRegistry.registerThreadLocalAccessor(new TenantContextThreadLocalAccessor());

        Hooks.enableAutomaticContextPropagation();

        try {
            Flux<Object> tenantFlux = TenantContext.callWithTenantId(
                "000001", () -> AiAgentStreamChatAction.withExecutionContext(
                    Flux.<Object>just("chunk")
                        .publishOn(Schedulers.boundedElastic())
                        .map(chunk -> TenantContext.getCurrentTenantId())));

            AtomicReference<@Nullable List<Object>> tenantIdsReference = new AtomicReference<>();

            Thread subscriberThread = Thread.ofVirtual()
                .start(() -> tenantIdsReference.set(
                    tenantFlux.collectList()
                        .block()));

            subscriberThread.join();

            assertThat(tenantIdsReference.get()).containsExactly("000001");
        } finally {
            Hooks.disableAutomaticContextPropagation();
        }
    }

    @Test
    void testRefusalWithoutTextEmitsNotice() {
        ActionContext context = mock(ActionContext.class);
        AiAgentStreamChatAction.TurnTextSeparator turnTextSeparator = new AiAgentStreamChatAction.TurnTextSeparator();

        assertThat(AiAgentStreamChatAction.toSseEvents(refusalChatResponse(""), turnTextSeparator, context))
            .containsExactly(AiAgentStreamChatAction.REFUSAL_NOTICE);
        assertThat(turnTextSeparator.getTurnText()).isEqualTo(AiAgentStreamChatAction.REFUSAL_NOTICE);
    }

    @Test
    void testRefusalAfterStreamedTextAppendsNotice() {
        ActionContext context = mock(ActionContext.class);
        AiAgentStreamChatAction.TurnTextSeparator turnTextSeparator = new AiAgentStreamChatAction.TurnTextSeparator();

        assertThat(AiAgentStreamChatAction.toSseEvents(chatResponse("Partial"), turnTextSeparator, context))
            .containsExactly("Partial");
        assertThat(AiAgentStreamChatAction.toSseEvents(refusalChatResponse(""), turnTextSeparator, context))
            .containsExactly("\n\n" + AiAgentStreamChatAction.REFUSAL_NOTICE);
    }

    private static ChatResponse refusalChatResponse(String text) {
        return ChatResponse.builder()
            .generations(List.of(new Generation(
                new AssistantMessage(text), ChatGenerationMetadata.builder()
                    .finishReason("refusal")
                    .build())))
            .build();
    }

    private static ChatResponse chatResponse(String text) {
        return ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage(text))))
            .build();
    }

    @Test
    void testCallerSecurityContextReachesLateOffThreadSubscription() {
        Hooks.enableAutomaticContextPropagation();

        try {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        "system", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

            Flux<Object> contentFlux = AiAgentStreamChatAction.withExecutionContext(
                Mono.fromCallable(AiAgentStreamChatActionTest::fetchCurrentLogin)
                    .subscribeOn(Schedulers.boundedElastic())
                    .flux());

            SecurityContextHolder.clearContext();

            assertThat(contentFlux.blockFirst()).isEqualTo("system");
        } finally {
            SecurityContextHolder.clearContext();

            Hooks.disableAutomaticContextPropagation();
        }
    }

    private static Object fetchCurrentLogin() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        return authentication == null ? "anonymous" : authentication.getName();
    }

    @Nested
    @ExtendWith(ObjectMapperSetupExtension.class)
    class LogTests {

        @Test
        void testToolExecutionIsLoggedWithItsOutput() {
            ActionContext context = mock(ActionContext.class);
            Context.Log log = mockLog(context);

            ToolExecutionListener toolExecutionListener = AiAgentStreamChatAction.createToolExecutionListener(
                new SseTransport(), new AiAgentStreamChatAction.TurnTextSeparator(), context);

            toolExecutionListener.onToolExecution(
                new ToolExecutionEvent(
                    "todoWrite", Map.of("todos", List.of(Map.of("content", "Assess", "status", "in_progress"))),
                    "{\"status\":\"ok\"}", null, null));

            ArgumentCaptor<String> messageArgumentCaptor = ArgumentCaptor.forClass(String.class);

            verify(log).info(messageArgumentCaptor.capture());

            assertThat(messageArgumentCaptor.getValue()).contains(
                "\"toolName\":\"todoWrite\"", "\"inputs\":{\"todos\":[", "\"output\":\"{\\\"status\\\":\\\"ok\\\"}\"");
        }

        @Test
        void testStreamedResponseTextIsLoggedWhenTheStreamCompletes() {
            ActionContext context = mock(ActionContext.class);
            Context.Log log = mockLog(context);
            SseEmitter emitter = mock(SseEmitter.class);

            AiAgentStreamChatAction
                .createSseHandler(
                    Flux.just("All three tasks", Map.of("__eventType", "guardrail"), " are done."),
                    new SseTransport(), context)
                .handle(emitter);

            InOrder inOrder = inOrder(log, emitter);

            inOrder.verify(log)
                .info("AI agent response: {}", "All three tasks are done.");
            inOrder.verify(emitter)
                .complete();
        }

        @Test
        void testStreamWithoutTextLogsNoResponse() {
            ActionContext context = mock(ActionContext.class);
            Context.Log log = mockLog(context);

            AiAgentStreamChatAction
                .createSseHandler(Flux.empty(), new SseTransport(), context)
                .handle(mock(SseEmitter.class));

            verify(log, never()).info(anyString(), any(Object[].class));
        }

        private static Context.Log mockLog(ActionContext context) {
            Context.Log log = mock(Context.Log.class);

            doAnswer(invocation -> {
                Context.ContextConsumer<Context.Log> logConsumer = invocation.getArgument(0);

                logConsumer.accept(log);

                return null;
            }).when(context)
                .log(any());

            return log;
        }
    }

    @Nested
    @ExtendWith(ObjectMapperSetupExtension.class)
    class ResumeTests {

        private static final String FINAL_ANSWER = "streaming final answer";
        private static final String FIRST_TOOL_CALL_ID = "call_stream_1";
        private static final String SECOND_TOOL_CALL_ID = "call_stream_2";
        private static final String SUBFLOW_TOOL_NAME = "callWorkflow";

        @Test
        void testAStreamedReplyWithoutAResponseFormatIsTheTextOutput() throws Exception {
            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                new CopyOnWriteArrayList<>(), callNumber -> finalAnswer());

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParametersWithoutResponse(), createConnectionParameters(), createExtensions(false),
                createActionContext(new AtomicReference<>()));

            StreamResult performResult = driveHandlerToCompletion(performHandler);

            assertThat(performResult.output()).isEqualTo(FINAL_ANSWER);
        }

        @Test
        void testAStreamedReplyWithAJsonResponseFormatIsParsed() throws Exception {
            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                new CopyOnWriteArrayList<>(), callNumber -> textResponse("{\"answer\":\"approved\"}"));

            ActionContextAware actionContext = createActionContext(new AtomicReference<>());

            mockJson(actionContext);

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("JSON"), createConnectionParameters(), createExtensions(false), actionContext);

            StreamResult performResult = driveHandlerToCompletion(performHandler);

            assertThat(performResult.output()).isEqualTo(Map.of("answer", "approved"));
        }

        @Test
        void testPerformStreamSuspendsAndResumeContinuesFromPersistedState() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                prompts,
                callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer());

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                createActionContext(new AtomicReference<>()));

            assertThat(performHandler).isInstanceOf(SuspendAwareSseEmitterHandler.class);

            StreamResult performResult = driveHandlerToCompletion(performHandler);

            assertThat(performResult.failed()).isFalse();

            ActionContext.Suspend suspend = ((SuspendAwareSseEmitterHandler) performHandler).getSuspendOrThrow(1L);

            assertThat(suspend).isNotNull();

            String suspendedToolResult = ToolSuspension.getSuspendedToolResult(suspend);

            assertThat(suspendedToolResult).isNotNull();
            assertThat(performResult.events()).doesNotContain(suspendedToolResult);
            assertThat(performResult.events())
                .filteredOn(event -> event instanceof Map<?, ?> eventMap &&
                    AiAgentSseEventType.TOOL_EXECUTION.equals(eventMap.get(AiAgentSseEventType.EVENT_TYPE)))
                .noneMatch(
                    event -> ToolSuspension.isSuspendedToolResult(
                        String.valueOf(((Map<?, ?>) event).get("output")), suspendedToolResult));
            assertThat(getAgentToolSuspension(suspend).single()
                .toolCallId()).isEqualTo(FIRST_TOOL_CALL_ID);

            SseEmitterHandler resumeHandler = resume(streamChatActionDefinition, suspend, new AtomicReference<>());

            assertThat(resumeHandler).isInstanceOf(SuspendAwareSseEmitterHandler.class);

            StreamResult resumeResult = driveHandlerToCompletion(resumeHandler);

            assertThat(resumeResult.failed()).isFalse();
            assertThat(resumeResult.events()).contains(FINAL_ANSWER);
            assertThat(((SuspendAwareSseEmitterHandler) resumeHandler).getSuspendOrThrow(1L)).isNull();
            assertThat(prompts).hasSize(2);

            ToolResponseMessage resumedToolResponseMessage = findLastToolResponseMessage(prompts.get(1)
                .getInstructions());

            assertThat(resumedToolResponseMessage).isNotNull();
            assertThat(resumedToolResponseMessage.getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(FIRST_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, "{\"approved\":true}"));
        }

        @Test
        void testAResumedStreamSetsItsAnswerAsTheOutput() throws Exception {
            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                new CopyOnWriteArrayList<>(),
                callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer());

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                createActionContext(new AtomicReference<>()));

            StreamResult performResult = driveHandlerToCompletion(performHandler);

            assertThat(performResult.output()).isEqualTo("");

            ActionContext.Suspend suspend = ((SuspendAwareSseEmitterHandler) performHandler).getSuspendOrThrow(1L);

            assertThat(suspend).isNotNull();

            StreamResult resumeResult = driveHandlerToCompletion(
                resume(streamChatActionDefinition, suspend, new AtomicReference<>()));

            assertThat(resumeResult.output()).isEqualTo(FINAL_ANSWER);
        }

        @Test
        void testAResumedStreamKeepsOnlyTheTextAfterItsLastToolCall() throws Exception {
            String firstText = "Let me check.";

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                new CopyOnWriteArrayList<>(), callNumber -> switch (callNumber) {
                    case 1 -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                    case 2 -> new ChatResponse(
                        List.of(
                            new Generation(
                                AssistantMessage.builder()
                                    .content(firstText)
                                    .toolCalls(
                                        List.of(
                                            new AssistantMessage.ToolCall(
                                                SECOND_TOOL_CALL_ID, "function", LOOK_UP_TOOL_NAME, "{}")))
                                    .build())));
                    default -> finalAnswer();
                });

            ActionContext.Suspend suspend = performUntilSuspended(streamChatActionDefinition);

            StreamResult resumeResult = driveHandlerToCompletion(
                resume(streamChatActionDefinition, suspend, new AtomicReference<>()));

            assertThat(resumeResult.output()).isEqualTo(FINAL_ANSWER);

            String streamedText = resumeResult.events()
                .stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .collect(Collectors.joining());

            assertThat(streamedText).contains(firstText)
                .contains(FINAL_ANSWER);
        }

        @Test
        void testStreamingBatchResumeSendsTheModelAndTheChatEveryToolResult() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                prompts, callNumber -> finalAnswer());

            String firstMarker = ToolSuspension.newSuspendedToolResult();
            String secondMarker = ToolSuspension.newSuspendedToolResult();

            AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
                ConversationState.from(
                    List.of(
                        new UserMessage(USER_PROMPT),
                        AssistantMessage.builder()
                            .content("")
                            .toolCalls(
                                List.of(
                                    new AssistantMessage.ToolCall(
                                        FIRST_TOOL_CALL_ID, "function", SUBFLOW_TOOL_NAME, "{\"city\":\"Paris\"}"),
                                    new AssistantMessage.ToolCall(
                                        SECOND_TOOL_CALL_ID, "function", SUBFLOW_TOOL_NAME, "{\"city\":\"Rome\"}")))
                            .build(),
                        ToolResponseMessage.builder()
                            .responses(
                                List.of(
                                    new ToolResponseMessage.ToolResponse(
                                        FIRST_TOOL_CALL_ID, SUBFLOW_TOOL_NAME, firstMarker),
                                    new ToolResponseMessage.ToolResponse(
                                        SECOND_TOOL_CALL_ID, SUBFLOW_TOOL_NAME, secondMarker)))
                            .build())),
                List.of(
                    new PendingToolCall(SECOND_TOOL_CALL_ID, secondMarker, secondMarker, null, null),
                    new PendingToolCall(FIRST_TOOL_CALL_ID, firstMarker, firstMarker, null, null)));

            Map<String, Object> firstOutcome = subflowOutcome("completed", "result", "booked");
            Map<String, Object> secondOutcome = subflowOutcome("failed", "error", "no seats");

            Map<String, Object> outcomes = new LinkedHashMap<>();

            outcomes.put(firstMarker, firstOutcome);
            outcomes.put(secondMarker, secondOutcome);

            StreamResult resumeResult = driveHandlerToCompletion(
                resumeSubflowSuspension(
                    streamChatActionDefinition, agentToolSuspension, Map.of(),
                    Map.of(MetadataConstants.SUBFLOW_OUTCOMES, outcomes)));

            assertThat(resumeResult.failed()).isFalse();
            assertThat(resumeResult.events()).contains(FINAL_ANSWER);
            assertThat(prompts).hasSize(1);

            ToolResponseMessage resumedToolResponseMessage = findLastToolResponseMessage(prompts.getFirst()
                .getInstructions());

            assertThat(resumedToolResponseMessage).isNotNull();
            assertThat(resumedToolResponseMessage.getResponses())
                .extracting(
                    ToolResponseMessage.ToolResponse::id, ToolResponseMessage.ToolResponse::name,
                    toolResponse -> JsonUtils.readMap(toolResponse.responseData()))
                .containsExactly(
                    tuple(FIRST_TOOL_CALL_ID, SUBFLOW_TOOL_NAME, firstOutcome),
                    tuple(SECOND_TOOL_CALL_ID, SUBFLOW_TOOL_NAME, secondOutcome));

            List<Map<String, Object>> toolExecutionEvents = getToolExecutionEvents(resumeResult);

            assertThat(toolExecutionEvents)
                .extracting(
                    event -> event.get("toolName"), event -> event.get("inputs"),
                    event -> JsonUtils.readMap(String.valueOf(event.get("output"))), event -> event.get("reasoning"),
                    event -> event.get("confidence"))
                .containsExactly(
                    tuple(SUBFLOW_TOOL_NAME, Map.of("city", "Paris"), firstOutcome, null, null),
                    tuple(SUBFLOW_TOOL_NAME, Map.of("city", "Rome"), secondOutcome, null, null));
            assertThat(resumeResult.events()
                .indexOf(toolExecutionEvents.getLast()))
                    .isLessThan(resumeResult.events()
                        .indexOf(FINAL_ANSWER));
        }

        @Test
        void testLegacySingleSubflowResumeSendsExactlyOneToolExecutionEvent() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                prompts, callNumber -> finalAnswer());

            Map<String, Object> outcome = subflowOutcome("completed", "result", "booked");

            StreamResult resumeResult = driveHandlerToCompletion(
                resumeSubflowSuspension(
                    streamChatActionDefinition, createLegacySubflowSuspension(), legacySubflowContinueParameters(),
                    outcome));

            assertThat(resumeResult.failed()).isFalse();
            assertThat(resumeResult.events()).contains(FINAL_ANSWER);

            List<Map<String, Object>> toolExecutionEvents = getToolExecutionEvents(resumeResult);

            assertThat(toolExecutionEvents).singleElement()
                .satisfies(event -> {
                    assertThat(event).containsEntry("toolName", SUBFLOW_TOOL_NAME)
                        .containsEntry("inputs", Map.of("city", "Paris"));
                    assertThat(JsonUtils.readMap(String.valueOf(event.get("output")))).isEqualTo(outcome);
                });
        }

        @Test
        void testFailedChildToolExecutionEventCarriesTheErrorText() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                prompts, callNumber -> finalAnswer());

            StreamResult resumeResult = driveHandlerToCompletion(
                resumeSubflowSuspension(
                    streamChatActionDefinition, createLegacySubflowSuspension(), legacySubflowContinueParameters(),
                    subflowOutcome("failed", "error", "The sub-workflow was stopped")));

            assertThat(resumeResult.failed()).isFalse();
            assertThat(getToolExecutionEvents(resumeResult)).singleElement()
                .satisfies(event -> assertThat(String.valueOf(event.get("output")))
                    .contains("\"status\":\"failed\"")
                    .contains("The sub-workflow was stopped"));
        }

        private static AgentToolSuspension createLegacySubflowSuspension() {
            String marker = ToolSuspension.newSuspendedToolResult();

            return new AgentToolSuspension(
                ConversationState.from(
                    List.of(
                        new UserMessage(USER_PROMPT),
                        AssistantMessage.builder()
                            .content("")
                            .toolCalls(
                                List.of(
                                    new AssistantMessage.ToolCall(
                                        FIRST_TOOL_CALL_ID, "function", SUBFLOW_TOOL_NAME, "{\"city\":\"Paris\"}")))
                            .build(),
                        ToolResponseMessage.builder()
                            .responses(
                                List.of(
                                    new ToolResponseMessage.ToolResponse(
                                        FIRST_TOOL_CALL_ID, SUBFLOW_TOOL_NAME, marker)))
                            .build())),
                List.of(new PendingToolCall(FIRST_TOOL_CALL_ID, marker, null, null, null)));
        }

        private static Map<String, Object> legacySubflowContinueParameters() {
            return Map.of(MetadataConstants.SUBFLOW_RESUME, true);
        }

        private static SseEmitterHandler resumeSubflowSuspension(
            ActionDefinition streamChatActionDefinition, AgentToolSuspension agentToolSuspension,
            Map<String, Object> continueParameters, Map<String, Object> data) throws Exception {

            Map<String, Object> suspendContinueParameters = new LinkedHashMap<>(continueParameters);

            suspendContinueParameters.put(AgentToolSuspension.CONTINUE_PARAMETER_KEY, agentToolSuspension);

            MultipleConnectionsResumePerformFunction resumePerformFunction =
                (MultipleConnectionsResumePerformFunction) streamChatActionDefinition.getResumePerform()
                    .orElseThrow();

            return (SseEmitterHandler) resumePerformFunction.apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                toPersistedContinueParameters(new ActionContext.Suspend(suspendContinueParameters, null)),
                MockParametersFactory.create(new LinkedHashMap<>(JsonUtils.readMap(JsonUtils.write(data)))),
                createActionContext(new AtomicReference<>()));
        }

        private static List<Map<String, Object>> getToolExecutionEvents(StreamResult streamResult) {
            return streamResult.events()
                .stream()
                .filter(event -> event instanceof Map<?, ?> map &&
                    AiAgentSseEventType.TOOL_EXECUTION.equals(map.get(AiAgentSseEventType.EVENT_TYPE)))
                .map(ResumeTests::toMap)
                .toList();
        }

        private static Map<String, Object> subflowOutcome(String status, String key, String value) {
            Map<String, Object> outcome = new LinkedHashMap<>();

            outcome.put("status", status);
            outcome.put(key, value);

            return outcome;
        }

        @Test
        void testResumeStreamEmitsToolExecutionEventsForToolsCalledAfterResume() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                prompts, callNumber -> switch (callNumber) {
                    case 1 -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                    case 2 -> toolCallResponse(LOOK_UP_TOOL_NAME, SECOND_TOOL_CALL_ID);
                    default -> finalAnswer();
                });

            ActionContext.Suspend suspend = performUntilSuspended(streamChatActionDefinition);

            SseEmitterHandler resumeHandler = resume(streamChatActionDefinition, suspend, new AtomicReference<>());

            StreamResult resumeResult = driveHandlerToCompletion(resumeHandler);

            assertThat(resumeResult.failed()).isFalse();
            assertThat(resumeResult.events()).contains(FINAL_ANSWER);

            List<Map<String, Object>> toolExecutionEvents = resumeResult.events()
                .stream()
                .filter(event -> event instanceof Map<?, ?> map &&
                    AiAgentSseEventType.TOOL_EXECUTION.equals(map.get(AiAgentSseEventType.EVENT_TYPE)))
                .map(ResumeTests::toMap)
                .toList();

            assertThat(toolExecutionEvents).hasSize(1);
            assertThat(toolExecutionEvents.getFirst()).containsEntry("toolName", LOOK_UP_TOOL_NAME)
                .containsEntry("output", LOOK_UP_TOOL_RESULT);
        }

        @Test
        void testResumeStreamThatSuspendsAgainRecordsTheNewPendingToolCall() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                prompts,
                callNumber -> suspendingToolCallResponse(callNumber == 1 ? FIRST_TOOL_CALL_ID : SECOND_TOOL_CALL_ID));

            ActionContext.Suspend firstSuspend = performUntilSuspended(streamChatActionDefinition);

            SseEmitterHandler resumeHandler = resume(streamChatActionDefinition, firstSuspend, new AtomicReference<>());

            StreamResult resumeResult = driveHandlerToCompletion(resumeHandler);

            assertThat(resumeResult.failed()).isFalse();

            ActionContext.Suspend secondSuspend = ((SuspendAwareSseEmitterHandler) resumeHandler).getSuspendOrThrow(1L);

            assertThat(secondSuspend).isNotNull();
            assertThat(getAgentToolSuspension(secondSuspend).single()
                .toolCallId()).isEqualTo(SECOND_TOOL_CALL_ID);
        }

        @Test
        void testResumeStreamStoresOnlyTheFinalAssistantMessageInChatMemory() throws Exception {
            ChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .build();

            chatMemory.add(
                CONVERSATION_ID, List.of(new UserMessage("earlier question"), new AssistantMessage("earlier answer")));

            ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
                MessageChatMemoryAdvisor.builder(chatMemory)
                    .build(),
                chatMemory);

            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = AiAgentStreamChatAction.of(
                mock(AiAgentToolFacade.class),
                createClusterElementDefinitionService(
                    createChatModel(
                        prompts,
                        callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer()),
                    chatMemoryResult),
                createToolCallingManagerFactory(), List.of());

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
                createActionContext(new AtomicReference<>()));

            assertThat(driveHandlerToCompletion(performHandler).failed()).isFalse();

            ActionContext.Suspend suspend = ((SuspendAwareSseEmitterHandler) performHandler).getSuspendOrThrow(1L);

            assertThat(suspend).isNotNull();

            int memorySizeAfterSuspend = chatMemory.get(CONVERSATION_ID)
                .size();

            MultipleConnectionsResumePerformFunction resumePerformFunction =
                (MultipleConnectionsResumePerformFunction) streamChatActionDefinition.getResumePerform()
                    .orElseThrow();

            SseEmitterHandler resumeHandler = (SseEmitterHandler) resumePerformFunction.apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
                toPersistedContinueParameters(suspend), MockParametersFactory.create(Map.of("approved", true)),
                createActionContext(new AtomicReference<>()));

            StreamResult resumeResult = driveHandlerToCompletion(resumeHandler);

            assertThat(resumeResult.failed()).isFalse();
            assertThat(resumeResult.events()).contains(FINAL_ANSWER);

            List<Message> memoryAfterResume = chatMemory.get(CONVERSATION_ID);

            assertThat(memoryAfterResume).hasSize(memorySizeAfterSuspend + 1)
                .noneMatch(message -> message instanceof ToolResponseMessage);
            assertThat(memoryAfterResume.getLast()
                .getText()).isEqualTo(FINAL_ANSWER);

            List<String> resumedPromptTexts = prompts.get(1)
                .getInstructions()
                .stream()
                .map(Message::getText)
                .filter(text -> text != null && !text.isEmpty())
                .toList();

            assertThat(resumedPromptTexts).containsOnlyOnce("earlier question", "earlier answer", USER_PROMPT);
        }

        @Test
        void testSuspendedStreamsStoreNoBlankAssistantMessageInChatMemory() throws Exception {
            ChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .build();

            ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
                MessageChatMemoryAdvisor.builder(chatMemory)
                    .build(),
                chatMemory);

            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = AiAgentStreamChatAction.of(
                mock(AiAgentToolFacade.class),
                createClusterElementDefinitionService(
                    createChatModel(
                        prompts,
                        callNumber -> callNumber == 1
                            ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID)
                            : callNumber == 2 ? suspendingToolCallResponse(SECOND_TOOL_CALL_ID) : finalAnswer()),
                    chatMemoryResult),
                createToolCallingManagerFactory(), List.of());

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
                createActionContext(new AtomicReference<>()));

            assertThat(driveHandlerToCompletion(performHandler).failed()).isFalse();

            ActionContext.Suspend suspend = ((SuspendAwareSseEmitterHandler) performHandler).getSuspendOrThrow(1L);

            assertThat(suspend).isNotNull();
            assertThat(chatMemory.get(CONVERSATION_ID))
                .noneMatch(ResumeTests::isBlankAssistantMessage);

            MultipleConnectionsResumePerformFunction resumePerformFunction =
                (MultipleConnectionsResumePerformFunction) streamChatActionDefinition.getResumePerform()
                    .orElseThrow();

            SseEmitterHandler resumeHandler = (SseEmitterHandler) resumePerformFunction.apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
                toPersistedContinueParameters(suspend), MockParametersFactory.create(Map.of("approved", true)),
                createActionContext(new AtomicReference<>()));

            assertThat(driveHandlerToCompletion(resumeHandler).failed()).isFalse();
            assertThat(((SuspendAwareSseEmitterHandler) resumeHandler).getSuspendOrThrow(1L)).isNotNull();
            assertThat(chatMemory.get(CONVERSATION_ID))
                .noneMatch(ResumeTests::isBlankAssistantMessage);
        }

        private static boolean isBlankAssistantMessage(Message message) {
            if (!(message instanceof AssistantMessage assistantMessage) || assistantMessage.hasToolCalls()) {
                return false;
            }

            String text = assistantMessage.getText();

            return text == null || text.isBlank();
        }

        @Test
        void testFailedStreamDoesNotReportTheSuspend() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ActionDefinition streamChatActionDefinition = createStreamChatActionDefinition(
                prompts, callNumber -> toolCallResponse(SUSPEND_THEN_FAIL_TOOL_NAME, FIRST_TOOL_CALL_ID));

            AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                createActionContext(suspendReference));

            StreamResult performResult = driveHandlerToCompletion(performHandler);

            assertThat(performResult.failed()).isTrue();
            assertThat(suspendReference.get()).isNotNull();
            assertThatThrownBy(() -> ((SuspendAwareSseEmitterHandler) performHandler).getSuspendOrThrow(1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("failed");
        }

        @Test
        void testAStreamedRunGoesOnWhenTheModelCallsADisabledTool() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
                createChatModel(
                    prompts,
                    callNumber -> callNumber == 1 ? toolCallResponse("tool_1", FIRST_TOOL_CALL_ID) : finalAnswer()),
                null);

            disableTestTools(clusterElementDefinitionService);

            ActionDefinition streamChatActionDefinition = AiAgentStreamChatAction.of(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
                List.of());

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                createActionContext(new AtomicReference<>()));

            assertTheRunGoesOnAfterTheRefusal(performHandler, prompts, "tool_1", FIRST_TOOL_CALL_ID);
        }

        @Test
        void testAResumedStreamedRunGoesOnWhenTheModelCallsAToolThatWasDisabledMeanwhile() throws Exception {
            List<Prompt> prompts = new CopyOnWriteArrayList<>();

            ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
                createChatModel(prompts, callNumber -> switch (callNumber) {
                    case 1 -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                    case 2 -> suspendingToolCallResponse(SECOND_TOOL_CALL_ID);
                    default -> finalAnswer();
                }), null);

            ActionDefinition streamChatActionDefinition = AiAgentStreamChatAction.of(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
                List.of());

            ActionContext.Suspend suspend = performUntilSuspended(streamChatActionDefinition);

            disableTestTools(clusterElementDefinitionService);

            assertTheRunGoesOnAfterTheRefusal(
                resume(streamChatActionDefinition, suspend, new AtomicReference<>()), prompts, SUSPENDING_TOOL_NAME,
                SECOND_TOOL_CALL_ID);
        }

        private static void assertTheRunGoesOnAfterTheRefusal(
            SseEmitterHandler sseEmitterHandler, List<Prompt> prompts, String toolName, String toolCallId)
            throws Exception {

            StreamResult streamResult = driveHandlerToCompletion(sseEmitterHandler);

            assertThat(streamResult.failed()).isFalse();
            assertThat(streamResult.events()).contains(FINAL_ANSWER);

            ToolResponseMessage toolResponseMessage = findLastToolResponseMessage(prompts.getLast()
                .getInstructions());

            assertThat(toolResponseMessage).isNotNull();
            assertThat(toolResponseMessage.getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(toolCallId, toolName, COMPONENT_DISABLED_MESSAGE));
        }

        private static ActionDefinition createStreamChatActionDefinition(
            List<Prompt> prompts, Function<Integer, ChatResponse> responseFunction) throws Exception {

            return AiAgentStreamChatAction.of(
                mock(AiAgentToolFacade.class),
                createClusterElementDefinitionService(createChatModel(prompts, responseFunction), null),
                createToolCallingManagerFactory(), List.of());
        }

        private static MultipleConnectionsStreamPerformFunction getPerformFunction(ActionDefinition actionDefinition) {
            return (MultipleConnectionsStreamPerformFunction) actionDefinition.getPerform()
                .orElseThrow();
        }

        private static ActionContext.Suspend performUntilSuspended(ActionDefinition streamChatActionDefinition)
            throws Exception {

            SseEmitterHandler performHandler = getPerformFunction(streamChatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                createActionContext(new AtomicReference<>()));

            StreamResult performResult = driveHandlerToCompletion(performHandler);

            assertThat(performResult.failed()).isFalse();

            ActionContext.Suspend suspend = ((SuspendAwareSseEmitterHandler) performHandler).getSuspendOrThrow(1L);

            assertThat(suspend).isNotNull();

            return suspend;
        }

        private static SseEmitterHandler resume(
            ActionDefinition streamChatActionDefinition, ActionContext.Suspend suspend,
            AtomicReference<ActionContext.Suspend> suspendReference) throws Exception {

            MultipleConnectionsResumePerformFunction resumePerformFunction =
                (MultipleConnectionsResumePerformFunction) streamChatActionDefinition.getResumePerform()
                    .orElseThrow();

            return (SseEmitterHandler) resumePerformFunction.apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                toPersistedContinueParameters(suspend), MockParametersFactory.create(Map.of("approved", true)),
                createActionContext(suspendReference));
        }

        private static AgentToolSuspension getAgentToolSuspension(ActionContext.Suspend suspend) {
            Map<String, ?> continueParameters = suspend.continueParameters();

            assertThat(continueParameters).containsKey(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

            return (AgentToolSuspension) continueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);
        }

        private static StreamResult driveHandlerToCompletion(SseEmitterHandler sseEmitterHandler)
            throws InterruptedException {

            List<Object> events = new CopyOnWriteArrayList<>();
            AtomicReference<Throwable> errorReference = new AtomicReference<>();
            AtomicReference<Object> outputReference = new AtomicReference<>();
            CountDownLatch latch = new CountDownLatch(1);
            List<Runnable> timeoutListeners = new CopyOnWriteArrayList<>();

            SseEmitter sseEmitter = new SseEmitter() {

                @Override
                public void send(Object data) {
                    events.add(data);
                }

                @Override
                public void setOutput(Object output) {
                    outputReference.set(output);
                }

                @Override
                public void complete() {
                    latch.countDown();
                }

                @Override
                public void error(Throwable throwable) {
                    errorReference.set(throwable);

                    latch.countDown();
                }

                @Override
                public void addTimeoutListener(Runnable timeoutListener) {
                    timeoutListeners.add(timeoutListener);
                }
            };

            sseEmitterHandler.handle(sseEmitter);

            boolean completed = latch.await(10, TimeUnit.SECONDS);

            assertThat(completed).as("SSE handler did not complete within 10 seconds")
                .isTrue();

            return new StreamResult(events, errorReference.get() != null, outputReference.get());
        }

        @SuppressWarnings("unchecked")
        private static Map<String, Object> toMap(Object value) {
            return (Map<String, Object>) value;
        }

        private static ChatResponse finalAnswer() {
            return textResponse(FINAL_ANSWER);
        }

        private static ChatResponse suspendingToolCallResponse(String toolCallId) {
            return toolCallResponse(SUSPENDING_TOOL_NAME, toolCallId);
        }

        private record StreamResult(List<Object> events, boolean failed, @Nullable Object output) {
        }
    }
}
