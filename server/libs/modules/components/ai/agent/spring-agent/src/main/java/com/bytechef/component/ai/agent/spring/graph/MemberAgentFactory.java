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

import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.content.Media;

/**
 * @author Ivica Cardic
 */
public interface MemberAgentFactory {

    /**
     * Creates the agent of a member. All expressions in the parameters and in the extensions are already evaluated.
     *
     * @param runId names this run of the member
     * @param media the images that the agent gets with its prompt
     */
    MemberAgent createAgent(
        ClusterElement member, Parameters parameters, Map<String, ?> extensions, String runId,
        MemberPosition memberPosition, List<Media> media);

    /**
     * Runs the guardrails of a member over a text. All expressions in the extensions are already evaluated.
     */
    GuardrailResult checkText(ClusterElement member, Map<String, ?> extensions, String text);

    /**
     * Adds the files that are attached to the agent itself to its prompt.
     */
    UserMessage createPrompt(Parameters parameters, String prompt);
}
