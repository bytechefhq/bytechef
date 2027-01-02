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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorageImpl;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class DataTableFileFacadeTest {

    private static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);

    @TempDir
    private Path tempDirPath;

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
            dataTableFileService, new DataTableFileStorageImpl(filesystemFileStorageService));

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
}
