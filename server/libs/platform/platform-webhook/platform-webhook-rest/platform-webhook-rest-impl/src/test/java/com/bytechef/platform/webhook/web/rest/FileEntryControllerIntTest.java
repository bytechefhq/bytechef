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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.file.storage.TempFileStorage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * @author Ivica Cardic
 */
class FileEntryControllerIntTest {

    private static final String CONTENT = "content";

    private final TempFileStorage tempFileStorage = mock(TempFileStorage.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new FileEntryController(tempFileStorage))
        .build();

    @BeforeEach
    void beforeEach() {
        when(tempFileStorage.getInputStream(any(FileEntry.class)))
            .thenReturn(new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8)));
    }

    @ParameterizedTest
    @CsvSource({
        "html,text/html", "html,TEXT/HTML;charset=UTF-8", "svg,image/svg+xml", "xhtml,application/xhtml+xml",
        "xml,text/xml", "png,image/png", "bin,application/octet-stream"
    })
    void testSandboxesFiles(String extension, String mimeType) throws Exception {
        mockMvc.perform(get("/file-entries/{id}/content", getId(extension, mimeType)))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(mimeType))
            .andExpect(content().string(CONTENT))
            .andExpect(header().string("Content-Security-Policy", "sandbox"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void testSandboxesFilesWithoutMimeType() throws Exception {
        mockMvc.perform(get("/file-entries/{id}/content", getId("", null)))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/octet-stream"))
            .andExpect(header().string("Content-Security-Policy", "sandbox"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void testLeavesPdfFilesToTheBrowserViewer() throws Exception {
        mockMvc.perform(get("/file-entries/{id}/content", getId("pdf", "application/pdf")))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"))
            .andExpect(header().doesNotExist("Content-Security-Policy"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void testDropsTheParametersOfAPdfMimeType() throws Exception {
        mockMvc.perform(get("/file-entries/{id}/content", getId("pdf", "application/pdf;x=\"a\",text/html,\"b\"")))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "application/pdf"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void testDropsMalformedParametersOfAMimeType() throws Exception {
        mockMvc.perform(get("/file-entries/{id}/content", getId("html", "text/html;x=\"a\",text/plain,\"b\"")))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "text/html"))
            .andExpect(header().string("Content-Security-Policy", "sandbox"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    private static String getId(String extension, String mimeType) {
        FileEntry fileEntry = new FileEntry("file", extension, mimeType, "file:/temp/file");

        return fileEntry.toId();
    }
}
