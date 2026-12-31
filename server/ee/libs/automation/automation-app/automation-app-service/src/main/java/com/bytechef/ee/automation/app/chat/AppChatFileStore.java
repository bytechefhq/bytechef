/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppConversationFileService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.file.storage.TempFileStorage;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatFileStore {

    private static final Logger log = LoggerFactory.getLogger(AppChatFileStore.class);

    private static final int BATCH_SIZE = 10;
    private static final String INLINE_URL_PREFIX = "base64:";
    private static final int SWEEP_BATCH_SIZE = 100;
    private static final Duration UNSENT_TIME_LIMIT = Duration.ofDays(1);

    private final AppConversationFileService appConversationFileService;
    private final AppFileStorage appFileStorage;
    private final TempFileStorage tempFileStorage;
    private final TransactionTemplate transactionTemplate;

    @SuppressFBWarnings("EI")
    public AppChatFileStore(
        AppConversationFileService appConversationFileService, AppFileStorage appFileStorage,
        PlatformTransactionManager platformTransactionManager,
        @Qualifier("tempFileStorage") TempFileStorage tempFileStorage) {

        this.appConversationFileService = appConversationFileService;
        this.appFileStorage = appFileStorage;
        this.tempFileStorage = tempFileStorage;
        this.transactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    public List<FileEntry> copyForRun(long questionId) {
        List<FileEntry> runFiles = new ArrayList<>();

        for (AppConversationFile file : appConversationFileService.getMessageFiles(questionId)) {
            runFiles.add(copyForRun(file));
        }

        return runFiles;
    }

    public void deleteConversationFiles(long conversationId) {
        long afterId = 0;

        while (true) {
            List<AppConversationFile> files = appConversationFileService.getConversationFiles(
                conversationId, afterId, BATCH_SIZE);

            if (files.isEmpty()) {
                return;
            }

            for (AppConversationFile file : files) {
                if (deleteRunFile(file)) {
                    deleteSentFile(file);
                }

                afterId = file.getId();
            }
        }
    }

    public void deleteRunFiles(long conversationId, long answerId) {
        try {
            for (AppConversationFile file : appConversationFileService.getRunFiles(conversationId, answerId)) {
                deleteRunFile(file);
            }
        } catch (RuntimeException runtimeException) {
            log.warn("Could not read the file copies of answer {}, the sweep deletes them", answerId, runtimeException);
        }
    }

    public boolean deleteUnsentFile(AppConversationFile file) {
        return Boolean.TRUE.equals(
            transactionTemplate.execute(transactionStatus -> {
                if (!appConversationFileService.deleteUnsent(file.getId())) {
                    return false;
                }

                appFileStorage.deleteChatFile(file.getFile());

                return true;
            }));
    }

    public void sweep(Instant now) {
        sweepFiles(
            afterId -> appConversationFileService.getFinishedRunFiles(afterId, SWEEP_BATCH_SIZE), this::deleteRunFile);

        Instant createdBefore = now.minus(UNSENT_TIME_LIMIT);

        sweepFiles(
            afterId -> appConversationFileService.getUnsentFiles(createdBefore, afterId, SWEEP_BATCH_SIZE),
            this::sweepUnsentFile);
    }

    private FileEntry copyForRun(AppConversationFile file) {
        AppConversationFileType type = file.getType();

        FileEntry storedFile = tempFileStorage.storeFileContent(
            file.getName(), new ByteArrayInputStream(appFileStorage.readChatFile(file.getFile())));

        FileEntry runFile = new FileEntry(
            file.getName(), type.getExtension(), type.getMimeType(), storedFile.getUrl());

        String url = runFile.getUrl();

        if (url.startsWith(INLINE_URL_PREFIX)) {
            return runFile;
        }

        try {
            appConversationFileService.updateRunFile(file.getId(), runFile);
        } catch (RuntimeException runtimeException) {
            tempFileStorage.deleteFile(runFile);

            throw runtimeException;
        }

        return runFile;
    }

    private boolean deleteRunFile(AppConversationFile file) {
        FileEntry runFile = file.getRunFile();

        if (runFile == null) {
            return true;
        }

        try {
            tempFileStorage.deleteFile(runFile);

            appConversationFileService.updateRunFile(file.getId(), null);

            return true;
        } catch (RuntimeException runtimeException) {
            log.warn("Could not delete the copy of file {}, it is tried again", file.getId(), runtimeException);

            return false;
        }
    }

    private void deleteSentFile(AppConversationFile file) {
        try {
            transactionTemplate.executeWithoutResult(transactionStatus -> {
                appConversationFileService.delete(file.getId());

                appFileStorage.deleteChatFile(file.getFile());
            });
        } catch (RuntimeException runtimeException) {
            log.warn("Could not delete file {}, the sweep tries it again", file.getId(), runtimeException);
        }
    }

    private static void sweepFiles(
        LongFunction<List<AppConversationFile>> filesFunction, Consumer<AppConversationFile> fileConsumer) {

        List<AppConversationFile> files = filesFunction.apply(0);

        while (!files.isEmpty()) {
            files.forEach(fileConsumer);

            AppConversationFile lastFile = files.getLast();

            files = filesFunction.apply(lastFile.getId());
        }
    }

    private void sweepUnsentFile(AppConversationFile file) {
        if (!deleteRunFile(file)) {
            return;
        }

        try {
            deleteUnsentFile(file);
        } catch (RuntimeException runtimeException) {
            log.warn("Could not delete the unsent file {}, it is tried again", file.getId(), runtimeException);
        }
    }
}
