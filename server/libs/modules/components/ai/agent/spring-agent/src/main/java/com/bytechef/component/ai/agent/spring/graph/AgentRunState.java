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

package com.bytechef.component.ai.agent.spring.graph;

import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.ai.agent.tool.PausedAgentStorage;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@SuppressFBWarnings("EI")
public record AgentRunState(
    ConversationState conversation, Map<String, ConversationState> deferredConversations,
    Map<String, GroupRun> groupRuns, Map<String, MemberRun> memberRuns, @Nullable String pausedRun,
    Map<String, String> routes) {

    public static final PausedAgentStorage<AgentRunState> STORAGE = new PausedAgentStorage<>(
        AgentRunState.class, "__BYTECHEF_SPRING_AGENT_RUN__", "__BYTECHEF_SPRING_AGENT_RUN_KEY__",
        "__SPRING_AGENT_RUN_");

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GroupRun(
        String output, Map<String, Object> outputs, Map<String, Integer> runCounts, @Nullable Object value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MemberRun(String reply, ConversationState messages, @Nullable Object value) {
    }
}
