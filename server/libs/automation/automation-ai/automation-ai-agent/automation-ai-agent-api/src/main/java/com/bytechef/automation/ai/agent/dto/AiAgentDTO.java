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

package com.bytechef.automation.ai.agent.dto;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.platform.component.definition.Respondents;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings({
    "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
})
public record AiAgentDTO(
    AiAgent agent, long projectId, List<AiAgentChannel> channels, List<AiAgentElement> elements,
    boolean unpublishedChanges,
    int lastPublishedVersion, @Nullable Instant publishedDate) {

    public boolean hasRespondents() {
        Map<String, ?> settings = agent.getSettings();

        return settings.containsKey(Respondents.RESPONDENTS);
    }

    public Map<String, ?> settings() {
        Map<String, Object> settings = new LinkedHashMap<>(agent.getSettings());

        settings.remove(Respondents.RESPONDENTS);

        return settings;
    }
}
