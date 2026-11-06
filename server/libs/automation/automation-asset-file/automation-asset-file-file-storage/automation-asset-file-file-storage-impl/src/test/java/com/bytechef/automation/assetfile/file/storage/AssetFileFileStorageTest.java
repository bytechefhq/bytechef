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

package com.bytechef.automation.assetfile.file.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class AssetFileFileStorageTest {

    @TempDir
    private Path baseDirPath;

    private AssetFileFileStorage assetFileFileStorage;

    @BeforeEach
    void beforeEach() {
        assetFileFileStorage = new AssetFileFileStorageImpl(new FilesystemFileStorageService(baseDirPath.toString()));
    }

    @Test
    void testStoreFileFromStringRoundTrip() throws IOException {
        FileEntry fileEntry = assetFileFileStorage.storeFile("spec.md", "hello");

        assertRoundTrip(fileEntry, "hello");
    }

    @Test
    void testStoreFileFromInputStreamRoundTrip() throws IOException {
        InputStream data = new ByteArrayInputStream("streamed".getBytes(StandardCharsets.UTF_8));

        FileEntry fileEntry = assetFileFileStorage.storeFile("data.bin", data);

        assertRoundTrip(fileEntry, "streamed");
    }

    @Test
    void testStoreFileGeneratesDistinctFilesForTheSameName() throws IOException {
        FileEntry first = assetFileFileStorage.storeFile("spec.md", "first");
        FileEntry second = assetFileFileStorage.storeFile("spec.md", "second");

        assertThat(first.getUrl()).isNotEqualTo(second.getUrl());
        assertThat(readContent(first)).isEqualTo("first");
        assertThat(readContent(second)).isEqualTo("second");
    }

    private void assertRoundTrip(FileEntry fileEntry, String expectedContent) throws IOException {
        assertThat(readContent(fileEntry)).isEqualTo(expectedContent);
        assertThat(assetFileFileStorage.fileExists(fileEntry)).isTrue();

        List<Path> storedFiles = listStoredFiles();

        assertThat(storedFiles).hasSize(1);

        Path storedFile = storedFiles.getFirst();
        Path relativePath = baseDirPath.relativize(storedFile);

        assertThat(relativePath.getName(relativePath.getNameCount() - 2)).hasToString("asset_files");
        assertThat(Files.readString(storedFile)).isEqualTo(expectedContent);

        assetFileFileStorage.deleteFile(fileEntry);

        assertThat(assetFileFileStorage.fileExists(fileEntry)).isFalse();
        assertThat(listStoredFiles()).isEmpty();
    }

    private List<Path> listStoredFiles() throws IOException {
        try (Stream<Path> paths = Files.walk(baseDirPath)) {
            return paths.filter(Files::isRegularFile)
                .toList();
        }
    }

    private String readContent(FileEntry fileEntry) throws IOException {
        try (InputStream inputStream = assetFileFileStorage.getInputStream(fileEntry)) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
