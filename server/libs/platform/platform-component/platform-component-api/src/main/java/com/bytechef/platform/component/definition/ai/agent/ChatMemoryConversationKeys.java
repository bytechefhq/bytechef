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

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class ChatMemoryConversationKeys {

    private static final int MAX_KEY_LENGTH = 255;

    private ChatMemoryConversationKeys() {
    }

    public static String getKey(
        @Nullable String conversationScope, @Nullable Long environmentId, boolean editorEnvironment,
        String conversationId) {

        if (conversationScope == null || conversationScope.isBlank()) {
            return conversationId;
        }

        String prefix = "%s:%s:%s:".formatted(conversationScope, environmentId, editorEnvironment ? "test" : "live");

        String key = prefix + conversationId;

        if (key.length() <= MAX_KEY_LENGTH) {
            return key;
        }

        return prefix + UUID.nameUUIDFromBytes(conversationId.getBytes(StandardCharsets.UTF_8));
    }
}
