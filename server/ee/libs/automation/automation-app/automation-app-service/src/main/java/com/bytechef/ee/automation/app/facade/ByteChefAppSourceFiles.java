/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import java.io.ByteArrayInputStream;
import java.io.UncheckedIOException;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppSourceFiles {

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppSourceFiles.class);

    private final AppFileStorage appFileStorage;

    ByteChefAppSourceFiles(AppFileStorage appFileStorage) {
        this.appFileStorage = appFileStorage;
    }

    void deleteAfterCommit(long appId, List<FileEntry> sourceFiles) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            delete(appId, sourceFiles);

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                delete(appId, sourceFiles);
            }
        });
    }

    ByteChefAppSourceContent read(
        long appId, FileEntry sourceFile, @Nullable String sourceHash, String description) {

        ByteChefAppSourceContent content = read(appId, sourceFile, description);

        if (sourceHash == null || !content.hasSha256(sourceHash)) {
            log.warn("A stored source of app {} does not match its hash", appId);

            throw new ConflictException(
                "%s does not match its hash".formatted(description), AppErrorType.SOURCE_CHANGED);
        }

        return content;
    }

    FileEntry store(long appId, ByteChefAppSourceContent content) {
        FileEntry sourceFile = appFileStorage.storeSource(content.getBytes());

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    delete(appId, List.of(sourceFile));
                } else if (status == STATUS_UNKNOWN) {
                    log.warn(
                        "A source file of app {} is kept because it is unknown whether its version was stored", appId);
                }
            }
        });

        return sourceFile;
    }

    private ByteChefAppSourceContent read(long appId, FileEntry sourceFile, String description) {
        try {
            return ByteChefAppSourceContent.read(new ByteArrayInputStream(appFileStorage.readSource(sourceFile)));
        } catch (FileStorageException | UncheckedIOException exception) {
            Class<?> exceptionClass = exception.getClass();

            log.warn("A stored source of app {} cannot be read ({})", appId, exceptionClass.getName());

            throw new ConfigurationException(
                "%s cannot be read".formatted(description), AppErrorType.SOURCE_FILE_NOT_FOUND);
        }
    }

    private void delete(long appId, List<FileEntry> sourceFiles) {
        for (FileEntry sourceFile : sourceFiles) {
            try {
                appFileStorage.deleteSource(sourceFile);
            } catch (RuntimeException runtimeException) {
                Class<?> exceptionClass = runtimeException.getClass();

                log.warn("A source file of app {} could not be deleted ({})", appId, exceptionClass.getName());
            }
        }
    }
}
