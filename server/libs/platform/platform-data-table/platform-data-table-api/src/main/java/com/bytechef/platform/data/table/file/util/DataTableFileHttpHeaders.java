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

package com.bytechef.platform.data.table.file.util;

import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;

/**
 * @author Ivica Cardic
 */
public final class DataTableFileHttpHeaders {

    private static final String CONTENT_SECURITY_POLICY = "Content-Security-Policy";
    private static final String CROSS_ORIGIN_RESOURCE_POLICY = "Cross-Origin-Resource-Policy";
    private static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";

    private DataTableFileHttpHeaders() {
    }

    public static HttpHeaders of(DataTableFileContent dataTableFileContent) {
        byte[] content = dataTableFileContent.content();
        DataTableFileInfo dataTableFileInfo = dataTableFileContent.file();

        ContentDisposition contentDisposition = ContentDisposition.attachment()
            .filename(dataTableFileInfo.name(), StandardCharsets.UTF_8)
            .build();

        HttpHeaders httpHeaders = new HttpHeaders();

        httpHeaders.setCacheControl(CacheControl.noStore());
        httpHeaders.setContentDisposition(contentDisposition);
        httpHeaders.setContentLength(content.length);
        httpHeaders.setContentType(toMediaType(dataTableFileInfo.mimeType()));
        httpHeaders.setETag("\"file-" + dataTableFileInfo.id() + "\"");
        httpHeaders.set(CONTENT_SECURITY_POLICY, "default-src 'none'; sandbox");
        httpHeaders.set(CROSS_ORIGIN_RESOURCE_POLICY, "same-origin");
        httpHeaders.set(X_CONTENT_TYPE_OPTIONS, "nosniff");

        return httpHeaders;
    }

    private static MediaType toMediaType(String mimeType) {
        try {
            MediaType mediaType = MediaType.parseMediaType(mimeType);

            if (!mediaType.isConcrete()) {
                return MediaType.APPLICATION_OCTET_STREAM;
            }

            Charset charset = mediaType.getCharset();

            if (charset == null) {
                return new MediaType(mediaType.getType(), mediaType.getSubtype());
            }

            return new MediaType(mediaType.getType(), mediaType.getSubtype(), charset);
        } catch (InvalidMediaTypeException invalidMediaTypeException) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
