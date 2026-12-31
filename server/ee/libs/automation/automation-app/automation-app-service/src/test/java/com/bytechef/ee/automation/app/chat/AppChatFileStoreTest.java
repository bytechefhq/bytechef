/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppConversationFileService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.file.storage.TempFileStorage;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatFileStoreTest {

    private static final byte[] CONTENT = {
        1, 2, 3
    };
    private static final Instant NOW = Instant.parse("2026-12-31T10:00:00Z");
    private static final FileEntry RUN_FILE = new FileEntry("a.png", "png", "image/png", "file:///temp/1");
    private static final FileEntry STORED_FILE = new FileEntry("file.png", "file:///app_chat_files/1");

    private final AppConversationFileService appConversationFileService = mock(AppConversationFileService.class);
    private final AppFileStorage appFileStorage = mock(AppFileStorage.class);
    private final PlatformTransactionManager platformTransactionManager = mock(PlatformTransactionManager.class);
    private final TempFileStorage tempFileStorage = mock(TempFileStorage.class);

    private final AppChatFileStore appChatFileStore = new AppChatFileStore(
        appConversationFileService, appFileStorage, platformTransactionManager, tempFileStorage);

    @Test
    void testCopyIsRememberedBeforeTheRunStarts() {
        prepareCopy("file:///temp/1");

        List<FileEntry> runFiles = appChatFileStore.copyForRun(7);

        assertThat(runFiles).containsExactly(RUN_FILE);
        assertThat(runFiles).extracting(FileEntry::getMimeType)
            .containsExactly("image/png");

        verify(appConversationFileService).updateRunFile(1, RUN_FILE);
    }

    @Test
    void testInlineCopyIsNotRemembered() {
        prepareCopy("base64://AQID");

        assertThat(appChatFileStore.copyForRun(7)).hasSize(1);

        verify(appConversationFileService, never()).updateRunFile(eq(1L), any());
    }

    @Test
    void testCopyThatIsNotRememberedIsDeleted() {
        prepareCopy("file:///temp/1");

        doThrow(new IllegalStateException("no database")).when(appConversationFileService)
            .updateRunFile(1, RUN_FILE);

        assertThatThrownBy(() -> appChatFileStore.copyForRun(7)).isInstanceOf(IllegalStateException.class);

        verify(tempFileStorage).deleteFile(RUN_FILE);
    }

    @Test
    void testCopiesOfAnEndedRunAreDeleted() {
        AppConversationFile brokenFile = newFile(1, new FileEntry("b.png", "file:///temp/2"));
        AppConversationFile file = newFile(2, RUN_FILE);

        when(appConversationFileService.getRunFiles(5, 9)).thenReturn(List.of(brokenFile, file));
        doThrow(new IllegalStateException("no storage")).when(tempFileStorage)
            .deleteFile(brokenFile.getRunFile());

        appChatFileStore.deleteRunFiles(5, 9);

        verify(tempFileStorage).deleteFile(RUN_FILE);
        verify(appConversationFileService).updateRunFile(2, null);
        verify(appConversationFileService, never()).updateRunFile(1, null);
        verifyNoInteractions(appFileStorage);
    }

    @Test
    void testFileThatWasSentMeanwhileKeepsItsContent() {
        assertThat(appChatFileStore.deleteUnsentFile(newFile(1, null))).isFalse();

        verifyNoInteractions(appFileStorage);
    }

    @Test
    void testUnsentFileStaysWhenTheStorageFails() {
        when(appConversationFileService.deleteUnsent(1)).thenReturn(true);
        doThrow(new IllegalStateException("no storage")).when(appFileStorage)
            .deleteChatFile(STORED_FILE);

        assertThatThrownBy(() -> appChatFileStore.deleteUnsentFile(newFile(1, null)))
            .isInstanceOf(IllegalStateException.class);

        verify(platformTransactionManager).rollback(any());
        verify(platformTransactionManager, never()).commit(any());
    }

    @Test
    void testSweepDeletesMissedCopiesAndFilesThatWereNotSent() {
        when(appConversationFileService.getFinishedRunFiles(eq(0L), anyInt()))
            .thenReturn(List.of(newFile(1, RUN_FILE)));
        when(appConversationFileService.getUnsentFiles(eq(NOW.minusSeconds(86400)), eq(0L), anyInt()))
            .thenReturn(List.of(newFile(2, null)));
        when(appConversationFileService.deleteUnsent(2)).thenReturn(true);

        appChatFileStore.sweep(NOW);

        verify(tempFileStorage).deleteFile(RUN_FILE);
        verify(appConversationFileService).updateRunFile(1, null);
        verify(appFileStorage).deleteChatFile(STORED_FILE);
    }

    @Test
    void testSweepGoesOnAfterFilesThatStay() {
        when(appConversationFileService.getUnsentFiles(eq(NOW.minusSeconds(86400)), eq(0L), anyInt()))
            .thenReturn(List.of(newFile(1, null)));
        when(appConversationFileService.getUnsentFiles(eq(NOW.minusSeconds(86400)), eq(1L), anyInt()))
            .thenReturn(List.of(newFile(2, null)));
        when(appConversationFileService.deleteUnsent(1)).thenThrow(new IllegalStateException("no database"));
        when(appConversationFileService.deleteUnsent(2)).thenReturn(true);

        appChatFileStore.sweep(NOW);

        verify(appFileStorage).deleteChatFile(STORED_FILE);
    }

    @Test
    void testFileStaysWhileItsCopyCannotBeDeleted() {
        when(appConversationFileService.getConversationFiles(eq(5L), eq(0L), anyInt()))
            .thenReturn(List.of(newFile(1, RUN_FILE)));
        doThrow(new IllegalStateException("no storage")).when(tempFileStorage)
            .deleteFile(RUN_FILE);

        appChatFileStore.deleteConversationFiles(5);

        verify(appConversationFileService, never()).delete(1);
        verifyNoInteractions(appFileStorage);
    }

    @Test
    void testFilesOfAConversationAreDeletedInBatches() {
        when(appConversationFileService.getConversationFiles(eq(5L), eq(0L), anyInt()))
            .thenReturn(List.of(newFile(1, RUN_FILE)));
        when(appConversationFileService.getConversationFiles(eq(5L), eq(1L), anyInt()))
            .thenReturn(List.of(newFile(2, null)));

        appChatFileStore.deleteConversationFiles(5);

        verify(tempFileStorage).deleteFile(RUN_FILE);
        verify(appConversationFileService).delete(1);
        verify(appConversationFileService).delete(2);
    }

    private static AppConversationFile newFile(long id, FileEntry runFile) {
        AppConversationFile file = new AppConversationFile();

        file.setFile(STORED_FILE);
        file.setId(id);
        file.setName("a.png");
        file.setRunFile(runFile);
        file.setType(AppConversationFileType.PNG);

        return file;
    }

    private void prepareCopy(String url) {
        when(appConversationFileService.getMessageFiles(7)).thenReturn(List.of(newFile(1, null)));
        when(appFileStorage.readChatFile(STORED_FILE)).thenReturn(CONTENT);
        when(tempFileStorage.storeFileContent(eq("a.png"), any(InputStream.class)))
            .thenReturn(new FileEntry("a.png", url));
    }
}
