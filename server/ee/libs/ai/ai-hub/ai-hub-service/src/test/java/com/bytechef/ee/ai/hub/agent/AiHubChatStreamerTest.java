/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.event.CustomEvent;
import com.agui.core.state.State;
import com.agui.core.tool.Tool;
import com.agui.server.LocalAgent;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubChatStreamerTest {

    @Test
    void testStreamRunsTheAgentOnTheRunsThreadWithoutClientSuppliedTools() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubChatStreamer aiHubChatStreamer = new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper());
        LocalAgent agent = mock(LocalAgent.class);

        AgUiParameters agUiParameters = buildAgUiParameters();

        agUiParameters.setThreadId("client-thread");
        agUiParameters.setTools(List.of(new Tool("clientTool", "client tool", null)));

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        aiHubChatStreamer.stream(agent, agUiParameters, run);

        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(agent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        RunAgentParameters parameters = parametersCaptor.getValue();

        assertThat(parameters.getTools()).isEmpty();
        assertThat(parameters.getThreadId()).isEqualTo("thread-1");
        assertThat(parameters.getRunId()).isEqualTo("run-1");
    }

    @Test
    void testStreamDoesNotRunTheAgentForARunCancelledBeforeItStarted() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubChatStreamer aiHubChatStreamer = new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper());
        LocalAgent agent = mock(LocalAgent.class);

        inFlightAiHubRunRegistry.cancel("thread-1", "run-1");

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        aiHubChatStreamer.stream(agent, buildAgUiParameters(), run);

        verify(agent, never()).runAgent(any(), any());
    }

    @Test
    void testARunStoppedBeforeItsAgentStartedReleasesTheThread() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubChatStreamer aiHubChatStreamer = new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper());
        LocalAgent agent = mock(LocalAgent.class);

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.cancel("thread-1", "run-1");

        aiHubChatStreamer.stream(agent, buildAgUiParameters(), run);

        verify(agent, never()).runAgent(any(), any());
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testFinishedAgentRunReleasesTheThread() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        AiHubChatStreamer aiHubChatStreamer = new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper());
        LocalAgent agent = mock(LocalAgent.class);

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        aiHubChatStreamer.start(agent, buildAgUiParameters(), run);

        ArgumentCaptor<AgentSubscriber> subscriberCaptor = ArgumentCaptor.forClass(AgentSubscriber.class);

        verify(agent).runAgent(any(RunAgentParameters.class), subscriberCaptor.capture());

        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();

        subscriberCaptor.getValue()
            .onRunFinalized(null);

        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testABlockedViewerDelaysNeitherTheRunNorAnotherViewer() throws Exception {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        CountDownLatch blockedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);
        CountDownLatch otherViewerLatch = new CountDownLatch(2);
        AtomicReference<Thread> blockedThread = new AtomicReference<>();

        when(objectMapper.writeValueAsString(any())).thenAnswer(invocation -> {
            if (blockedThread.compareAndSet(null, Thread.currentThread())) {
                blockedLatch.countDown();

                assertThat(releaseLatch.await(30, TimeUnit.SECONDS)).isTrue();
            } else if (blockedThread.get() != Thread.currentThread()) {
                otherViewerLatch.countDown();
            }

            return "{}";
        });

        AiHubChatStreamer aiHubChatStreamer = new AiHubChatStreamer(inFlightAiHubRunRegistry, objectMapper);

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        aiHubChatStreamer.attach("thread-1", "run-1");

        try {
            CompletableFuture<Void> firstEmit = CompletableFuture.runAsync(() -> run.emit(customEvent("first")));

            firstEmit.get(10, TimeUnit.SECONDS);

            assertThat(blockedLatch.await(10, TimeUnit.SECONDS)).isTrue();

            aiHubChatStreamer.attach("thread-1", "run-1");

            CompletableFuture<Void> secondEmit = CompletableFuture.runAsync(() -> run.emit(customEvent("second")));

            secondEmit.get(10, TimeUnit.SECONDS);

            assertThat(otherViewerLatch.await(10, TimeUnit.SECONDS)).isTrue();
        } finally {
            releaseLatch.countDown();
        }
    }

    private static CustomEvent customEvent(String name) {
        return new CustomEvent(name, Map.of());
    }

    private static AgUiParameters buildAgUiParameters() {
        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setThreadId("thread-1");
        agUiParameters.setRunId("run-1");
        agUiParameters.setState(new State());

        return agUiParameters;
    }
}
