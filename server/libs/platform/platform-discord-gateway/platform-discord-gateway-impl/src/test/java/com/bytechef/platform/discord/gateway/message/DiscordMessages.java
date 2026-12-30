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

package com.bytechef.platform.discord.gateway.message;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class DiscordMessages {

    static final String BOT_USER_ID = "42";
    static final String CHANNEL_ID = "500";
    static final String GUILD_ID = "700";
    static final String MENTION = "<@42>";
    static final int NORMAL_CHANNEL = 0;
    static final int THREAD_CHANNEL = 11;

    private DiscordMessages() {
    }

    static Map<String, Object> directMessage(String content) {
        Map<String, Object> message = createMessage(content);

        message.put("channel_type", 1);

        return message;
    }

    static Map<String, Object> guildMessage(@Nullable Integer channelType, String content) {
        Map<String, Object> message = createMessage(content);

        message.put("guild_id", GUILD_ID);

        if (channelType != null) {
            message.put("channel_type", channelType);
        }

        if (content.contains(BOT_USER_ID)) {
            message.put("mentions", List.of(Map.of("id", "9"), Map.of("id", BOT_USER_ID)));
        }

        return message;
    }

    static Map<String, Object> reply(int channelType, String content, String repliedAuthorId) {
        Map<String, Object> message = guildMessage(channelType, content);

        message.put("referenced_message", Map.of("id", "800", "author", Map.of("id", repliedAuthorId)));
        message.put("type", 19);

        return message;
    }

    static Map<String, Object> with(Map<String, Object> message, String key, Object value) {
        message.put(key, value);

        return message;
    }

    private static Map<String, Object> createMessage(String content) {
        Map<String, Object> message = new HashMap<>();

        message.put("attachments", List.of());
        message.put("author", Map.of("id", "7", "username", "ana", "global_name", "Ana"));
        message.put("channel_id", CHANNEL_ID);
        message.put("content", content);
        message.put("id", "900");
        message.put("mentions", List.of());
        message.put("type", 0);

        return message;
    }
}
