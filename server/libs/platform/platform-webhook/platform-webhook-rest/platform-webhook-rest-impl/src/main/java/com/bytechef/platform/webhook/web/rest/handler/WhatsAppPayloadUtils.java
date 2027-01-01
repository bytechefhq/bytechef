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

package com.bytechef.platform.webhook.web.rest.handler;

import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class WhatsAppPayloadUtils {

    private WhatsAppPayloadUtils() {
    }

    @SuppressWarnings("unchecked")
    static @Nullable Map<String, ?> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, ?>) map : null;
    }

    static List<Map<String, ?>> asMaps(@Nullable Object value) {
        List<Map<String, ?>> maps = new ArrayList<>();

        if (value instanceof List<?> list) {
            for (Object item : list) {
                Map<String, ?> map = asMap(item);

                if (map != null) {
                    maps.add(map);
                }
            }
        }

        return maps;
    }

    static @Nullable String fetchContactName(Map<String, ?> value, @Nullable String sender) {
        List<Map<String, ?>> contacts = asMaps(value.get("contacts"));

        Map<String, ?> contact = contacts.stream()
            .filter(
                curContact -> sender != null &&
                    (sender.equals(curContact.get("wa_id")) || sender.equals(curContact.get("user_id"))))
            .findFirst()
            .orElseGet(() -> contacts.isEmpty() ? null : contacts.getFirst());

        Map<String, ?> profile = contact == null ? null : asMap(contact.get("profile"));

        return profile != null && profile.get("name") instanceof String name && !name.isBlank() ? name : null;
    }

    static @Nullable String fetchPhoneNumberId(Map<String, ?> value) {
        Map<String, ?> metadata = asMap(value.get("metadata"));

        return metadata != null && metadata.get("phone_number_id") instanceof String phoneNumberId
            ? phoneNumberId : null;
    }

    static List<String> getSenderIds(Map<String, ?> content) {
        List<String> senderIds = new ArrayList<>();

        for (String name : List.of("from", "from_user_id")) {
            if (content.get(name) instanceof String senderId && !senderId.isBlank()) {
                senderIds.add(senderId);
            }
        }

        return senderIds;
    }

    static List<Message> getMessages(String rawBody) {
        Map<String, ?> payload;

        try {
            payload = JsonUtils.readMap(rawBody);
        } catch (Exception exception) {
            return List.of();
        }

        if (payload == null) {
            return List.of();
        }

        List<Message> messages = new ArrayList<>();

        for (Map<String, ?> entry : asMaps(payload.get("entry"))) {
            for (Map<String, ?> change : asMaps(entry.get("changes"))) {
                Map<String, ?> value = asMap(change.get("value"));

                if (value == null) {
                    continue;
                }

                for (Map<String, ?> content : asMaps(value.get("messages"))) {
                    messages.add(new Message(content, value));
                }
            }
        }

        return messages;
    }

    record Message(Map<String, ?> content, Map<String, ?> value) {
    }
}
