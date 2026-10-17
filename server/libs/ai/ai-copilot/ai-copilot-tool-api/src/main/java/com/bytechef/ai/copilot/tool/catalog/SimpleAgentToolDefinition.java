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

import com.bytechef.ai.agent.tool.AgentType;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public final class SimpleAgentToolDefinition implements AgentToolDefinition {

    private final String name;
    private final AgentType agentType;
    private final Set<AgentToolScope> panelScopes;
    private final Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction;
    private final Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory;
    private final boolean askCapable;

    public SimpleAgentToolDefinition(
        String name, AgentType agentType, Set<AgentToolScope> panelScopes,
        Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction,
        Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory) {

        this(name, agentType, panelScopes, chatClientFactoryFunction, toolCallbackFactory, true);
    }

    public SimpleAgentToolDefinition(
        String name, AgentType agentType, Set<AgentToolScope> panelScopes,
        Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction,
        Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory, boolean askCapable) {

        this.name = Objects.requireNonNull(name, "name");
        this.agentType = Objects.requireNonNull(agentType, "agentType");
        this.panelScopes = Set.copyOf(Objects.requireNonNull(panelScopes, "panelScopes"));
        this.chatClientFactoryFunction = Objects.requireNonNull(chatClientFactoryFunction, "chatClientFactoryFunction");
        this.toolCallbackFactory = Objects.requireNonNull(toolCallbackFactory, "toolCallbackFactory");
        this.askCapable = askCapable;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public AgentType agentType() {
        return agentType;
    }

    @Override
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

    @Override
    public boolean askCapable() {
        return askCapable;
    }
}
