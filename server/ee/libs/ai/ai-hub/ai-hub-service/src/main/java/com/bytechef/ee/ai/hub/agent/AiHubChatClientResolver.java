/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatClientResolver {

    private static final String NO_ENVIRONMENT_MESSAGE =
        "The AI Hub run carries no environment, so no AI provider can be resolved for it.";

    private final OverrideChatClientResolver copilotChatClientResolver;

    @SuppressFBWarnings("EI")
    public AiHubChatClientResolver(OverrideChatClientResolver copilotChatClientResolver) {
        this.copilotChatClientResolver = copilotChatClientResolver;
    }

    public ChatClient resolve(@Nullable State state) {
        if (state == null) {
            throw new ChatModelUnavailableException(NO_ENVIRONMENT_MESSAGE);
        }

        Long environmentId = NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID));

        if (environmentId == null) {
            throw new ChatModelUnavailableException(NO_ENVIRONMENT_MESSAGE);
        }

        State copilotState = new State();

        copilotState.set(AgentStateConstants.STATE_ENVIRONMENT_ID, environmentId);
        copilotState.set(
            AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER,
            state.get(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY));
        copilotState.set(
            AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL, state.get(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY));
        copilotState.set(
            AgentStateConstants.STATE_USER_SELECTED_REASONING_EFFORT,
            state.get(AiHubStateKeys.USER_SELECTED_REASONING_EFFORT_KEY));

        ChatClient chatClient = copilotChatClientResolver.resolve(copilotState);

        if (chatClient == null) {
            throw ChatModelUnavailableException.noProviderEnabled(environmentId);
        }

        return chatClient;
    }
}
