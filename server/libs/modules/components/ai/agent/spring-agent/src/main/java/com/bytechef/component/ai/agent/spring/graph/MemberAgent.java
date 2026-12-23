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

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.agent.Agent;
import org.springframework.ai.chat.messages.Message;

/**
 * One run of an agent of the container.
 *
 * @author Ivica Cardic
 */
public interface MemberAgent {

    /**
     * {@code null} when the agent is paused before it could go on.
     */
    @Nullable
    Agent<String, String> getAgent();

    /**
     * The tool calls and results from before the pause that the agent goes on after, empty when it starts.
     */
    List<Message> getResumedToolRounds();

    /**
     * Whether a tool of the agent has paused the run, or has to wait until the run is no longer paused.
     */
    boolean isPaused();

    /**
     * Reads the fields of the agent's reply, or returns the reply when the agent answers with text.
     */
    Object toValue(String reply);
}
