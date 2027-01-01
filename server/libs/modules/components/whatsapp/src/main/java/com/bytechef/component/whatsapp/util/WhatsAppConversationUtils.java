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

package com.bytechef.component.whatsapp.util;

import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.PHONE_NUMBER_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECEIVE_USER;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECIPIENT;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class WhatsAppConversationUtils {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppConversationUtils.class);

    private static final String LAST_MESSAGE_AT = "lastMessageAt";
    private static final int MAX_MESSAGE_IDS = 20;
    private static final String MESSAGE_IDS = "messageIds";
    private static final Duration REPLY_WINDOW = Duration.ofHours(24);
    private static final Pattern USER_ID_PATTERN = Pattern.compile("[A-Z]{2}\\.[A-Za-z0-9.]+");

    private WhatsAppConversationUtils() {
    }

    public static String getConversationId(@Nullable String phoneNumberOrUserId) {
        return isUserId(phoneNumberOrUserId) ? phoneNumberOrUserId.trim() : getDigits(phoneNumberOrUserId);
    }

    public static String getRecipientField(String phoneNumberOrUserId) {
        return isUserId(phoneNumberOrUserId) ? RECIPIENT : RECEIVE_USER;
    }

    private static String getDigits(@Nullable Object phoneNumber) {
        String string = phoneNumber == null ? "" : phoneNumber.toString();

        return string.replaceAll("\\D", "");
    }

    public static boolean isReplyWindowClosed(String to, Parameters connectionParameters, ActionContext context) {
        Map<String, ?> conversationMap = fetchConversation(getKey(to, connectionParameters), context);

        if (!(conversationMap.get(LAST_MESSAGE_AT) instanceof Number lastMessageAt)) {
            return false;
        }

        Instant closedAt = Instant.ofEpochSecond(lastMessageAt.longValue())
            .plus(REPLY_WINDOW);

        return closedAt.isBefore(Instant.now());
    }

    public static boolean registerMessage(
        String from, @Nullable String messageId, @Nullable Object timestamp, Parameters connectionParameters,
        TriggerContext context) {

        String key = getKey(from, connectionParameters);

        Optional<Map<String, ?>> conversation = context.data(
            data -> data.fetch(TriggerContext.Data.Scope.ACCOUNT, key));

        Map<String, ?> conversationMap = conversation == null ? Map.of() : conversation.orElseGet(Map::of);

        List<String> messageIds = new ArrayList<>();

        if (conversationMap.get(MESSAGE_IDS) instanceof List<?> list) {
            for (Object item : list) {
                messageIds.add(String.valueOf(item));
            }
        }

        if (messageId != null) {
            if (messageIds.contains(messageId)) {
                return false;
            }

            messageIds.add(messageId);
        }

        long lastMessageAt = getEpochSecond(timestamp);

        if (conversationMap.get(LAST_MESSAGE_AT) instanceof Number number) {
            lastMessageAt = Math.max(lastMessageAt, number.longValue());
        }

        Map<String, Object> updatedConversation = Map.of(
            LAST_MESSAGE_AT, lastMessageAt, MESSAGE_IDS,
            List.copyOf(messageIds.subList(Math.max(0, messageIds.size() - MAX_MESSAGE_IDS), messageIds.size())));

        context.data(data -> data.put(TriggerContext.Data.Scope.ACCOUNT, key, updatedConversation));

        return true;
    }

    private static Map<String, ?> fetchConversation(String key, ActionContext context) {
        try {
            Optional<Map<String, ?>> conversation = context.data(
                data -> data.fetch(ActionContext.Data.Scope.ACCOUNT, key));

            return conversation == null ? Map.of() : conversation.orElseGet(Map::of);
        } catch (RuntimeException exception) {
            log.debug("The time of the last WhatsApp message is not available", exception);

            return Map.of();
        }
    }

    private static long getEpochSecond(@Nullable Object timestamp) {
        String digits = getDigits(timestamp);

        if (!digits.isEmpty() && digits.length() <= 12) {
            return Long.parseLong(digits);
        }

        Instant now = Instant.now();

        return now.getEpochSecond();
    }

    private static String getKey(String phoneNumberOrUserId, Parameters connectionParameters) {
        return "conversation:" + connectionParameters.getRequiredString(PHONE_NUMBER_ID) + ":" +
            getConversationId(phoneNumberOrUserId);
    }

    private static boolean isUserId(@Nullable String phoneNumberOrUserId) {
        if (phoneNumberOrUserId == null) {
            return false;
        }

        Matcher matcher = USER_ID_PATTERN.matcher(phoneNumberOrUserId.trim());

        return matcher.matches();
    }
}
