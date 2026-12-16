/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.file.storage.domain.FileEntry;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppSourceFilesTest {

    private static final long APP_ID = 5L;

    private final AppFileStorage appFileStorage = mock(AppFileStorage.class);
    private final ByteChefAppSourceFiles byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
    private final FileEntry sourceFile = new FileEntry("app.jsx", "base64:///app_sources/app.jsx");

    @BeforeEach
    void beforeEach() {
        when(appFileStorage.storeSource(any())).thenReturn(sourceFile);

        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void afterEach() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    void testStoredFileIsDeletedWhenTheTransactionRollsBack() {
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(appFileStorage).deleteSource(sourceFile);
    }

    @Test
    void testStoredFileIsKeptWhenTheTransactionCommitsOrItsOutcomeIsUnknown() {
        complete(TransactionSynchronization.STATUS_COMMITTED);
        complete(TransactionSynchronization.STATUS_UNKNOWN);

        verify(appFileStorage, never()).deleteSource(any());
    }

    private void complete(int status) {
        ByteChefAppSourceContent content = ByteChefAppSourceContent.read(
            new ByteArrayInputStream("source".getBytes(StandardCharsets.UTF_8)));

        assertThat(byteChefAppSourceFiles.store(APP_ID, content)).isSameAs(sourceFile);

        List<TransactionSynchronization> transactionSynchronizations =
            TransactionSynchronizationManager.getSynchronizations();

        transactionSynchronizations.forEach(
            transactionSynchronization -> transactionSynchronization.afterCompletion(status));
    }
}
