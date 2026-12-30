/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.advisor;

import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import reactor.core.publisher.Flux;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ResentUserMessageAdvisor implements CallAdvisor, StreamAdvisor {

    private final AiHubSessionMemory aiHubSessionMemory;
    private final int order;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ResentUserMessageAdvisor(AiHubSessionMemory aiHubSessionMemory, int order) {
        this.aiHubSessionMemory = aiHubSessionMemory;
        this.order = order;
    }

    @Override
    public String getName() {
        return "ai-hub-resent-user-message";
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        return callAdvisorChain.nextCall(aiHubSessionMemory.prepareRequest(chatClientRequest));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(
        ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {

        return streamAdvisorChain.nextStream(aiHubSessionMemory.prepareRequest(chatClientRequest));
    }
}
