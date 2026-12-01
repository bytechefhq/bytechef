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

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.IncompleteChatModelSelectionException;
import com.bytechef.ai.agent.SelectedChatModelUnavailableException;
import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.tool.catalog.SubAgentModelRequest;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class CatalogSubAgentChatModelResolver implements SubAgentChatModelResolver {

    private static final Logger log = LoggerFactory.getLogger(CatalogSubAgentChatModelResolver.class);

    private final CatalogChatClientResolver catalogChatClientResolver;
    private final @Nullable String defaultProvider;

    @SuppressFBWarnings("EI")
    public CatalogSubAgentChatModelResolver(
        ApplicationProperties applicationProperties, CatalogChatClientResolver catalogChatClientResolver) {

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot copilot = ai.getCopilot();

        this.catalogChatClientResolver = catalogChatClientResolver;
        this.defaultProvider = copilot.getProvider();
    }

    @Override
    public ChatModel resolve(SubAgentModelRequest request) {
        String providerKey = request.llmProvider();
        String model = request.llmModel();
        Long environmentId = request.environmentId();

        if (environmentId == null) {
            throw new ChatModelUnavailableException(
                "The sub-agent call carries no environment, so no AI provider can be resolved for it.");
        }

        if (providerKey == null && model == null) {
            return resolveEnvironmentDefault(environmentId);
        }

        if (providerKey == null || model == null) {
            log.warn(
                "Subagent user-selected LLM half-set (provider={}, model={}) in environment {}", providerKey, model,
                environmentId);

            throw new IncompleteChatModelSelectionException(providerKey, model);
        }

        ChatModel chatModel;

        try {
            chatModel = catalogChatClientResolver.resolveChatModel(providerKey, model, Math.toIntExact(environmentId));
        } catch (RuntimeException exception) {
            throw unresolvable(environmentId, exception);
        }

        if (chatModel == null) {
            log.warn(
                "Subagent user-selected LLM (provider={}, model={}) could not be resolved in environment {}",
                providerKey, model, environmentId);

            throw new SelectedChatModelUnavailableException(providerKey, model, environmentId);
        }

        return chatModel;
    }

    private ChatModel resolveEnvironmentDefault(long environmentId) {
        ChatModel chatModel;

        try {
            chatModel = catalogChatClientResolver.resolveDefaultChatModel(
                defaultProvider, Math.toIntExact(environmentId));
        } catch (RuntimeException exception) {
            throw unresolvable(environmentId, exception);
        }

        if (chatModel == null) {
            throw ChatModelUnavailableException.noProviderEnabled(environmentId);
        }

        return chatModel;
    }

    private static ChatModelUnavailableException unresolvable(long environmentId, RuntimeException exception) {
        return new ChatModelUnavailableException(
            "Could not resolve the AI model in environment %d: %s".formatted(environmentId,
                ToolErrors.toUserFacingDetail(exception)),
            exception);
    }
}
