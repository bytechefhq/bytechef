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

package com.bytechef.ai.copilot.tool.catalog;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public final class SimpleAgentToolDefinition implements AgentToolDefinition {

    private final String name;
    private final String agentTypeKey;
    private final Set<AgentToolScope> panelScopes;
    private final Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction;
    private final Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public SimpleAgentToolDefinition(
        String name, String agentTypeKey, Set<AgentToolScope> panelScopes,
        Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction,
        Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory) {

        this.name = name;
        this.agentTypeKey = agentTypeKey;
        this.panelScopes = panelScopes;
        this.chatClientFactoryFunction = chatClientFactoryFunction;
        this.toolCallbackFactory = toolCallbackFactory;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String agentTypeKey() {
        return agentTypeKey;
    }

    @Override
    @SuppressFBWarnings("EI_EXPOSE_REP")
    public Set<AgentToolScope> panelScopes() {
        return panelScopes;
    }

    @Override
    @Nullable
    public AgentToolChatClientFactory chatClientFactory(AgentToolVariant variant) {
        return chatClientFactoryFunction.apply(variant);
    }

    @Override
    public ToolCallback create(AgentToolChatClientFactory chatClientFactory) {
        return toolCallbackFactory.apply(chatClientFactory);
    }
}
