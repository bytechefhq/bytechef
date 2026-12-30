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

package com.bytechef.platform.webhook.web.rest;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.webhook.annotation.ConditionalOnWebhook;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.InvalidMimeTypeException;
import org.springframework.util.MimeType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Ivica Cardic
 */
@RestController
@ConditionalOnWebhook
public class FileEntryController {

    private static final String CONTENT_SECURITY_POLICY = "Content-Security-Policy";
    private static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";

    private final TempFileStorage tempFileStorage;

    public FileEntryController(TempFileStorage tempFileStorage) {
        this.tempFileStorage = tempFileStorage;
    }

    @GetMapping("/file-entries/{id}/content")
    @ResponseBody
    public ResponseEntity<InputStreamResource> getFileEntryContent(@PathVariable("id") String id) {
        FileEntry fileEntry = FileEntry.parse(id);
        MediaType mediaType = fileEntry.getMimeType() == null
            ? MediaType.APPLICATION_OCTET_STREAM
            : getMediaType(fileEntry.getMimeType());

        boolean pdf = mediaType.equalsTypeAndSubtype(MediaType.APPLICATION_PDF);

        ResponseEntity.BodyBuilder bodyBuilder = ResponseEntity.ok()
            .contentType(pdf ? MediaType.APPLICATION_PDF : mediaType)
            .header(X_CONTENT_TYPE_OPTIONS, "nosniff");

        if (!pdf) {
            bodyBuilder.header(CONTENT_SECURITY_POLICY, "sandbox");
        }

        return bodyBuilder.body(new InputStreamResource(tempFileStorage.getInputStream(fileEntry)));
    }

    private static MediaType getMediaType(String mimeType) {
        try {
            return MediaType.asMediaType(MimeType.valueOf(mimeType));
        } catch (InvalidMimeTypeException exception) {
            int parametersIndex = mimeType.indexOf(';');

            if (parametersIndex == -1) {
                throw exception;
            }

            return MediaType.asMediaType(MimeType.valueOf(mimeType.substring(0, parametersIndex)));
        }
    }
}
