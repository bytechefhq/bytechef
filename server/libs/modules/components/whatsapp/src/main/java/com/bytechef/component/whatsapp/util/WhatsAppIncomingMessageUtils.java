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

import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BODY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.PHONE_NUMBER_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEXT;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TYPE;

import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.QuestionButtonPayload;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.AttachmentUtils;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class WhatsAppIncomingMessageUtils {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppIncomingMessageUtils.class);

    private static final List<String> APPROVAL_REPLY_PREFIXES = List.of("a:", "d:");
    private static final List<String> MEDIA_DOMAINS = List.of(".facebook.com", ".fbsbx.com", ".whatsapp.net");
    private static final Set<String> MEDIA_TYPES = Set.of("audio", "document", "image", "sticker", "video");

    private WhatsAppIncomingMessageUtils() {
    }

    public static List<FileEntry> getAttachments(
        Map<?, ?> message, Parameters connectionParameters, TriggerContext context) {

        Map<?, ?> media = getMedia(message);

        if (media == null || media.get(ID) == null) {
            return List.of();
        }

        Map<String, Object> mediaDetails = getMediaDetails(media.get(ID), connectionParameters, context);

        if (!(mediaDetails.get("url") instanceof String url)) {
            return List.of();
        }

        if (AttachmentUtils.isTooLarge(mediaDetails.get("file_size"))) {
            log.warn("Skipping a WhatsApp {} because it is too large", message.get(TYPE));

            return List.of();
        }

        String mimeType = media.get("mime_type") instanceof String string ? string : null;
        String filename = AttachmentUtils.getFilename(
            getFilename(media), String.valueOf(message.get(TYPE)), mimeType);

        Optional<FileEntry> attachment = AttachmentUtils.download(
            new Attachment(url, filename, mimeType), WhatsAppIncomingMessageUtils::isMediaHost, true, context);

        return attachment.map(List::of)
            .orElseGet(List::of);
    }

    public static @Nullable String getText(Map<?, ?> message) {
        String text = getString(message.get(TEXT), BODY);

        if (text == null) {
            text = getString(message.get("button"), TEXT);
        }

        if (text == null && message.get("interactive") instanceof Map<?, ?> interactive) {
            text = getInteractiveReplyTitle(interactive);
        }

        Map<?, ?> media = getMedia(message);

        if (text == null && media != null) {
            text = getString(media, "caption");

            if (text == null) {
                text = AttachmentUtils.getPlaceholder(String.valueOf(message.get(TYPE)), getFilename(media));
            }
        }

        return text;
    }

    private static @Nullable String getFilename(Map<?, ?> media) {
        return getString(media, "filename");
    }

    private static boolean isRequestReply(String id) {
        return APPROVAL_REPLY_PREFIXES.stream()
            .anyMatch(id::startsWith)
            || QuestionButtonPayload.parse(id)
                .filter(QuestionButtonPayload.Pick.class::isInstance)
                .isPresent();
    }

    private static @Nullable String getInteractiveReplyTitle(Map<?, ?> interactive) {
        for (String type : List.of("button_reply", "list_reply")) {
            Object reply = interactive.get(type);

            String id = getString(reply, ID);

            if (id != null && isRequestReply(id)) {
                return null;
            }

            String title = getString(reply, "title");

            if (title != null) {
                return title;
            }
        }

        return null;
    }

    private static @Nullable Map<?, ?> getMedia(Map<?, ?> message) {
        if (message.get(TYPE) instanceof String type && MEDIA_TYPES.contains(type) &&
            message.get(type) instanceof Map<?, ?> media) {

            return media;
        }

        return null;
    }

    private static Map<String, Object> getMediaDetails(
        Object mediaId, Parameters connectionParameters, TriggerContext context) {

        try {
            Map<String, Object> mediaDetails = context.http(http -> http.get("/" + mediaId))
                .queryParameter("phone_number_id", connectionParameters.getRequiredString(PHONE_NUMBER_ID))
                .configuration(Http.responseType(Http.ResponseType.JSON))
                .execute()
                .getBody(new TypeReference<>() {});

            return mediaDetails == null ? Map.of() : mediaDetails;
        } catch (ProviderException providerException) {
            log.warn("Skipping a WhatsApp attachment: {}", providerException.getMessage());

            return Map.of();
        }
    }

    private static @Nullable String getString(@Nullable Object object, String key) {
        if (object instanceof Map<?, ?> map && map.get(key) instanceof String string && !string.isBlank()) {
            return string;
        }

        return null;
    }

    private static boolean isMediaHost(String host) {
        return MEDIA_DOMAINS.stream()
            .anyMatch(host::endsWith);
    }
}
