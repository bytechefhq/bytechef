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
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public interface AgentToolDefinition {

    String name();

    AgentType agentType();

    Set<AgentToolScope> scopes();

    @Nullable
    AgentToolChatClientFactory chatClientFactory(AgentToolVariant variant);

    ToolCallback create(AgentToolChatClientFactory chatClientFactory);

    default boolean askCapable() {
        return true;
    }

    default boolean workspaceScoped() {
        return true;
    }

    default boolean embedded() {
        return false;
    }

    default boolean adminRequired() {
        return embedded();
    }

    @Nullable
    default String instructions(Set<String> toolNames) {
        return null;
    }
}
