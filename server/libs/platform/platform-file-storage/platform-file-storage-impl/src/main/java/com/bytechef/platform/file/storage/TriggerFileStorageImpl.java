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

import com.bytechef.commons.util.CompressionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.ValueTagUtils;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.service.FileStorageService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * @author Ivica Cardic
 */
public class TriggerFileStorageImpl implements TriggerFileStorage {

    private static final String TRIGGER_EXECUTION_FILES_DIR = "outputs/workflow_trigger_executions";

    private final FileStorageService fileStorageService;

    @SuppressFBWarnings("EI")
    public TriggerFileStorageImpl(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @Override
    public void deleteTriggerExecutionOutput(FileEntry fileEntry) {
        fileStorageService.deleteFile(TRIGGER_EXECUTION_FILES_DIR, fileEntry);
    }

    @Override
    public Object readTriggerExecutionOutput(FileEntry fileEntry) {
        Object value = JsonUtils.read(
            CompressionUtils.decompressToString(
                fileStorageService.readFileToBytes(TRIGGER_EXECUTION_FILES_DIR, fileEntry)),
            Object.class);

        return ValueTagUtils.untag(value);
    }

    @Override
    public FileEntry storeTriggerExecutionOutput(long triggerExecutionId, Object output) {
        return fileStorageService.storeFileContent(
            TRIGGER_EXECUTION_FILES_DIR, triggerExecutionId + ".json",
            CompressionUtils.compress(JsonUtils.write(ValueTagUtils.tag(output))));
    }
}
