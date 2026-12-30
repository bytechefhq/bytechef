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

package com.bytechef.platform.botframework;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;

/**
 * @author Ivica Cardic
 */
public final class BotFrameworkMessages {

    private static final String BOT_ID_PREFIX = "28:";
    private static final String ID = "id";
    private static final Pattern MENTION_PATTERN = Pattern.compile("<at\\b[^<>]*>([^<]*)</at>");
    private static final String NAME = "name";
    private static final Pattern QUOTE_PATTERN = Pattern.compile("<quoted\\b[^<>]*/>");
    private static final String TEXT = "text";
    private static final String TYPE = "type";

    private BotFrameworkMessages() {
    }

    public static String getText(Map<?, ?> activity) {
        String recipientId = getString(getMap(activity, "recipient"), ID);
        String text = getString(activity, TEXT);

        if (activity.get("entities") instanceof List<?> entities) {
            for (Object entity : entities) {
                if (entity instanceof Map<?, ?> mention && isMentionOf(mention, recipientId)) {
                    text = removeMention(text, mention);
                }
            }
        }

        Matcher quoteMatcher = QUOTE_PATTERN.matcher(text);

        Matcher matcher = MENTION_PATTERN.matcher(quoteMatcher.replaceAll(""));

        String message = StringEscapeUtils.unescapeHtml4(matcher.replaceAll("$1"));

        return StringUtils.strip(message.replace(' ', ' '));
    }

    public static boolean isPersonMessage(Map<?, ?> activity) {
        String conversationId = getString(getMap(activity, "conversation"), ID);
        String recipientId = getString(getMap(activity, "recipient"), ID);

        return "message".equals(activity.get(TYPE)) && !conversationId.isBlank() &&
            isPerson(getMap(activity, "from"), recipientId);
    }

    private static Map<?, ?> getMap(Map<?, ?> map, String key) {
        return map.get(key) instanceof Map<?, ?> value ? value : Map.of();
    }

    private static String getString(Map<?, ?> map, String key) {
        return map.get(key) instanceof String value ? value : "";
    }

    private static boolean isMentionOf(Map<?, ?> mention, String id) {
        Map<?, ?> mentioned = getMap(mention, "mentioned");

        return "mention".equals(mention.get(TYPE)) && !id.isEmpty() && id.equals(mentioned.get(ID));
    }

    private static boolean isPerson(Map<?, ?> from, String recipientId) {
        String fromId = getString(from, ID);

        return !fromId.isBlank() && !fromId.equals(recipientId) && !fromId.startsWith(BOT_ID_PREFIX) &&
            !"bot".equals(from.get("role"));
    }

    private static String removeMention(String text, Map<?, ?> mention) {
        String mentionText = getString(mention, TEXT);

        if (!mentionText.isBlank() && text.contains(mentionText)) {
            return text.replace(mentionText, "");
        }

        String name = getString(getMap(mention, "mentioned"), NAME);

        Matcher matcher = MENTION_PATTERN.matcher(text);

        return matcher.replaceAll(
            matchResult -> name.equals(StringEscapeUtils.unescapeHtml4(matchResult.group(1)))
                ? "" : Matcher.quoteReplacement(matchResult.group()));
    }
}
