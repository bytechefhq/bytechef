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

package com.bytechef.component.telegram.util;

import static com.bytechef.component.telegram.constant.TelegramConstants.BOT_TOKEN;
import static com.bytechef.component.telegram.constant.TelegramConstants.DOCUMENT;
import static com.bytechef.component.telegram.constant.TelegramConstants.PHOTO;
import static com.bytechef.component.telegram.constant.TelegramConstants.VIDEO;

import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.AttachmentUtils;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class TelegramFileUtils {

    private static final Logger log = LoggerFactory.getLogger(TelegramFileUtils.class);

    private static final String ANIMATION = "animation";
    private static final String HOST = "api.telegram.org";
    private static final List<String> FILE_TYPES = List.of(
        ANIMATION, "audio", DOCUMENT, VIDEO, "video_note", "voice");
    private static final long MAX_FILE_SIZE = 20L * 1024 * 1024;

    private TelegramFileUtils() {
    }

    public static Optional<FileEntry> download(
        TelegramFile telegramFile, Parameters connectionParameters, TriggerContext context) {

        Long size = telegramFile.size();

        if (size != null && size > MAX_FILE_SIZE) {
            log.warn("Skipping a Telegram {} because bots can download files of up to 20 MB", telegramFile.type());

            return Optional.empty();
        }

        String filePath = getFilePath(telegramFile.id(), context);

        if (filePath == null) {
            return Optional.empty();
        }

        String url = "https://%s/file/bot%s/%s".formatted(
            HOST, connectionParameters.getRequiredString(BOT_TOKEN), filePath);
        String filename = AttachmentUtils.getFilename(
            telegramFile.name(), telegramFile.type(), telegramFile.mimeType());

        return AttachmentUtils.download(
            new Attachment(url, filename, telegramFile.mimeType()), HOST::equals, false, context);
    }

    public static List<TelegramFile> getFiles(Map<?, ?> message) {
        List<TelegramFile> telegramFiles = new ArrayList<>();

        if (message.get(PHOTO) instanceof List<?> photoSizes && !photoSizes.isEmpty() &&
            photoSizes.getLast() instanceof Map<?, ?> photoSize) {

            addFile(telegramFiles, PHOTO, photoSize, "image/jpeg");
        }

        for (String fileType : FILE_TYPES) {
            if (fileType.equals(DOCUMENT) && message.containsKey(ANIMATION)) {
                continue;
            }

            if (message.get(fileType) instanceof Map<?, ?> file) {
                addFile(telegramFiles, fileType, file, null);
            }
        }

        return telegramFiles;
    }

    private static void addFile(
        List<TelegramFile> telegramFiles, String type, Map<?, ?> file, @Nullable String defaultMimeType) {

        if (!(file.get("file_id") instanceof String id)) {
            return;
        }

        String mimeType = file.get("mime_type") instanceof String string ? string : defaultMimeType;
        String name = file.get("file_name") instanceof String string ? string : null;
        Long size = file.get("file_size") instanceof Number number ? number.longValue() : null;

        telegramFiles.add(new TelegramFile(type, id, name, mimeType, size));
    }

    private static @Nullable String getFilePath(String fileId, TriggerContext context) {
        try {
            Map<String, Object> response = context.http(http -> http.get("/getFile"))
                .queryParameter("file_id", fileId)
                .configuration(Http.responseType(Http.ResponseType.JSON))
                .execute()
                .getBody(new TypeReference<>() {});

            if (response != null && response.get("result") instanceof Map<?, ?> result &&
                result.get("file_path") instanceof String filePath) {

                return filePath;
            }

            log.warn("Skipping a Telegram file because its download path is missing");
        } catch (ProviderException providerException) {
            log.warn("Skipping a Telegram file: {}", providerException.getMessage());
        }

        return null;
    }

    public record TelegramFile(
        String type, String id, @Nullable String name, @Nullable String mimeType, @Nullable Long size) {
    }
}
