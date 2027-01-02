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

package com.bytechef.platform.data.table.file.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.DataTableFileLocation;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorageImpl;
import com.bytechef.platform.data.table.file.util.PictureTestFiles;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.apache.tika.Tika;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
class DataTableFileFacadeTest {

    private static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);

    @TempDir
    private Path tempDirPath;

    @Test
    void testFetchFileContentLogsTheClassOfEveryCauseAndNoMessage(CapturedOutput capturedOutput) {
        DataTableFileService dataTableFileService = mock(DataTableFileService.class);
        DataTableFileStorage dataTableFileStorage = mock(DataTableFileStorage.class);

        when(dataTableFileService.fetchFileLocation(1, 0, 5))
            .thenReturn(Optional.of(new DataTableFileLocation("storage-1", "file:///bucket/storage-1")));
        when(dataTableFileStorage.readFile("storage-1", "file:///bucket/storage-1")).thenThrow(
            new FileStorageException(
                "Failed to open storage-1",
                new UncheckedIOException(
                    "Failed to read /bucket/storage-1", new NoSuchFileException("/bucket/storage-1"))));

        DataTableFileFacade dataTableFileFacade = new DataTableFileFacadeImpl(
            dataTableFileService, dataTableFileStorage, new Tika());

        DataTableFileInfo dataTableFileInfo = new DataTableFileInfo(5, "cat.png", "image/png", 7, true);

        assertThatThrownBy(() -> dataTableFileFacade.fetchFileContent(1, 0, dataTableFileInfo))
            .isInstanceOf(DataTableException.class)
            .hasMessage("The file could not be read")
            .hasNoCause();
        assertThat(capturedOutput)
            .contains(
                "File 5 could not be read: com.bytechef.file.storage.exception.FileStorageException <- " +
                    "java.io.UncheckedIOException <- java.nio.file.NoSuchFileException")
            .doesNotContain("storage-1", "bucket", "Failed to");
    }

    @Test
    void testStoreUploadRemovesStoredBytesWhenStoringAndMarkingFail() {
        AtomicBoolean stored = new AtomicBoolean();

        FilesystemFileStorageService filesystemFileStorageService = new FilesystemFileStorageService(
            tempDirPath.toString()) {

            @Override
            public FileEntry storeFileContent(
                String directory, String filename, byte[] data, boolean generateFilename) {

                super.storeFileContent(directory, filename, data, generateFilename);

                stored.set(fileExists(directory, filename));

                throw new FileStorageException("Connection lost");
            }
        };

        DataTableFile dataTableFile = new DataTableFile();

        dataTableFile.setDataTableId(1);
        dataTableFile.setId(5L);
        dataTableFile.setStorageName("storage-1");

        DataTableFileService dataTableFileService = mock(DataTableFileService.class);

        when(dataTableFileService.addWaitingFile(any(), anyLong())).thenReturn(dataTableFile);
        doThrow(new IllegalStateException("Database unavailable"))
            .when(dataTableFileService)
            .markFilesDeleted(1, 0, List.of(5L));

        DataTableFileFacade dataTableFileFacade = new DataTableFileFacadeImpl(
            dataTableFileService, new DataTableFileStorageImpl(filesystemFileStorageService), new Tika());

        NewDataTableFile newDataTableFile = new NewDataTableFile(
            1, 0, "photo", "cat.png", "image/png", true, 7, 9);

        assertThatThrownBy(() -> dataTableFileFacade.storeUpload(newDataTableFile, CONTENT))
            .isInstanceOf(DataTableException.class)
            .hasMessage("The file could not be stored")
            .hasNoCause();
        assertThat(stored).isTrue();
        assertThat(filesystemFileStorageService.fileExists("data_table_files", "storage-1")).isFalse();

        verify(dataTableFileService).markFilesDeleted(1, 0, List.of(5L));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("uploads")
    void testUploadFileDecidesNameTypeAndPicture(
        String description, String name, byte[] content, String expectedName, String expectedMimeType,
        boolean expectedPicture) {

        assertThat(uploadFile(createTika(), name, content)).isEqualTo(
            new NewDataTableFile(1, 0, "photo", expectedName, expectedMimeType, expectedPicture, 7, 9));
    }

    @Test
    void testUploadFileStoresATypeThatIsTooLongAsUnknown() {
        Tika tika = mock(Tika.class);

        when(tika.detect(any(byte[].class), any(String.class)))
            .thenReturn("application/" + "a".repeat(243), "application/" + "a".repeat(244));

        NewDataTableFile newDataTableFile = uploadFile(tika, "cat.bin", CONTENT);

        assertThat(newDataTableFile.mimeType()).hasSize(255);

        newDataTableFile = uploadFile(tika, "cat.bin", CONTENT);

        assertThat(newDataTableFile.mimeType()).isEqualTo("application/octet-stream");
    }

    @Test
    void testANameThatIsTooLongIsRefusedBeforeAnythingElse() {
        DataTableFileService dataTableFileService = mock(DataTableFileService.class);
        DataTableFileStorage dataTableFileStorage = mock(DataTableFileStorage.class);
        Tika tika = mock(Tika.class);

        DataTableFileFacade dataTableFileFacade = new DataTableFileFacadeImpl(
            dataTableFileService, dataTableFileStorage, tika);

        DataTableFileUploadRequest dataTableFileUploadRequest = createUploadRequest("a".repeat(300));

        assertThatThrownBy(() -> dataTableFileFacade.checkUpload(dataTableFileUploadRequest))
            .isInstanceOf(DataTableException.class)
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(DataTableErrorType.FILE_NAME_INVALID);
        assertThatThrownBy(() -> dataTableFileFacade.uploadFile(dataTableFileUploadRequest, CONTENT))
            .isInstanceOf(DataTableException.class)
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(DataTableErrorType.FILE_NAME_INVALID);

        verifyNoInteractions(dataTableFileService, dataTableFileStorage, tika);
    }

    private static Tika createTika() {
        try (AnnotationConfigApplicationContext applicationContext = new AnnotationConfigApplicationContext()) {
            applicationContext.scan("com.bytechef.platform.data.table.file.config");
            applicationContext.refresh();

            return applicationContext.getBean("dataTableFileTika", Tika.class);
        }
    }

    private static DataTableFileUploadRequest createUploadRequest(String name) {
        return new DataTableFileUploadRequest(1, 0, "photo", name, 7, 9);
    }

    private static NewDataTableFile uploadFile(Tika tika, String name, byte[] content) {
        DataTableFile dataTableFile = new DataTableFile();

        dataTableFile.setId(5L);
        dataTableFile.setStorageName("storage-1");
        dataTableFile.setUploadId("upload-1");

        DataTableFileService dataTableFileService = mock(DataTableFileService.class);
        DataTableFileStorage dataTableFileStorage = mock(DataTableFileStorage.class);

        when(dataTableFileService.addWaitingFile(any(), anyLong())).thenReturn(dataTableFile);
        when(dataTableFileStorage.storeFile("storage-1", content))
            .thenReturn(new FileEntry("storage-1", "file:///bucket/storage-1"));

        DataTableFileFacade dataTableFileFacade = new DataTableFileFacadeImpl(
            dataTableFileService, dataTableFileStorage, tika);

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.uploadFile(
            createUploadRequest(name), content);

        assertThat(dataTableStoredUpload.uploadId()).isEqualTo("upload-1");

        ArgumentCaptor<NewDataTableFile> argumentCaptor = ArgumentCaptor.forClass(NewDataTableFile.class);

        verify(dataTableFileService).addWaitingFile(argumentCaptor.capture(), eq((long) content.length));

        return argumentCaptor.getValue();
    }

    private static Stream<Arguments> uploads() {
        byte[] html = "<!DOCTYPE html><html><body><script>alert(1)</script></body></html>".getBytes(
            StandardCharsets.UTF_8);
        byte[] pdf = "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n".getBytes(StandardCharsets.UTF_8);
        byte[] unknown = {
            0x01, 0x02, 0x03, (byte) 0xFE, 0x00, 0x11
        };

        return Stream.of(
            Arguments.of("HTML named .png", "../a.png", html, "a.png", "text/html", false),
            Arguments.of("PDF without an ending", "report", pdf, "report", "application/pdf", false),
            Arguments.of("unknown bytes", "data", unknown, "data", "application/octet-stream", false),
            Arguments.of("unknown bytes named .png", "x.png", unknown, "x.png", "image/png", false),
            Arguments.of("unknown bytes named .html", "x.html", unknown, "x.html", "text/html", false),
            Arguments.of("GIF", "cat.png", PictureTestFiles.createGif(), "cat.png", "image/gif", false),
            Arguments.of("PNG", "cat", PictureTestFiles.createPng(3, 2), "cat", "image/png", true),
            Arguments.of("baseline JPEG", "cat", PictureTestFiles.createJpeg(3, 2), "cat", "image/jpeg", true),
            Arguments.of(
                "progressive JPEG", "cat", PictureTestFiles.createProgressiveJpeg(3, 2), "cat", "image/jpeg", true),
            Arguments.of(
                "JPEG with EXIF", "cat", PictureTestFiles.createJpegWithExif(3, 2), "cat", "image/jpeg", true),
            Arguments.of("VP8 ", "cat", PictureTestFiles.createWebpLossy(3, 2), "cat", "image/webp", true),
            Arguments.of("VP8L", "cat", PictureTestFiles.createWebpLossless(3, 2), "cat", "image/webp", true),
            Arguments.of("VP8X", "cat", PictureTestFiles.createWebpExtended(3, 2), "cat", "image/webp", true),
            Arguments.of("VP8  of cwebp", "cat", PictureTestFiles.getWebpLossy(), "cat", "image/webp", true),
            Arguments.of("VP8L of cwebp", "cat", PictureTestFiles.getWebpLossless(), "cat", "image/webp", true),
            Arguments.of("VP8X of cwebp", "cat", PictureTestFiles.getWebpExtended(), "cat", "image/webp", true));
    }
}
