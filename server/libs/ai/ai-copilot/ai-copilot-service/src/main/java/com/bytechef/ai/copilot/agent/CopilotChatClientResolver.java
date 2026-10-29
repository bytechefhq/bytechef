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
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Resolves a per-request override {@link ChatClient} for Copilot conversations that carry a user-selected (provider,
 * model) pair, supplied by the chat-toolbar picker via AG-UI state keys {@code userSelectedLlmProvider} +
 * {@code userSelectedLlmModel}.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "bytechef.ai.copilot", name = "enabled", havingValue = "true")
public class CopilotChatClientResolver implements OverrideChatClientResolver {

    private static final Logger log = LoggerFactory.getLogger(CopilotChatClientResolver.class);

    private final CatalogChatClientResolver catalogChatClientResolver;
    private final String defaultProvider;

    @SuppressFBWarnings("EI")
    public CopilotChatClientResolver(
        CatalogChatClientResolver catalogChatClientResolver,
        @Value("${bytechef.ai.copilot.provider}") String defaultProvider) {

        this.catalogChatClientResolver = catalogChatClientResolver;
        this.defaultProvider = defaultProvider;
    }

    @Override
    public @Nullable ChatClient resolve(State state) {
        if (state == null) {
            return null;
        }

        Long environmentId = NumberUtils.asLong(state.get(AgentStateConstants.STATE_ENVIRONMENT_ID));

        if (environmentId == null) {
            return null;
        }

        String llmProvider = StringUtils.asString(state.get(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER));
        String llmModel = StringUtils.asString(state.get(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL));

        if (llmProvider != null && llmModel != null) {
            return catalogChatClientResolver.resolve(llmProvider, llmModel, environmentId.intValue());
        }

        if ((llmProvider == null) != (llmModel == null)) {
            log.warn(
                "Copilot user-selected LLM half-set (provider={}, model={}); using the environment default",
                llmProvider, llmModel);
        }

        if (defaultProvider != null && !defaultProvider.isBlank()) {
            ChatClient preferred =
                catalogChatClientResolver.resolvePreferred(defaultProvider, environmentId.intValue());

            if (preferred != null) {
                return preferred;
            }

            log.warn(
                "Copilot default provider '{}' (bytechef.ai.copilot.provider) is not usable in environment {} "
                    + "(disabled or no configured chat model); falling back to the first enabled chat provider",
                defaultProvider, environmentId);
        }

        return catalogChatClientResolver.resolveDefault(environmentId.intValue());
    }

    @Override
    public @Nullable ChatModel resolveDefaultChatModel(int environmentId) {
        return catalogChatClientResolver.resolveDefaultChatModel(defaultProvider, environmentId);
    }
}
