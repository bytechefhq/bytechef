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

package com.bytechef.platform.data.table.file.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.tenant.TenantContext;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class DataTableFileStorageTest {

    private static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);
    private static final String DIRECTORY = "data_table_files";
    private static final String FILENAME = "3f0c1a52.png";

    @TempDir
    private Path tempDirPath;

    @Test
    void testStoreFileKeepsTheGivenNameOnTheFilesystem() {
        DataTableFileStorage dataTableFileStorage = createFilesystemDataTableFileStorage();

        FileEntry fileEntry = dataTableFileStorage.storeFile(FILENAME, CONTENT);

        assertThat(fileEntry.getName()).isEqualTo(FILENAME);
        assertThat(getStoredFilePath(FILENAME)).hasBinaryContent(CONTENT);
    }

    @Test
    void testDeleteFileRemovesOnlyTheNamedFileFromTheFilesystem() {
        DataTableFileStorage dataTableFileStorage = createFilesystemDataTableFileStorage();

        dataTableFileStorage.storeFile(FILENAME, CONTENT);
        dataTableFileStorage.storeFile("other.png", CONTENT);

        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isTrue();

        assertThat(getStoredFilePath(FILENAME)).doesNotExist();
        assertThat(getStoredFilePath("other.png")).hasBinaryContent(CONTENT);
    }

    @Test
    void testDeleteFileOfAMissingFileOnTheFilesystemReportsIt() {
        DataTableFileStorage dataTableFileStorage = createFilesystemDataTableFileStorage();

        dataTableFileStorage.storeFile(FILENAME, CONTENT);

        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isTrue();
        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isFalse();
    }

    @Test
    void testDeleteFileOfAFileThatVanishesMeanwhileDoesNothing() {
        DataTableFileStorage dataTableFileStorage = createFailingDataTableFileStorage(true);

        dataTableFileStorage.storeFile(FILENAME, CONTENT);

        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isTrue();
        assertThat(getStoredFilePath(FILENAME)).doesNotExist();
    }

    @Test
    void testDeleteFileOfAFileThatStaysFails() {
        DataTableFileStorage dataTableFileStorage = createFailingDataTableFileStorage(false);

        dataTableFileStorage.storeFile(FILENAME, CONTENT);

        assertThatThrownBy(() -> dataTableFileStorage.deleteFile(FILENAME))
            .isInstanceOf(FileStorageException.class)
            .hasMessage("Cannot be deleted");
    }

    @Test
    void testStoreFileKeepsTheContentInTheFileEntryWithBase64() {
        Base64FileStorageService base64FileStorageService = new Base64FileStorageService();

        DataTableFileStorage dataTableFileStorage = new DataTableFileStorageImpl(base64FileStorageService);

        FileEntry fileEntry = dataTableFileStorage.storeFile(FILENAME, CONTENT);

        assertThat(fileEntry.getName()).isEqualTo(FILENAME);
        assertThat(base64FileStorageService.readFileToBytes(DIRECTORY, fileEntry)).isEqualTo(CONTENT);
    }

    @Test
    void testDeleteFileDoesNothingWithBase64() {
        DataTableFileStorage dataTableFileStorage = new DataTableFileStorageImpl(new Base64FileStorageService());

        dataTableFileStorage.storeFile(FILENAME, CONTENT);

        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isTrue();
        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isTrue();
    }

    @Test
    void testReadFileReturnsTheStoredContentFromTheFilesystem() {
        assertStoredContentIsReadBack(createFilesystemDataTableFileStorage());
    }

    @Test
    void testReadFileReturnsTheStoredContentWithBase64() {
        assertStoredContentIsReadBack(new DataTableFileStorageImpl(new Base64FileStorageService()));
    }

    private void assertStoredContentIsReadBack(DataTableFileStorage dataTableFileStorage) {
        FileEntry fileEntry = dataTableFileStorage.storeFile(FILENAME, CONTENT);
        FileEntry otherFileEntry = dataTableFileStorage.storeFile("other.png", new byte[] {
            0, -1, 127
        });

        assertThat(dataTableFileStorage.readFile(fileEntry.getName(), fileEntry.getUrl())).isEqualTo(CONTENT);
        assertThat(dataTableFileStorage.readFile(otherFileEntry.getName(), otherFileEntry.getUrl()))
            .containsExactly(0, -1, 127);
    }

    private DataTableFileStorage createFailingDataTableFileStorage(boolean vanishes) {
        return new DataTableFileStorageImpl(new FilesystemFileStorageService(tempDirPath.toString()) {

            @Override
            public void deleteFile(String directory, FileEntry fileEntry) {
                if (vanishes) {
                    super.deleteFile(directory, fileEntry);
                }

                throw new FileStorageException("Cannot be deleted");
            }
        });
    }

    private DataTableFileStorage createFilesystemDataTableFileStorage() {
        return new DataTableFileStorageImpl(new FilesystemFileStorageService(tempDirPath.toString()));
    }

    private Path getStoredFilePath(String filename) {
        return tempDirPath.resolve(Path.of(TenantContext.DEFAULT_TENANT_ID, DIRECTORY, filename));
    }
}
