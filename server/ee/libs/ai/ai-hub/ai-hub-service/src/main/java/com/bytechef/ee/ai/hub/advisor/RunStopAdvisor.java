/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.advisor;

import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class RunStopAdvisor implements CallAdvisor, StreamAdvisor {

    public static final Duration MAX_TURN_DURATION = Duration.ofMinutes(10);

    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private final Duration maxTurnDuration;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public RunStopAdvisor(InFlightAiHubRunRegistry inFlightAiHubRunRegistry) {
        this(inFlightAiHubRunRegistry, MAX_TURN_DURATION);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    RunStopAdvisor(InFlightAiHubRunRegistry inFlightAiHubRunRegistry, Duration maxTurnDuration) {
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
        this.maxTurnDuration = maxTurnDuration;
    }

    @Override
    public String getName() {
        return "ai-hub-run-stop";
    }

    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        return callAdvisorChain.nextCall(chatClientRequest);
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(
        ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {

        Flux<ChatClientResponse> stream = streamAdvisorChain.nextStream(chatClientRequest);

        if (chatClientRequest.context()
            .get(ChatMemory.CONVERSATION_ID) instanceof String threadId) {

            stream = stream.takeUntilOther(inFlightAiHubRunRegistry.stopRequested(threadId));
        }

        return withDeadline(stream);
    }

    private Flux<ChatClientResponse> withDeadline(Flux<ChatClientResponse> stream) {
        AtomicBoolean deadlineReached = new AtomicBoolean();

        return stream.takeUntilOther(
            Mono.delay(maxTurnDuration)
                .doOnNext(tick -> deadlineReached.set(true)))
            .concatWith(Mono.defer(() -> deadlineReached.get() ? Mono.error(turnTimeoutException()) : Mono.empty()));
    }

    private TimeoutException turnTimeoutException() {
        return new TimeoutException(
            "The model did not finish this turn within %d minutes, so it was stopped".formatted(
                maxTurnDuration.toMinutes()));
    }
}
