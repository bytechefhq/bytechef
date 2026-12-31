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

package com.bytechef.platform.file.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.file.storage.service.FileStorageService;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class EditorTempFileStorageTest {

    private static final String DIRECTORY = "editor/temp";

    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final EditorTempFileStorage tempFileStorage = new EditorTempFileStorageImpl(fileStorageService);

    @Test
    void testReadsAFileOfItsDirectory() {
        FileEntry fileEntry = new FileEntry("invoice.pdf", "s3://bucket/public/editor/temp/invoice.pdf");
        InputStream inputStream = new ByteArrayInputStream(new byte[] {
            1
        });

        when(fileStorageService.isStoredIn(DIRECTORY, fileEntry)).thenReturn(true);
        when(fileStorageService.getContentLength(DIRECTORY, fileEntry)).thenReturn(1L);
        when(fileStorageService.getInputStream(DIRECTORY, fileEntry)).thenReturn(inputStream);
        when(fileStorageService.readFileToString(DIRECTORY, fileEntry)).thenReturn("content");

        assertThat(tempFileStorage.getContentLength(fileEntry)).isEqualTo(1L);
        assertThat(tempFileStorage.getInputStream(fileEntry)).isSameAs(inputStream);
        assertThat(tempFileStorage.readFileToString(fileEntry)).isEqualTo("content");
    }

    @Test
    void testDeletesAFileOfItsDirectory() {
        FileEntry fileEntry = new FileEntry("invoice.pdf", "s3://bucket/public/editor/temp/invoice.pdf");

        when(fileStorageService.isStoredIn(DIRECTORY, fileEntry)).thenReturn(true);

        tempFileStorage.deleteFile(fileEntry);

        verify(fileStorageService).deleteFile(DIRECTORY, fileEntry);
    }

    @Test
    void testRefusesAFileOfAnotherDirectory() {
        FileEntry fileEntry = new FileEntry("1.json", "s3://bucket/public/temp/1.json");

        when(fileStorageService.isStoredIn(DIRECTORY, fileEntry)).thenReturn(false);

        List<ThrowingCallable> throwingCallables = List.of(
            () -> tempFileStorage.getContentLength(fileEntry), () -> tempFileStorage.getInputStream(fileEntry),
            () -> tempFileStorage.getOutputStream(fileEntry), () -> tempFileStorage.getOutputStream(fileEntry, true),
            () -> tempFileStorage.readFileToString(fileEntry), () -> tempFileStorage.deleteFile(fileEntry));

        for (ThrowingCallable throwingCallable : throwingCallables) {
            assertThatThrownBy(throwingCallable).isInstanceOf(FileStorageException.class);
        }

        verify(fileStorageService, never()).getContentLength(anyString(), any(FileEntry.class));
        verify(fileStorageService, never()).getInputStream(anyString(), any(FileEntry.class));
        verify(fileStorageService, never()).getOutputStream(anyString(), any(FileEntry.class));
        verify(fileStorageService, never()).getOutputStream(anyString(), any(FileEntry.class), eq(true));
        verify(fileStorageService, never()).readFileToString(anyString(), any(FileEntry.class));
        verify(fileStorageService, never()).deleteFile(anyString(), any(FileEntry.class));
    }

    @Test
    void testStoresFilesUnderGeneratedNames() {
        InputStream inputStream = new ByteArrayInputStream(new byte[] {
            1
        });

        FileEntry textFileEntry = new FileEntry("note.txt", "s3://bucket/public/editor/temp/a.txt");
        FileEntry streamFileEntry = new FileEntry("invoice.pdf", "s3://bucket/public/editor/temp/b.pdf");

        when(fileStorageService.storeFileContent(DIRECTORY, "note.txt", "text", true)).thenReturn(textFileEntry);
        when(fileStorageService.storeFileContent(DIRECTORY, "invoice.pdf", inputStream, true))
            .thenReturn(streamFileEntry);

        assertThat(tempFileStorage.storeFileContent("note.txt", "text")).isEqualTo(textFileEntry);
        assertThat(tempFileStorage.storeFileContent("invoice.pdf", inputStream)).isEqualTo(streamFileEntry);
    }
}
