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

package com.bytechef.ai.copilot.agent;

import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.IncompleteChatModelSelectionException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.agent.SelectedChatModelUnavailableException;
import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnExpression("${bytechef.ai.copilot.enabled:false} or ${bytechef.ai.hub.enabled:false}")
public class CopilotChatClientResolver implements OverrideChatClientResolver {

    private static final Logger log = LoggerFactory.getLogger(CopilotChatClientResolver.class);

    private static final String NO_ENVIRONMENT_MESSAGE =
        "The Copilot run carries no environment, so no AI provider can be resolved for it.";

    private final CatalogChatClientResolver catalogChatClientResolver;
    private final @Nullable String defaultProvider;

    @SuppressFBWarnings("EI")
    public CopilotChatClientResolver(
        ApplicationProperties applicationProperties, CatalogChatClientResolver catalogChatClientResolver) {

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot copilot = ai.getCopilot();

        this.catalogChatClientResolver = catalogChatClientResolver;
        this.defaultProvider = copilot.getProvider();
    }

    @Override
    public ChatClient resolve(@Nullable State state) {
        if (state == null) {
            throw new ChatModelUnavailableException(NO_ENVIRONMENT_MESSAGE);
        }

        Long environmentId = NumberUtils.asLong(state.get(AgentStateConstants.STATE_ENVIRONMENT_ID));

        if (environmentId == null) {
            throw new ChatModelUnavailableException(NO_ENVIRONMENT_MESSAGE);
        }

        String llmProvider = StringUtils.asString(state.get(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER));
        String llmModel = StringUtils.asString(state.get(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL));
        ReasoningEffort chatReasoningEffort =
            ReasoningEffort.parse(state.get(AgentStateConstants.STATE_USER_SELECTED_REASONING_EFFORT));

        if (llmProvider != null && llmModel != null) {
            return resolveSelected(llmProvider, llmModel, chatReasoningEffort, environmentId);
        }

        if (llmProvider != null || llmModel != null) {
            throw new IncompleteChatModelSelectionException(llmProvider, llmModel);
        }

        return resolveEnvironmentDefault(chatReasoningEffort, environmentId);
    }

    @Override
    public ChatModel resolveDefaultChatModel(int environmentId) {
        ChatModel chatModel;

        try {
            chatModel = catalogChatClientResolver.resolveDefaultChatModel(defaultProvider, environmentId);
        } catch (RuntimeException exception) {
            throw unresolvable(environmentId, exception);
        }

        if (chatModel == null) {
            throw ChatModelUnavailableException.noProviderEnabled(environmentId);
        }

        return chatModel;
    }

    private ChatClient resolveSelected(
        String llmProvider, String llmModel, @Nullable ReasoningEffort chatReasoningEffort, long environmentId) {

        ChatClient selected;

        try {
            selected = catalogChatClientResolver.resolve(
                llmProvider, llmModel, chatReasoningEffort, Math.toIntExact(environmentId));
        } catch (RuntimeException exception) {
            throw unresolvable(environmentId, exception);
        }

        if (selected == null) {
            throw new SelectedChatModelUnavailableException(llmProvider, llmModel, environmentId);
        }

        return selected;
    }

    private ChatClient resolveEnvironmentDefault(@Nullable ReasoningEffort chatReasoningEffort, long environmentId) {
        int environment = Math.toIntExact(environmentId);

        try {
            if (defaultProvider != null && !defaultProvider.isBlank()) {
                ChatClient preferred = catalogChatClientResolver.resolvePreferred(
                    defaultProvider, chatReasoningEffort, environment);

                if (preferred != null) {
                    return preferred;
                }

                log.warn(
                    "Copilot default provider '{}' (bytechef.ai.copilot.provider) is not usable in environment {} "
                        + "(disabled or no configured chat model); using the first enabled chat provider",
                    defaultProvider, environmentId);
            }

            ChatClient environmentDefault = catalogChatClientResolver.resolveDefault(chatReasoningEffort, environment);

            if (environmentDefault != null) {
                return environmentDefault;
            }
        } catch (RuntimeException exception) {
            throw unresolvable(environmentId, exception);
        }

        throw ChatModelUnavailableException.noProviderEnabled(environmentId);
    }

    private static ChatModelUnavailableException unresolvable(long environmentId, RuntimeException exception) {
        return new ChatModelUnavailableException(
            "Could not resolve the AI model in environment %d: %s".formatted(environmentId,
                ToolErrors.toUserFacingDetail(exception)),
            exception);
    }
}
