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

package com.bytechef.component.rocketchat.util;

import static com.bytechef.component.rocketchat.constant.RocketchatConstants.DOMAIN;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.NAME;

import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.AttachmentUtils;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class RocketchatFileUtils {

    private static final Logger log = LoggerFactory.getLogger(RocketchatFileUtils.class);

    private static final String THUMBNAIL_PREFIX = "thumb-";

    private RocketchatFileUtils() {
    }

    public static List<FileEntry> download(
        List<Map<?, ?>> files, Parameters connectionParameters, TriggerContext context) {

        List<FileEntry> attachments = new ArrayList<>();
        String host = connectionParameters.getRequiredString(DOMAIN) + ".rocket.chat";

        for (Map<?, ?> file : files) {
            if (!(file.get("_id") instanceof String id) || AttachmentUtils.isTooLarge(file.get("size"))) {
                continue;
            }

            String mimeType = file.get("type") instanceof String string ? string : null;
            String name = file.get(NAME) instanceof String string ? string : "file";

            String encodedName = URLEncoder.encode(name, StandardCharsets.UTF_8);

            String url = "https://%s/file-upload/%s/%s".formatted(host, id, encodedName.replace("+", "%20"));

            Optional<FileEntry> attachment = AttachmentUtils.download(
                new Attachment(url, AttachmentUtils.getFilename(name, "file", mimeType), mimeType),
                host::equalsIgnoreCase, true, context);

            attachment.ifPresent(attachments::add);
        }

        return attachments;
    }

    public static List<Map<?, ?>> getFiles(String messageId, TriggerContext context) {
        Map<String, Object> response;

        try {
            response = context.http(http -> http.get("/chat.getMessage"))
                .queryParameter("msgId", messageId)
                .configuration(Http.responseType(Http.ResponseType.JSON))
                .execute()
                .getBody(new TypeReference<>() {});
        } catch (ProviderException providerException) {
            log.warn("Could not look up the files of a Rocket.Chat message: {}", providerException.getMessage());

            return List.of();
        }

        if (response == null || !(response.get("message") instanceof Map<?, ?> message)) {
            return List.of();
        }

        List<Map<?, ?>> files = new ArrayList<>();

        if (message.get("files") instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> file && !isThumbnail(file)) {
                    files.add(file);
                }
            }
        }

        if (files.isEmpty() && message.get("file") instanceof Map<?, ?> file) {
            files.add(file);
        }

        return files;
    }

    private static boolean isThumbnail(Map<?, ?> file) {
        return file.get(NAME) instanceof String name && name.startsWith(THUMBNAIL_PREFIX);
    }
}
