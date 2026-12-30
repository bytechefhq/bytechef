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

import com.bytechef.platform.discord.gateway.bot.DiscordBotConnection;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.message.DiscordMessage.Place;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class DiscordMessageFilter {

    private static final Set<Integer> ACCEPTED_TYPES = Set.of(0, 19);
    private static final List<String> FILE_KEYS = List.of("url", "filename", "content_type", "size");
    private static final int REPLY_TYPE = 19;
    private static final Set<Integer> THREAD_CHANNEL_TYPES = Set.of(10, 11, 12);

    private DiscordMessageFilter() {
    }

    static Optional<DiscordMessage> filter(DiscordBotConnection discordBotConnection, Map<String, ?> message) {
        String botUserId = discordBotConnection.getBotUserId();
        Map<?, ?> author = toMap(message.get("author"));

        if (botUserId == null || !isFromPerson(message, author) || !isAccepted(message.get("type"), ACCEPTED_TYPES)) {
            return Optional.empty();
        }

        String guildId = getString(message, "guild_id");
        Place place = getPlace(message, guildId);
        boolean botMentioned = isMentioned(message, botUserId);

        Map<?, ?> repliedMessage = getRepliedMessage(message);
        boolean repliesToBot = botUserId.equals(toMap(repliedMessage.get("author")).get("id"));

        if (!isWanted(discordBotConnection, guildId, place, botMentioned || repliesToBot)) {
            return Optional.empty();
        }

        String text = removeMention(Objects.toString(message.get("content"), ""), botUserId);
        List<Map<String, Object>> files = getFiles(message);

        if (text.isEmpty() && files.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(
            new DiscordMessage(
                String.valueOf(message.get("id")), String.valueOf(message.get("channel_id")), guildId,
                String.valueOf(author.get("id")), getPersonName(author), text, files, place, botMentioned,
                getString(repliedMessage, "id"), repliesToBot));
    }

    private static List<Map<String, Object>> getFiles(Map<String, ?> message) {
        List<Map<String, Object>> files = new ArrayList<>();

        for (Map<?, ?> attachment : toMaps(message.get("attachments"))) {
            Map<String, Object> file = new HashMap<>();

            for (String key : FILE_KEYS) {
                Object value = attachment.get(key);

                if (value != null) {
                    file.put(key, value);
                }
            }

            files.add(file);
        }

        return files;
    }

    private static String getPersonName(Map<?, ?> author) {
        String globalName = getString(author, "global_name");

        return globalName == null ? Objects.toString(author.get("username"), "") : globalName;
    }

    private static Place getPlace(Map<String, ?> message, @Nullable String guildId) {
        if (guildId == null) {
            return Place.DIRECT_MESSAGE;
        }

        return message.get("channel_type") instanceof Integer channelType
            ? isThread(channelType) ? Place.THREAD : Place.CHANNEL : Place.UNKNOWN;
    }

    private static Map<?, ?> getRepliedMessage(Map<String, ?> message) {
        return Objects.equals(message.get("type"), REPLY_TYPE) ? toMap(message.get("referenced_message")) : Map.of();
    }

    private static @Nullable String getString(Map<?, ?> map, String key) {
        return map.get(key) instanceof String string && !string.isEmpty() ? string : null;
    }

    private static boolean isAccepted(@Nullable Object type, Set<Integer> types) {
        return type instanceof Integer integer && types.contains(integer);
    }

    private static boolean isFromPerson(Map<String, ?> message, Map<?, ?> author) {
        return message.get("webhook_id") == null && author.get("id") != null &&
            !Boolean.TRUE.equals(author.get("bot"));
    }

    private static boolean isMentioned(Map<String, ?> message, String botUserId) {
        for (Map<?, ?> mention : toMaps(message.get("mentions"))) {
            if (botUserId.equals(mention.get("id"))) {
                return true;
            }
        }

        return false;
    }

    static boolean isThread(int channelType) {
        return THREAD_CHANNEL_TYPES.contains(channelType);
    }

    private static boolean isWanted(
        DiscordBotConnection discordBotConnection, @Nullable String guildId, Place place, boolean botMentioned) {

        DiscordBot discordBot = discordBotConnection.getDiscordBot();

        if (place == Place.DIRECT_MESSAGE) {
            return discordBot.allowDirectMessages();
        }

        if (discordBot.guildId() != null && !Objects.equals(discordBot.guildId(), guildId)) {
            return false;
        }

        return botMentioned || (place != Place.CHANNEL && discordBotConnection.isMessageContent());
    }

    private static String removeMention(String content, String botUserId) {
        return content.replace("<@" + botUserId + ">", "")
            .replace("<@!" + botUserId + ">", "")
            .strip();
    }

    private static Map<?, ?> toMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }

    private static List<Map<?, ?>> toMaps(@Nullable Object value) {
        List<Map<?, ?>> maps = new ArrayList<>();

        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    maps.add(map);
                }
            }
        }

        return maps;
    }
}
