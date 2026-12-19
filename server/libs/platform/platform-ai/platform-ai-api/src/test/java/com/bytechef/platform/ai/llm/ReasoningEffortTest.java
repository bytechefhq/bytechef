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

package com.bytechef.platform.ai.llm;

import static com.bytechef.platform.ai.llm.ReasoningEffort.EXTRA;
import static com.bytechef.platform.ai.llm.ReasoningEffort.HIGH;
import static com.bytechef.platform.ai.llm.ReasoningEffort.LOW;
import static com.bytechef.platform.ai.llm.ReasoningEffort.MAX;
import static com.bytechef.platform.ai.llm.ReasoningEffort.MEDIUM;
import static com.bytechef.platform.ai.llm.ReasoningEffort.OFF;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ReasoningEffortTest {

    @Test
    void testLevelsAnthropic() {
        assertThat(ReasoningEffort.levels(Provider.ANTHROPIC)).containsExactly(LOW, MEDIUM, HIGH, EXTRA, MAX);
    }

    @Test
    void testLevelsOpenAi() {
        assertThat(ReasoningEffort.levels(Provider.OPEN_AI)).containsExactly(LOW, MEDIUM, HIGH, EXTRA);
        assertThat(ReasoningEffort.levels(Provider.AZURE_OPEN_AI)).containsExactly(LOW, MEDIUM, HIGH, EXTRA);
    }

    @Test
    void testLevelsGroq() {
        assertThat(ReasoningEffort.levels(Provider.GROQ)).containsExactly(LOW, MEDIUM, HIGH);
        assertThat(ReasoningEffort.levels(Provider.OLLAMA)).containsExactly(LOW, MEDIUM, HIGH);
    }

    @Test
    void testLevelsDeepSeek() {
        assertThat(ReasoningEffort.levels(Provider.DEEPSEEK)).isEmpty();
        assertThat(ReasoningEffort.levels(Provider.MISTRAL)).isEmpty();
    }

    @Test
    void testWireValues() {
        assertThat(EXTRA.toWireValue(Provider.ANTHROPIC)).isEqualTo("xhigh");
        assertThat(MAX.toWireValue(Provider.ANTHROPIC)).isEqualTo("max");
        assertThat(LOW.toWireValue(Provider.GROQ)).isEqualTo("low");
        assertThat(EXTRA.toWireValue(Provider.OPEN_AI)).isEqualTo("xhigh");
        assertThat(MAX.toWireValue(Provider.OPEN_AI)).isNull();
        assertThat(OFF.toWireValue(Provider.ANTHROPIC)).isNull();
        assertThat(HIGH.toWireValue(Provider.DEEPSEEK)).isNull();
    }

    @Test
    void testClamp() {
        assertThat(MAX.clamp(Provider.OPEN_AI)).isEqualTo(EXTRA);
        assertThat(MAX.clamp(Provider.GROQ)).isEqualTo(HIGH);
        assertThat(MEDIUM.clamp(Provider.GROQ)).isEqualTo(MEDIUM);
        assertThat(OFF.clamp(Provider.ANTHROPIC)).isEqualTo(OFF);
        assertThat(MEDIUM.clamp(Provider.DEEPSEEK)).isEqualTo(OFF);
    }

    @Test
    void testFetch() {
        assertThat(ReasoningEffort.fetch("high")).contains(HIGH);
        assertThat(ReasoningEffort.fetch("EXTRA")).contains(EXTRA);
        assertThat(ReasoningEffort.fetch("ultra")).isEmpty();
        assertThat(ReasoningEffort.fetch(" ")).isEmpty();
        assertThat(ReasoningEffort.fetch(null)).isEmpty();
    }
}
