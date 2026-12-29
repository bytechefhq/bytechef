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

package com.bytechef.platform.ai.usage;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.ai.guardrails.GuardrailsRun;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class AiUsageContextTest {

    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();

    @Test
    void testGuardrailsRunIsKeptWhenTheContextIsCopied() {
        AiUsageContext aiUsageContext = createAiUsageContext();

        AiUsageContext copiedAiUsageContext = aiUsageContext.withProvider("openAi");

        assertThat(copiedAiUsageContext.guardrailsRun()).isSameAs(aiUsageContext.guardrailsRun());
    }

    @Test
    void testGuardrailsRunIsOutsideOfEqualsHashCodeAndToString() {
        AiUsageContext firstAiUsageContext = createAiUsageContext();
        AiUsageContext secondAiUsageContext = createAiUsageContext();

        assertThat(firstAiUsageContext.guardrailsRun()).isNotSameAs(secondAiUsageContext.guardrailsRun());
        assertThat(firstAiUsageContext).isEqualTo(secondAiUsageContext)
            .hasSameHashCodeAs(secondAiUsageContext)
            .hasToString(secondAiUsageContext.toString());
    }

    @Test
    void testGuardrailsRunIsOutsideOfTheJson() {
        AiUsageContext aiUsageContext = createAiUsageContext();

        String json = jsonMapper.writeValueAsString(aiUsageContext);

        assertThat(json).doesNotContain("guardrailsRun");

        AiUsageContext readAiUsageContext = jsonMapper.readValue(json, AiUsageContext.class);

        assertThat(readAiUsageContext).isEqualTo(aiUsageContext);
        assertThat(readAiUsageContext.guardrailsRun()).isNotNull();
    }

    @Test
    void testInWorkspaceKeepsTheContextOfTheSameWorkspace() {
        AiUsageContext aiUsageContext = createAiUsageContext();

        assertThat(aiUsageContext.inWorkspace(3L)).isSameAs(aiUsageContext);
    }

    @Test
    void testInWorkspaceStartsAChildRunForAnotherWorkspace() {
        AiUsageContext aiUsageContext = createAiUsageContext();

        AiUsageContext otherAiUsageContext = aiUsageContext.inWorkspace(4L);

        GuardrailsRun guardrailsRun = otherAiUsageContext.guardrailsRun();

        assertThat(guardrailsRun.getParent()).isSameAs(aiUsageContext.guardrailsRun());
        assertThat(guardrailsRun.getWorkspaceId()).isEqualTo(4L);
        assertThat(otherAiUsageContext.workspaceId()).isEqualTo(3L);
        assertThat(otherAiUsageContext.inWorkspace(4L)).isSameAs(otherAiUsageContext);
    }

    private static AiUsageContext createAiUsageContext() {
        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        return builder.workspaceId(3L)
            .build();
    }
}
