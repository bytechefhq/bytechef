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

package com.bytechef.component.ai.llm.anthropic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
class AnthropicUsageSemanticsTest {

    @Test
    void testPromptTokensIncludeTheCachedTokens() {
        com.anthropic.models.messages.Usage anthropicUsage = mock(com.anthropic.models.messages.Usage.class);

        when(anthropicUsage.inputTokens()).thenReturn(10L);
        when(anthropicUsage.outputTokens()).thenReturn(5L);
        when(anthropicUsage.cacheReadInputTokens()).thenReturn(Optional.of(100L));
        when(anthropicUsage.cacheCreationInputTokens()).thenReturn(Optional.empty());

        AnthropicChatModel anthropicChatModel = mock(AnthropicChatModel.class, CALLS_REAL_METHODS);

        Usage usage = ReflectionTestUtils.invokeMethod(anthropicChatModel, "getDefaultUsage", anthropicUsage);

        assertThat(usage).isNotNull();
        assertThat(usage.getPromptTokens())
            .as("AiUsageTokens records prompt tokens as the full input, cached tokens included")
            .isEqualTo(110);
        assertThat(usage.getCacheReadInputTokens()).isEqualTo(100);
    }
}
