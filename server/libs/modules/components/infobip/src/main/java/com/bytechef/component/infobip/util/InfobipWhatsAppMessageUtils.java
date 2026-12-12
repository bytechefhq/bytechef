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

package com.bytechef.component.infobip.util;

import static com.bytechef.component.infobip.constant.InfobipConstants.BASE_URL;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEXT;
import static com.bytechef.component.infobip.constant.InfobipConstants.TYPE;

import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.messaging.commons.AttachmentUtils;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class InfobipWhatsAppMessageUtils {

    private static final String INFOBIP_DOMAIN = ".infobip.com";
    private static final Set<String> MEDIA_TYPES = Set.of("AUDIO", "DOCUMENT", "IMAGE", "STICKER", "VIDEO", "VOICE");

    private InfobipWhatsAppMessageUtils() {
    }

    public static List<FileEntry> getAttachments(
        Map<?, ?> message, Parameters connectionParameters, TriggerContext triggerContext) {

        if (!isMedia(message) || !(message.get("url") instanceof String url)) {
            return List.of();
        }

        String connectionHost = connectionParameters.getRequiredString(BASE_URL);

        Optional<FileEntry> attachment = AttachmentUtils.download(
            new Attachment(url, null, null),
            host -> host.endsWith(INFOBIP_DOMAIN) || host.equalsIgnoreCase(connectionHost), true, triggerContext);

        return attachment.map(List::of)
            .orElseGet(List::of);
    }

    public static @Nullable String getText(Map<?, ?> message) {
        for (String key : List.of(TEXT, "caption", "title")) {
            if (message.get(key) instanceof String text && !text.isBlank()) {
                return text;
            }
        }

        if (!isMedia(message)) {
            return null;
        }

        String type = String.valueOf(message.get(TYPE));

        return AttachmentUtils.getPlaceholder(type.toLowerCase(Locale.ROOT), null);
    }

    private static boolean isMedia(Map<?, ?> message) {
        return message.get(TYPE) instanceof String type && MEDIA_TYPES.contains(type);
    }
}
