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

import com.bytechef.ai.copilot.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.copilot.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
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

    @SuppressFBWarnings("EI")
    public CatalogSubAgentChatModelResolver(CatalogChatClientResolver catalogChatClientResolver) {
        this.catalogChatClientResolver = catalogChatClientResolver;
    }

    @Override
    public @Nullable ChatModel resolve(Map<String, Object> toolContext) {
        String providerKey =
            StringUtils.asString(toolContext.get(AgentToolInvocationContext.TOOL_CONTEXT_LLM_PROVIDER_KEY));
        String model = StringUtils.asString(toolContext.get(AgentToolInvocationContext.TOOL_CONTEXT_LLM_MODEL_KEY));
        Long environmentId =
            NumberUtils.asLong(toolContext.get(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY));

        if (providerKey == null || model == null || environmentId == null) {
            return null;
        }

        try {
            ChatModel chatModel =
                catalogChatClientResolver.resolveChatModel(providerKey, model, environmentId.intValue());

            if (chatModel == null) {
                log.warn(
                    "Subagent user-selected LLM (provider={}, model={}) could not be resolved in environment {}; "
                        + "the delegate will use its default model",
                    providerKey, model, environmentId);
            }

            return chatModel;
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Subagent user-selected LLM (provider={}, model={}) failed to resolve in environment {}; "
                    + "the delegate will use its default model",
                providerKey, model, environmentId, runtimeException);

            return null;
        }
    }
}
