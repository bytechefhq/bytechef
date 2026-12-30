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

package com.bytechef.platform.component.definition.ai.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ChatMemoryConversationKeysTest {

    @Test
    void testKeyIsTheOneTheAgentUses() {
        assertThat(ChatMemoryConversationKeys.getKey("agent-1", 1L, false, "customer-42"))
            .isEqualTo("agent-1:1:live:customer-42");
        assertThat(ChatMemoryConversationKeys.getKey("agent-1", 2L, true, "customer-42"))
            .isEqualTo("agent-1:2:test:customer-42");
        assertThat(ChatMemoryConversationKeys.getKey("agent-1", 1L, false, "c".repeat(255)))
            .isEqualTo("agent-1:1:live:299e2358-d8c5-3c2c-8cd2-93a3622b5055");
    }

    @Test
    void testLongestKeyIsNotShortened() {
        assertThat(ChatMemoryConversationKeys.getKey("agent-1", 1L, false, "c".repeat(240)))
            .isEqualTo("agent-1:1:live:" + "c".repeat(240));
    }

    @Test
    void testConversationWithoutAScopeKeepsItsId() {
        assertThat(ChatMemoryConversationKeys.getKey(null, 1L, false, "customer-42")).isEqualTo("customer-42");
        assertThat(ChatMemoryConversationKeys.getKey(" ", 1L, false, "customer-42")).isEqualTo("customer-42");
    }
}
