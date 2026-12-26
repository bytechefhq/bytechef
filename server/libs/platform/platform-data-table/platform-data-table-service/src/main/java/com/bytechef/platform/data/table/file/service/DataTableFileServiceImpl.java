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

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.domain.DataTableFileLocation;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStorageUsage;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.event.DataTableFilesDeletedEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class DataTableFileServiceImpl implements DataTableFileService {

    private static final int ATTACHED = DataTableFileState.ATTACHED.ordinal();
    private static final long BYTES_PER_MEGABYTE = 1024 * 1024;
    private static final int CHUNK_SIZE = 1000;
    private static final int DELETED = DataTableFileState.DELETED.ordinal();
    private static final int MAX_EVENT_FILE_IDS = 100;
    private static final int MAX_TEXT_LENGTH = 255;
    private static final int MAX_WAITING_FILES = 10;
    private static final int WAITING = DataTableFileState.WAITING.ordinal();

    private static final List<Integer> LIVE_STATES = List.of(WAITING, ATTACHED);

    private final ApplicationEventPublisher applicationEventPublisher;
    private final ApplicationProperties applicationProperties;
    private final DataTableFileColumnRepository dataTableFileColumnRepository;
    private final DataTableFileRepository dataTableFileRepository;
    private final DataTableRepository dataTableRepository;

    @SuppressFBWarnings("EI")
    public DataTableFileServiceImpl(
        ApplicationEventPublisher applicationEventPublisher, ApplicationProperties applicationProperties,
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileRepository dataTableFileRepository,
        DataTableRepository dataTableRepository) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.applicationProperties = applicationProperties;
        this.dataTableFileColumnRepository = dataTableFileColumnRepository;
        this.dataTableFileRepository = dataTableFileRepository;
        this.dataTableRepository = dataTableRepository;
    }

    @Override
    public DataTableFile addWaitingFile(NewDataTableFile newDataTableFile, long sizeBytes) {
        String columnName = normalizeColumnName(newDataTableFile.columnName());
        long dataTableId = newDataTableFile.dataTableId();
        long environmentId = newDataTableFile.environmentId();

        checkName(newDataTableFile.name());
        checkMimeType(newDataTableFile.mimeType());
        checkFileColumn(dataTableId, environmentId, columnName);
        checkSize(sizeBytes);
        markReplacedUploadsDeleted(newDataTableFile.uploadedBy(), newDataTableFile.appInstanceId());
        checkSpace(dataTableId, environmentId, sizeBytes);

        DataTableFile dataTableFile = new DataTableFile();

        dataTableFile.setAppInstanceId(newDataTableFile.appInstanceId());
        dataTableFile.setColumnName(columnName);
        dataTableFile.setDataTableId(dataTableId);
        dataTableFile.setEnvironmentId(environmentId);
        dataTableFile.setMimeType(newDataTableFile.mimeType());
        dataTableFile.setName(newDataTableFile.name());
        dataTableFile.setPicture(newDataTableFile.picture());
        dataTableFile.setSizeBytes(sizeBytes);
        dataTableFile.setState(DataTableFileState.WAITING);
        dataTableFile.setStorageName(String.valueOf(UUID.randomUUID()));
        dataTableFile.setUploadId(String.valueOf(UUID.randomUUID()));
        dataTableFile.setUploadedBy(newDataTableFile.uploadedBy());

        return dataTableFileRepository.save(dataTableFile);
    }

    @Override
    @Transactional(readOnly = true)
    public void checkUpload(DataTableFileUploadRequest dataTableFileUploadRequest) {
        long dataTableId = dataTableFileUploadRequest.dataTableId();
        long environmentId = dataTableFileUploadRequest.environmentId();

        checkFileColumn(dataTableId, environmentId, normalizeColumnName(dataTableFileUploadRequest.columnName()));
        checkUploadsAllowed();

        if (getMaxTotalSizeBytes() > 0) {
            long replacedSizeBytes = getReplacedSizeBytes(
                dataTableId, environmentId, dataTableFileUploadRequest.uploadedBy(),
                dataTableFileUploadRequest.appInstanceId());

            checkSpace(dataTableId, environmentId, 1 - replacedSizeBytes);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long claimUpload(DataTableFileUpload upload, long dataTableId, long environmentId, String columnName) {
        String normalizedColumnName = normalizeColumnName(columnName);

        int attachedCount = dataTableFileRepository.attachByUploadId(
            upload.uploadId(), dataTableId, environmentId, normalizedColumnName, upload.uploadedBy(),
            upload.appInstanceId(), WAITING, ATTACHED);

        if (attachedCount == 0) {
            throw createUploadNotFoundException();
        }

        return dataTableFileRepository.findIdByUploadId(upload.uploadId());
    }

    @Override
    public void deleteFile(long id) {
        dataTableFileRepository.deleteByIdAndState(id, DELETED);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DataTableFileLocation> fetchFileLocation(long dataTableId, long environmentId, long fileId) {
        return dataTableFileRepository.findLocation(fileId, dataTableId, environmentId, ATTACHED);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DataTableFile> getDeletedFiles(Collection<Long> ids) {
        List<DataTableFile> dataTableFiles = new ArrayList<>();

        for (List<Long> chunk : toSortedChunks(ids)) {
            dataTableFiles.addAll(dataTableFileRepository.findAllByIdInAndStateOrderById(chunk, DELETED));
        }

        return dataTableFiles;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DataTableFile> getDeletedFiles(long afterId, int limit) {
        return dataTableFileRepository.findAllByStateAndIdGreaterThanOrderById(DELETED, afterId, Limit.of(limit));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, DataTableFileInfo> getFiles(long dataTableId, long environmentId, Collection<Long> ids) {
        Map<Long, DataTableFileInfo> dataTableFileInfos = new HashMap<>();

        for (List<Long> chunk : toSortedChunks(ids)) {
            List<DataTableFile> dataTableFiles =
                dataTableFileRepository.findAllByDataTableIdAndEnvironmentIdAndIdIn(dataTableId, environmentId, chunk);

            for (DataTableFile dataTableFile : dataTableFiles) {
                dataTableFileInfos.put(
                    dataTableFile.getId(),
                    new DataTableFileInfo(
                        dataTableFile.getId(), dataTableFile.getName(), dataTableFile.getMimeType(),
                        dataTableFile.getSizeBytes(), dataTableFile.isPicture()));
            }
        }

        return dataTableFileInfos;
    }

    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public long getMaxFileSizeBytes() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        return fileProperties.getMaxSizeBytes();
    }

    @Override
    @Transactional(readOnly = true)
    public DataTableStorageUsage getUsage(long workspaceId, long environmentId) {
        long maxTotalSizeBytes = getMaxTotalSizeBytes();
        long usedBytes = getUsedBytes(workspaceId, environmentId);

        boolean unlimited = maxTotalSizeBytes <= 0;
        double percentage = unlimited ? 0.0 : usedBytes * 100.0 / maxTotalSizeBytes;

        return new DataTableStorageUsage(usedBytes, maxTotalSizeBytes, percentage, unlimited);
    }

    @Override
    public void markColumnDeleted(long dataTableId, long environmentId, String columnName) {
        String normalizedColumnName = normalizeColumnName(columnName);

        List<Long> ids = dataTableFileRepository.lockIdsByColumnName(
            dataTableId, environmentId, normalizedColumnName, LIVE_STATES);

        markDeleted(ids);
    }

    @Override
    public void markExpiredUploadsDeleted(Instant createdBefore) {
        List<Long> ids = dataTableFileRepository.lockUnlockedIdsByCreatedDateBefore(createdBefore, WAITING);

        for (List<Long> chunk : toSortedChunks(ids)) {
            dataTableFileRepository.updateStateByState(chunk, WAITING, DELETED);
        }
    }

    @Override
    public void markFilesDeleted(long dataTableId, long environmentId, Collection<Long> ids) {
        List<Long> lockedIds = new ArrayList<>();

        for (List<Long> chunk : toSortedChunks(ids)) {
            lockedIds.addAll(dataTableFileRepository.lockIdsByIds(dataTableId, environmentId, chunk, LIVE_STATES));
        }

        markDeleted(lockedIds);
    }

    @Override
    public void markTableDeleted(long dataTableId, long environmentId) {
        markDeleted(dataTableFileRepository.lockIds(dataTableId, environmentId, LIVE_STATES));
    }

    @Override
    public void renameColumn(long dataTableId, long environmentId, String fromColumnName, String toColumnName) {
        String normalizedFromColumnName = normalizeColumnName(fromColumnName);
        String normalizedToColumnName = normalizeColumnName(toColumnName);

        dataTableFileRepository.updateColumnName(
            dataTableId, environmentId, normalizedFromColumnName, normalizedToColumnName);
    }

    @Override
    public void saveStorageUrl(long id, String storageUrl) {
        int updatedCount = dataTableFileRepository.updateStorageUrl(id, storageUrl, WAITING);

        if (updatedCount == 0) {
            throw createUploadNotFoundException();
        }
    }

    private void checkFileColumn(long dataTableId, long environmentId, String columnName) {
        dataTableFileColumnRepository
            .findByDataTableIdAndEnvironmentIdAndColumnName(dataTableId, environmentId, columnName)
            .orElseThrow(() -> new DataTableException(
                "Column '" + columnName + "' is not a file column", DataTableErrorType.COLUMN_NOT_FOUND));
    }

    private void checkMimeType(String mimeType) {
        if (mimeType.isBlank() || mimeType.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException(
                "The type of the file is missing or longer than " + MAX_TEXT_LENGTH + " characters");
        }
    }

    private void checkName(String name) {
        if (name.isBlank()) {
            throw new DataTableException(
                "The name of the file is missing or not valid", DataTableErrorType.FILE_NAME_INVALID);
        }

        if (name.length() > MAX_TEXT_LENGTH) {
            throw new DataTableException(
                "The name of the file is longer than " + MAX_TEXT_LENGTH + " characters",
                DataTableErrorType.FILE_NAME_INVALID);
        }
    }

    private void checkSize(long sizeBytes) {
        checkUploadsAllowed();

        if (sizeBytes <= 0) {
            throw new DataTableException("The file is empty", DataTableErrorType.FILE_EMPTY);
        }

        long maxSizeBytes = getMaxFileSizeBytes();

        if (sizeBytes > maxSizeBytes) {
            throw new DataTableException(
                "The file is larger than " + formatSize(maxSizeBytes), DataTableErrorType.FILE_TOO_LARGE);
        }
    }

    private void checkSpace(long dataTableId, long environmentId, long addedSizeBytes) {
        long maxTotalSizeBytes = getMaxTotalSizeBytes();

        if (maxTotalSizeBytes > 0 &&
            getUsedBytes(getWorkspaceId(dataTableId), environmentId) + addedSizeBytes > maxTotalSizeBytes) {

            throw new DataTableException("The space for files is used up", DataTableErrorType.FILE_SPACE_EXCEEDED);
        }
    }

    private void checkUploadsAllowed() {
        if (getMaxFileSizeBytes() <= 0) {
            throw new DataTableException("Files cannot be uploaded on this server", DataTableErrorType.FILE_TOO_LARGE);
        }
    }

    private ApplicationProperties.DataTable.File getFileProperties() {
        ApplicationProperties.DataTable dataTableProperties = applicationProperties.getDataTable();

        return dataTableProperties.getFile();
    }

    private long getMaxTotalSizeBytes() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        return fileProperties.getMaxTotalSizeBytes();
    }

    private long getReplacedSizeBytes(
        long dataTableId, long environmentId, long uploadedBy, long appInstanceId) {

        long replacedSizeBytes = 0;

        for (List<Long> chunk : toSortedChunks(getReplacedUploadIds(uploadedBy, appInstanceId))) {
            replacedSizeBytes += dataTableFileRepository.sumSizeBytesByIdsInWorkspaceOf(
                dataTableId, environmentId, chunk, WAITING);
        }

        return replacedSizeBytes;
    }

    private List<Long> getReplacedUploadIds(long uploadedBy, long appInstanceId) {
        List<Long> ids = dataTableFileRepository.findIdsByUploadedByAndAppInstanceId(
            uploadedBy, appInstanceId, WAITING);

        return ids.subList(0, Math.max(0, ids.size() - (MAX_WAITING_FILES - 1)));
    }

    private long getUsedBytes(@Nullable Long workspaceId, long environmentId) {
        if (workspaceId == null) {
            return dataTableFileRepository.sumSizeBytesWithoutWorkspace(environmentId, LIVE_STATES);
        }

        return dataTableFileRepository.sumSizeBytesByWorkspaceId(workspaceId, environmentId, LIVE_STATES);
    }

    private @Nullable Long getWorkspaceId(long dataTableId) {
        DataTable dataTable = dataTableRepository.findById(dataTableId)
            .orElseThrow(() -> new DataTableException(
                "Data table " + dataTableId + " not found", DataTableErrorType.DATA_TABLE_NOT_FOUND));

        return dataTable.getWorkspaceId();
    }

    private void markDeleted(List<Long> ids) {
        if (ids.isEmpty()) {
            return;
        }

        for (List<Long> chunk : toSortedChunks(ids)) {
            dataTableFileRepository.updateState(chunk, DELETED);
        }

        applicationEventPublisher.publishEvent(
            new DataTableFilesDeletedEvent(ids.subList(0, Math.min(ids.size(), MAX_EVENT_FILE_IDS))));
    }

    private void markReplacedUploadsDeleted(long uploadedBy, long appInstanceId) {
        List<Long> lockedIds = new ArrayList<>();

        for (List<Long> chunk : toSortedChunks(getReplacedUploadIds(uploadedBy, appInstanceId))) {
            lockedIds.addAll(dataTableFileRepository.lockUnlockedIdsByIds(chunk, WAITING));
        }

        markDeleted(lockedIds);
    }

    private static DataTableException createUploadNotFoundException() {
        return new DataTableException(
            "The file is no longer there. Please choose it again.", DataTableErrorType.FILE_UPLOAD_NOT_FOUND);
    }

    private static String formatSize(long sizeBytes) {
        if (sizeBytes > 0 && sizeBytes % BYTES_PER_MEGABYTE == 0) {
            return sizeBytes / BYTES_PER_MEGABYTE + " MB";
        }

        return sizeBytes + " bytes";
    }

    private static String normalizeColumnName(String columnName) {
        return columnName.toLowerCase(Locale.ROOT);
    }

    private static List<List<Long>> toSortedChunks(Collection<Long> ids) {
        List<Long> sortedIds = ids.stream()
            .distinct()
            .sorted()
            .toList();

        List<List<Long>> chunks = new ArrayList<>();

        for (int index = 0; index < sortedIds.size(); index += CHUNK_SIZE) {
            chunks.add(sortedIds.subList(index, Math.min(index + CHUNK_SIZE, sortedIds.size())));
        }

        return chunks;
    }
}
