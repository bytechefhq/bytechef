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

package com.bytechef.ai.tool.catalog;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.tool.AgentToolScope;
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
    private final Set<AgentToolScope> scopes;
    private final Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction;
    private final Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory;
    private final boolean askCapable;
    private final Function<Set<String>, @Nullable String> instructionsFunction;
    private final boolean workspaceScoped;
    private final boolean embedded;
    private final boolean adminRequired;

    public SimpleAgentToolDefinition(
        String name, AgentType agentType, Set<AgentToolScope> scopes,
        Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction,
        Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory) {

        this(name, agentType, scopes, chatClientFactoryFunction, toolCallbackFactory, true);
    }

    public SimpleAgentToolDefinition(
        String name, AgentType agentType, Set<AgentToolScope> scopes,
        Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction,
        Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory, boolean askCapable) {

        this(
            name, agentType, scopes, chatClientFactoryFunction, toolCallbackFactory, askCapable, toolNames -> null,
            true, false, false);
    }

    private SimpleAgentToolDefinition(
        String name, AgentType agentType, Set<AgentToolScope> scopes,
        Function<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoryFunction,
        Function<AgentToolChatClientFactory, ToolCallback> toolCallbackFactory, boolean askCapable,
        Function<Set<String>, @Nullable String> instructionsFunction, boolean workspaceScoped, boolean embedded,
        boolean adminRequired) {

        this.name = Objects.requireNonNull(name, "name");
        this.agentType = Objects.requireNonNull(agentType, "agentType");
        this.scopes = Set.copyOf(Objects.requireNonNull(scopes, "scopes"));
        this.chatClientFactoryFunction = Objects.requireNonNull(chatClientFactoryFunction, "chatClientFactoryFunction");
        this.toolCallbackFactory = Objects.requireNonNull(toolCallbackFactory, "toolCallbackFactory");
        this.askCapable = askCapable;
        this.instructionsFunction = Objects.requireNonNull(instructionsFunction, "instructionsFunction");
        this.workspaceScoped = workspaceScoped;
        this.embedded = embedded;
        this.adminRequired = adminRequired;
    }

    public SimpleAgentToolDefinition
        withInstructions(Function<Set<String>, @Nullable String> instructionsFunction) {
        return new SimpleAgentToolDefinition(
            name, agentType, scopes, chatClientFactoryFunction, toolCallbackFactory, askCapable, instructionsFunction,
            workspaceScoped, embedded, adminRequired);
    }

    public SimpleAgentToolDefinition withoutWorkspaceScope() {
        return new SimpleAgentToolDefinition(
            name, agentType, scopes, chatClientFactoryFunction, toolCallbackFactory, askCapable, instructionsFunction,
            false, embedded, adminRequired);
    }

    public SimpleAgentToolDefinition withAdminRequired() {
        return new SimpleAgentToolDefinition(
            name, agentType, scopes, chatClientFactoryFunction, toolCallbackFactory, askCapable, instructionsFunction,
            workspaceScoped, embedded, true);
    }

    public SimpleAgentToolDefinition forEmbedded() {
        return new SimpleAgentToolDefinition(
            name, agentType, scopes, chatClientFactoryFunction, toolCallbackFactory, askCapable, instructionsFunction,
            false, true, adminRequired);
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
    public Set<AgentToolScope> scopes() {
        return scopes;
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

    @Override
    @Nullable
    public String instructions(Set<String> toolNames) {
        return instructionsFunction.apply(toolNames);
    }

    @Override
    public boolean workspaceScoped() {
        return workspaceScoped;
    }

    @Override
    public boolean embedded() {
        return embedded;
    }

    @Override
    public boolean adminRequired() {
        return adminRequired;
    }
}
