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

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.DataTableFileLocation;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.data.table.file.util.DataTableFileNames;
import com.bytechef.platform.data.table.file.util.PictureHeaders;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class DataTableFileFacadeImpl implements DataTableFileFacade {

    private static final int CLEANUP_BATCH_SIZE = 100;
    private static final int MAX_MIME_TYPE_LENGTH = 255;

    private static final Logger log = LoggerFactory.getLogger(DataTableFileFacadeImpl.class);

    private final DataTableFileService dataTableFileService;
    private final DataTableFileStorage dataTableFileStorage;
    private final Tika tika;

    @SuppressFBWarnings("EI")
    public DataTableFileFacadeImpl(
        DataTableFileService dataTableFileService, DataTableFileStorage dataTableFileStorage,
        @Qualifier("dataTableFileTika") Tika tika) {

        this.dataTableFileService = dataTableFileService;
        this.dataTableFileStorage = dataTableFileStorage;
        this.tika = tika;
    }

    @Override
    public void checkUpload(DataTableFileUploadRequest dataTableFileUploadRequest) {
        DataTableFileNames.clean(dataTableFileUploadRequest.name());

        dataTableFileService.checkUpload(dataTableFileUploadRequest);
    }

    @Override
    public int cleanUpFiles(Instant uploadedBefore) {
        int removedCount = 0;

        try {
            dataTableFileService.markExpiredUploadsDeleted(uploadedBefore);

            List<DataTableFile> dataTableFiles = dataTableFileService.getDeletedFiles(0, CLEANUP_BATCH_SIZE);

            while (!dataTableFiles.isEmpty()) {
                removedCount += removeDeletedFiles(dataTableFiles);

                if (isInterrupted()) {
                    break;
                }

                DataTableFile lastDataTableFile = dataTableFiles.getLast();

                dataTableFiles = dataTableFileService.getDeletedFiles(lastDataTableFile.getId(), CLEANUP_BATCH_SIZE);
            }
        } catch (RuntimeException runtimeException) {
            if (!endsRemoval(runtimeException)) {
                throw runtimeException;
            }
        }

        return removedCount;
    }

    @Override
    public Optional<DataTableFileContent> fetchFileContent(
        long dataTableId, long environmentId, DataTableFileInfo file) {

        Optional<DataTableFileLocation> dataTableFileLocationOptional = dataTableFileService.fetchFileLocation(
            dataTableId, environmentId, file.id());

        if (dataTableFileLocationOptional.isEmpty()) {
            return Optional.empty();
        }

        DataTableFileLocation dataTableFileLocation = dataTableFileLocationOptional.get();

        byte[] content;

        try {
            content = dataTableFileStorage.readFile(
                dataTableFileLocation.storageName(), dataTableFileLocation.storageUrl());
        } catch (RuntimeException runtimeException) {
            dataTableFileLocationOptional = dataTableFileService.fetchFileLocation(
                dataTableId, environmentId, file.id());

            if (dataTableFileLocationOptional.isEmpty()) {
                return Optional.empty();
            }

            logFailure("File {} could not be read: {}", file.id(), runtimeException);

            throw new DataTableException("The file could not be read", DataTableErrorType.FILE_NOT_READ);
        }

        return Optional.of(new DataTableFileContent(file, content));
    }

    @Override
    public long getMaxFileSizeBytes() {
        return dataTableFileService.getMaxFileSizeBytes();
    }

    @Override
    public void removeFiles(Collection<Long> fileIds) {
        if (isInterrupted()) {
            return;
        }

        try {
            removeDeletedFiles(dataTableFileService.getDeletedFiles(fileIds));
        } catch (RuntimeException runtimeException) {
            if (!endsRemoval(runtimeException)) {
                throw runtimeException;
            }
        }
    }

    @Override
    public DataTableStoredUpload storeUpload(NewDataTableFile newDataTableFile, byte[] content) {
        DataTableFile dataTableFile = dataTableFileService.addWaitingFile(newDataTableFile, content.length);

        storeContent(dataTableFile, content);

        return new DataTableStoredUpload(
            dataTableFile.getUploadId(), dataTableFile.getName(), dataTableFile.getMimeType(),
            dataTableFile.getSizeBytes(), dataTableFile.isPicture());
    }

    @Override
    public DataTableStoredUpload uploadFile(DataTableFileUploadRequest dataTableFileUploadRequest, byte[] content) {
        String name = DataTableFileNames.clean(dataTableFileUploadRequest.name());

        NewDataTableFile newDataTableFile = new NewDataTableFile(
            dataTableFileUploadRequest.dataTableId(), dataTableFileUploadRequest.environmentId(),
            dataTableFileUploadRequest.columnName(), name, detectMimeType(content, name),
            PictureHeaders.isPicture(content), dataTableFileUploadRequest.uploadedBy(),
            dataTableFileUploadRequest.appInstanceId());

        return storeUpload(newDataTableFile, content);
    }

    private String detectMimeType(byte[] content, String name) {
        String mimeType = tika.detect(content, name);

        if (mimeType.length() > MAX_MIME_TYPE_LENGTH) {
            return MimeTypes.OCTET_STREAM;
        }

        return mimeType;
    }

    private void discardUpload(DataTableFile dataTableFile) {
        try {
            dataTableFileService.markFilesDeleted(
                dataTableFile.getDataTableId(), dataTableFile.getEnvironmentId(), List.of(dataTableFile.getId()));
        } catch (RuntimeException runtimeException) {
            logFailure("File {} could not be marked as deleted: {}", dataTableFile.getId(), runtimeException);
        }

        try {
            dataTableFileStorage.deleteFile(dataTableFile.getStorageName());
        } catch (RuntimeException runtimeException) {
            logFailure("File {} could not be removed: {}", dataTableFile.getId(), runtimeException);
        }
    }

    private boolean endsRemoval(RuntimeException runtimeException) {
        if (!isInterrupted() && ExceptionUtils.indexOfType(runtimeException, InterruptedException.class) == -1) {
            return false;
        }

        Thread currentThread = Thread.currentThread();

        currentThread.interrupt();

        return true;
    }

    private boolean isInterrupted() {
        Thread currentThread = Thread.currentThread();

        return currentThread.isInterrupted();
    }

    private static boolean isUploadNotFound(RuntimeException runtimeException) {
        return runtimeException instanceof DataTableException dataTableException &&
            dataTableException.getErrorType() == DataTableErrorType.FILE_UPLOAD_NOT_FOUND;
    }

    private void logFailure(String format, long fileId, RuntimeException runtimeException) {
        String exceptionClassNames = ExceptionUtils.getThrowableList(runtimeException)
            .stream()
            .map(Throwable::getClass)
            .map(Class::getName)
            .collect(Collectors.joining(" <- "));

        log.error(format, fileId, exceptionClassNames);
    }

    private int removeDeletedFiles(List<DataTableFile> dataTableFiles) {
        int removedCount = 0;

        for (DataTableFile dataTableFile : dataTableFiles) {
            if (isInterrupted()) {
                break;
            }

            try {
                if (!dataTableFileStorage.deleteFile(dataTableFile.getStorageName())) {
                    log.warn("File {} had no content in the storage", dataTableFile.getId());
                }

                dataTableFileService.deleteFile(dataTableFile.getId());

                removedCount++;
            } catch (RuntimeException runtimeException) {
                if (endsRemoval(runtimeException)) {
                    break;
                }

                logFailure("File {} could not be removed: {}", dataTableFile.getId(), runtimeException);
            }
        }

        return removedCount;
    }

    private void storeContent(DataTableFile dataTableFile, byte[] content) {
        try {
            FileEntry fileEntry = dataTableFileStorage.storeFile(dataTableFile.getStorageName(), content);

            dataTableFileService.saveStorageUrl(dataTableFile.getId(), fileEntry.getUrl());
        } catch (RuntimeException runtimeException) {
            if (isUploadNotFound(runtimeException)) {
                discardUpload(dataTableFile);

                throw runtimeException;
            }

            logFailure("File {} could not be stored: {}", dataTableFile.getId(), runtimeException);

            discardUpload(dataTableFile);

            throw new DataTableException("The file could not be stored", DataTableErrorType.FILE_NOT_STORED);
        }
    }
}
