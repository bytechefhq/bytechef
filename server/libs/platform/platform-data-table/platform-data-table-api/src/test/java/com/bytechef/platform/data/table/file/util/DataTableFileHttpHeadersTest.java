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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import org.junit.jupiter.api.Test;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/**
 * @author Ivica Cardic
 */
class DataTableFileHttpHeadersTest {

    @Test
    void testFileIsAnAttachmentThatIsNeitherRunNorStored() {
        HttpHeaders httpHeaders = DataTableFileHttpHeaders.of(
            new DataTableFileContent(
                new DataTableFileInfo(3, "a\"b\r\nX: y.html", "text/html", 12, false), new byte[5]));

        ContentDisposition contentDisposition = httpHeaders.getContentDisposition();

        assertThat(contentDisposition.isAttachment()).isTrue();
        assertThat(contentDisposition.getFilename()).isEqualTo("a\"b\r\nX: y.html");
        assertThat(httpHeaders.getFirst(HttpHeaders.CONTENT_DISPOSITION)).matches("[\\x20-\\x7e]+");
        assertThat(httpHeaders.getContentLength()).isEqualTo(5);
        assertThat(httpHeaders.getETag()).isEqualTo("\"file-3\"");
        assertThat(httpHeaders.getContentType()).isEqualTo(MediaType.TEXT_HTML);
        assertThat(httpHeaders.getCacheControl()).isEqualTo("no-store");
        assertThat(httpHeaders.getFirst("Content-Security-Policy")).isEqualTo("default-src 'none'; sandbox");
        assertThat(httpHeaders.getFirst("Cross-Origin-Resource-Policy")).isEqualTo("same-origin");
        assertThat(httpHeaders.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    }
}
