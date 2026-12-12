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

package com.bytechef.messaging.commons;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.TriggerContext;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class ReplyWindowUtils {

    private static final Logger log = LoggerFactory.getLogger(ReplyWindowUtils.class);

    private static final String ELLIPSIS = "...";
    private static final String LAST_MESSAGE_AT = "lastMessageAt";
    private static final Duration REPLY_WINDOW = Duration.ofHours(24);

    private ReplyWindowUtils() {
    }

    public static String getConversationKey(@Nullable Object ownNumber, @Nullable Object otherNumber) {
        return "conversation:" + getDigits(ownNumber) + ":" + getDigits(otherNumber);
    }

    public static String getDigits(@Nullable Object phoneNumber) {
        String string = phoneNumber == null ? "" : phoneNumber.toString();

        return string.replaceAll("\\D", "");
    }

    public static String getTemplateParameterText(String text, int maxLength) {
        String normalizedText = text.strip()
            .replaceAll("\\s+", " ");

        int length = Math.max(maxLength, ELLIPSIS.length() + 1);

        if (normalizedText.length() <= length) {
            return normalizedText;
        }

        return normalizedText.substring(0, length - ELLIPSIS.length()) + ELLIPSIS;
    }

    public static boolean isReplyWindowClosed(String conversationKey, ActionContext context) {
        Map<String, ?> conversation = fetchConversation(conversationKey, context);

        if (!(conversation.get(LAST_MESSAGE_AT) instanceof Number lastMessageAt)) {
            return false;
        }

        Instant closedAt = Instant.ofEpochSecond(lastMessageAt.longValue())
            .plus(REPLY_WINDOW);

        return closedAt.isBefore(Instant.now());
    }

    public static void registerInboundMessage(String conversationKey, TriggerContext context) {
        Instant now = Instant.now();

        Map<String, Object> conversation = Map.of(LAST_MESSAGE_AT, now.getEpochSecond());

        try {
            context.data(data -> data.put(TriggerContext.Data.Scope.ACCOUNT, conversationKey, conversation));
        } catch (RuntimeException exception) {
            log.debug("The time of the last message could not be stored", exception);
        }
    }

    private static Map<String, ?> fetchConversation(String conversationKey, ActionContext context) {
        try {
            Optional<Map<String, ?>> conversation = context.data(
                data -> data.fetch(ActionContext.Data.Scope.ACCOUNT, conversationKey));

            return conversation == null ? Map.of() : conversation.orElseGet(Map::of);
        } catch (RuntimeException exception) {
            log.debug("The time of the last message is not available", exception);

            return Map.of();
        }
    }
}
