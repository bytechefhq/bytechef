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

package com.bytechef.component.ai.llm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AnthropicThinkingUtilsTest {

    @Test
    void testCanDisableThinking() {
        assertThat(AnthropicThinkingUtils.canDisableThinking("claude-opus-4-7")).isTrue();
        assertThat(AnthropicThinkingUtils.canDisableThinking("claude-opus-5-5")).isFalse();
        assertThat(AnthropicThinkingUtils.canDisableThinking("claude-fable-5-2")).isFalse();
        assertThat(AnthropicThinkingUtils.canDisableThinking("claude-mythos-1")).isFalse();
        assertThat(AnthropicThinkingUtils.canDisableThinking("claude-sonnet-5-5")).isFalse();
    }

    @Test
    void testIsAlwaysThinking() {
        assertThat(AnthropicThinkingUtils.isAlwaysThinking("claude-opus-5-5-20261101")).isTrue();
        assertThat(AnthropicThinkingUtils.isAlwaysThinking("claude-sonnet-5-5")).isFalse();
    }

    @Test
    void testIsBetweenToolsThinking() {
        assertThat(AnthropicThinkingUtils.isBetweenToolsThinking("claude-sonnet-5-5")).isTrue();
        assertThat(AnthropicThinkingUtils.isBetweenToolsThinking("claude-opus-5-5")).isFalse();
    }
}
