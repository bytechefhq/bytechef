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

package com.bytechef.component.slack.util;

import static com.bytechef.component.slack.constant.SlackConstants.NAME;

import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.messaging.commons.AttachmentUtils;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public class SlackFileUtils {

    private static final String EXTERNAL_MODE = "external";

    private SlackFileUtils() {
    }

    public static List<FileEntry> download(List<Map<?, ?>> files, TriggerContext context) {
        List<FileEntry> attachments = new ArrayList<>();

        for (Map<?, ?> file : files) {
            Object url = file.get("url_private_download");

            if (url == null) {
                url = file.get("url_private");
            }

            if (url == null || AttachmentUtils.isTooLarge(file.get("size"))) {
                continue;
            }

            String mimeType = file.get("mimetype") instanceof String string ? string : null;
            String name = file.get(NAME) instanceof String string ? string : null;

            Optional<FileEntry> attachment = AttachmentUtils.download(
                new Attachment(url.toString(), AttachmentUtils.getFilename(name, "file", mimeType), mimeType),
                host -> host.endsWith(".slack.com"), true, context);

            attachment.ifPresent(attachments::add);
        }

        return attachments;
    }

    public static List<Map<?, ?>> getFiles(Map<?, ?> event) {
        List<Map<?, ?>> files = new ArrayList<>();

        if (event.get("files") instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> file && !EXTERNAL_MODE.equals(file.get("mode"))) {
                    files.add(file);
                }
            }
        }

        return files;
    }
}
