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

import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public interface DataTableFileFacade {

    void checkUpload(DataTableFileUploadRequest dataTableFileUploadRequest);

    int cleanUpFiles(Instant uploadedBefore);

    Optional<DataTableFileContent> fetchFileContent(long dataTableId, long environmentId, DataTableFileInfo file);

    long getMaxFileSizeBytes();

    void removeFiles(Collection<Long> fileIds);

    DataTableStoredUpload storeUpload(NewDataTableFile newDataTableFile, byte[] content);

    DataTableStoredUpload uploadFile(DataTableFileUploadRequest dataTableFileUploadRequest, byte[] content);
}
