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

import com.bytechef.config.ApplicationProperties.FileStorage.Provider;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.service.FileStorageService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;

/**
 * @author Ivica Cardic
 */
public class DataTableFileStorageImpl implements DataTableFileStorage {

    private static final String DATA_TABLE_FILES_DIR = "data_table_files";

    private final FileStorageService fileStorageService;

    @SuppressFBWarnings("EI")
    public DataTableFileStorageImpl(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @Override
    public boolean deleteFile(String filename) {
        if (Objects.equals(fileStorageService.getType(), Provider.JDBC.name())) {
            return true;
        }

        if (!fileStorageService.fileExists(DATA_TABLE_FILES_DIR, filename)) {
            return false;
        }

        try {
            FileEntry fileEntry = fileStorageService.getFileEntry(DATA_TABLE_FILES_DIR, filename);

            fileStorageService.deleteFile(DATA_TABLE_FILES_DIR, fileEntry);
        } catch (RuntimeException runtimeException) {
            if (fileStorageService.fileExists(DATA_TABLE_FILES_DIR, filename)) {
                throw runtimeException;
            }
        }

        return true;
    }

    @Override
    public byte[] readFile(String filename, String url) {
        return fileStorageService.readFileToBytes(DATA_TABLE_FILES_DIR, new FileEntry(filename, url));
    }

    @Override
    public FileEntry storeFile(String filename, byte[] content) {
        return fileStorageService.storeFileContent(DATA_TABLE_FILES_DIR, filename, content, false);
    }
}
