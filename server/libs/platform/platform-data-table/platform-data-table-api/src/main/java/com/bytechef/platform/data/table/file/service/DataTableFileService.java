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

package com.bytechef.platform.data.table.file.service;

import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.domain.DataTableFileLocation;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStorageUsage;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public interface DataTableFileService {

    DataTableFile addWaitingFile(NewDataTableFile newDataTableFile, long sizeBytes);

    void checkUpload(DataTableFileUploadRequest dataTableFileUploadRequest);

    long claimUpload(DataTableFileUpload upload, long dataTableId, long environmentId, String columnName);

    void deleteFile(long id);

    Optional<DataTableFileLocation> fetchFileLocation(long dataTableId, long environmentId, long fileId);

    List<DataTableFile> getDeletedFiles(Collection<Long> ids);

    List<DataTableFile> getDeletedFiles(long afterId, int limit);

    Map<Long, DataTableFileInfo> getFiles(long dataTableId, long environmentId, Collection<Long> ids);

    long getMaxFileSizeBytes();

    DataTableStorageUsage getUsage(long workspaceId, long environmentId);

    void markColumnDeleted(long dataTableId, long environmentId, String columnName);

    void markExpiredUploadsDeleted(Instant createdBefore);

    void markFilesDeleted(long dataTableId, long environmentId, Collection<Long> ids);

    void markTableDeleted(long dataTableId, long environmentId);

    void renameColumn(long dataTableId, long environmentId, String fromColumnName, String toColumnName);

    void saveStorageUrl(long id, String storageUrl);
}
