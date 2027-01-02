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

package com.bytechef.platform.data.table.file.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.file.event.DataTableFilesDeletedEvent;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacadeImpl;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.tika.Tika;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
class DataTableFilesDeletedEventListenerTest {

    private static final List<Long> FILE_IDS = List.of(1L, 2L, 3L, 4L, 5L);

    @Test
    void testAFifthRemovalWaits() throws InterruptedException {
        CountDownLatch releaseLatch = new CountDownLatch(1);
        DataTableFileFacade dataTableFileFacade = createBlockingFacade(releaseLatch);

        DataTableFilesDeletedEventListener dataTableFilesDeletedEventListener = createListener(4, dataTableFileFacade);

        List<Thread> threads = new ArrayList<>();

        try {
            for (int index = 0; index < 4; index++) {
                threads.add(startRemoval(dataTableFilesDeletedEventListener));
            }

            await().untilAsserted(() -> verify(dataTableFileFacade, times(4)).removeFiles(FILE_IDS));

            Thread fifthThread = startRemoval(dataTableFilesDeletedEventListener);

            threads.add(fifthThread);

            await().until(() -> fifthThread.getState() == Thread.State.TIMED_WAITING);

            verify(dataTableFileFacade, times(4)).removeFiles(FILE_IDS);
        } finally {
            releaseLatch.countDown();
        }

        for (Thread thread : threads) {
            thread.join(TimeUnit.SECONDS.toMillis(10));
        }

        verify(dataTableFileFacade, times(5)).removeFiles(FILE_IDS);
    }

    @Test
    void testAnInterruptedWaitLeavesTheFiles() throws InterruptedException {
        CountDownLatch releaseLatch = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean();
        DataTableFileFacade dataTableFileFacade = createBlockingFacade(releaseLatch);

        DataTableFilesDeletedEventListener dataTableFilesDeletedEventListener = createListener(1, dataTableFileFacade);

        try {
            startRemoval(dataTableFilesDeletedEventListener);

            await().untilAsserted(() -> verify(dataTableFileFacade).removeFiles(FILE_IDS));

            Thread waitingThread = new Thread(() -> {
                dataTableFilesDeletedEventListener.onDataTableFilesDeletedEvent(
                    new DataTableFilesDeletedEvent(List.of(6L)));

                Thread currentThread = Thread.currentThread();

                interrupted.set(currentThread.isInterrupted());
            });

            waitingThread.start();

            await().until(() -> waitingThread.getState() == Thread.State.TIMED_WAITING);

            waitingThread.interrupt();
            waitingThread.join(TimeUnit.SECONDS.toMillis(10));
        } finally {
            releaseLatch.countDown();
        }

        assertThat(interrupted).isTrue();

        verify(dataTableFileFacade, never()).removeFiles(List.of(6L));
    }

    @Test
    void testALimitBelowOneIsRefused() {
        DataTableFileFacade dataTableFileFacade = mock(DataTableFileFacade.class);

        assertThatThrownBy(() -> createListener(0, dataTableFileFacade))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("bytechef.data-table.file.removal-concurrency-limit");
    }

    @Test
    void testAnInterruptEndsTheRemoval(CapturedOutput capturedOutput) {
        assertRemovalEnds(
            () -> {
                Thread currentThread = Thread.currentThread();

                currentThread.interrupt();
            }, 2);
        assertThat(capturedOutput).doesNotContain("ERROR");
    }

    @Test
    void testAnErrorWhileInterruptedEndsTheRemoval(CapturedOutput capturedOutput) {
        assertRemovalEnds(
            () -> {
                Thread currentThread = Thread.currentThread();

                currentThread.interrupt();

                throw new IllegalStateException("Aborted");
            }, 1);
        assertThat(capturedOutput).doesNotContain("ERROR");
    }

    @Test
    void testAnErrorCausedByAnInterruptEndsTheRemoval(CapturedOutput capturedOutput) {
        assertRemovalEnds(
            () -> {
                throw new IllegalStateException(new IllegalStateException(new InterruptedException()));
            }, 1);
        assertThat(capturedOutput).doesNotContain("ERROR");
    }

    @Test
    void testAnInterruptEndsTheCleanup(CapturedOutput capturedOutput) {
        DataTableFileService dataTableFileService = mock(DataTableFileService.class);
        DataTableFileStorage dataTableFileStorage = mock(DataTableFileStorage.class);

        when(dataTableFileService.getDeletedFiles(0, 100)).thenReturn(createDataTableFiles());

        doAnswer(invocation -> {
            throw new IllegalStateException(new InterruptedException());
        })
            .when(dataTableFileStorage)
            .deleteFile("storage-2");

        DataTableFileFacade dataTableFileFacade = new DataTableFileFacadeImpl(
            dataTableFileService, dataTableFileStorage, new Tika());

        int removedCount = dataTableFileFacade.cleanUpFiles(Instant.now());

        assertThat(Thread.interrupted()).isTrue();
        assertThat(removedCount).isEqualTo(1);
        assertThat(capturedOutput).doesNotContain("ERROR");

        verify(dataTableFileService, times(1)).getDeletedFiles(anyLong(), anyInt());
        verify(dataTableFileStorage, never()).deleteFile("storage-3");
    }

    private static void assertRemovalEnds(Runnable secondFileRunnable, int removedCount) {
        DataTableFileService dataTableFileService = mock(DataTableFileService.class);
        DataTableFileStorage dataTableFileStorage = mock(DataTableFileStorage.class);

        when(dataTableFileService.getDeletedFiles(anyCollection())).thenReturn(createDataTableFiles());

        doAnswer(invocation -> {
            secondFileRunnable.run();

            return null;
        })
            .when(dataTableFileStorage)
            .deleteFile("storage-2");

        DataTableFilesDeletedEventListener dataTableFilesDeletedEventListener = createListener(
            4, new DataTableFileFacadeImpl(dataTableFileService, dataTableFileStorage, new Tika()));

        dataTableFilesDeletedEventListener.onDataTableFilesDeletedEvent(new DataTableFilesDeletedEvent(FILE_IDS));

        assertThat(Thread.interrupted()).isTrue();

        verify(dataTableFileStorage, times(2)).deleteFile(any());
        verify(dataTableFileStorage).deleteFile("storage-1");
        verify(dataTableFileStorage).deleteFile("storage-2");
        verify(dataTableFileService, times(removedCount)).deleteFile(anyLong());
    }

    private static DataTableFileFacade createBlockingFacade(CountDownLatch releaseLatch) {
        DataTableFileFacade dataTableFileFacade = mock(DataTableFileFacade.class);

        doAnswer(invocation -> {
            assertThat(releaseLatch.await(30, TimeUnit.SECONDS)).isTrue();

            return null;
        })
            .when(dataTableFileFacade)
            .removeFiles(anyCollection());

        return dataTableFileFacade;
    }

    private static List<DataTableFile> createDataTableFiles() {
        List<DataTableFile> dataTableFiles = new ArrayList<>();

        for (Long fileId : FILE_IDS) {
            DataTableFile dataTableFile = new DataTableFile();

            dataTableFile.setId(fileId);
            dataTableFile.setStorageName("storage-" + fileId);

            dataTableFiles.add(dataTableFile);
        }

        return dataTableFiles;
    }

    private static DataTableFilesDeletedEventListener createListener(
        int removalConcurrencyLimit, DataTableFileFacade dataTableFileFacade) {

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.DataTable dataTableProperties = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File fileProperties = dataTableProperties.getFile();

        fileProperties.setRemovalConcurrencyLimit(removalConcurrencyLimit);

        return new DataTableFilesDeletedEventListener(applicationProperties, dataTableFileFacade);
    }

    private static Thread startRemoval(DataTableFilesDeletedEventListener dataTableFilesDeletedEventListener) {
        Thread thread = new Thread(
            () -> dataTableFilesDeletedEventListener.onDataTableFilesDeletedEvent(
                new DataTableFilesDeletedEvent(FILE_IDS)));

        thread.start();

        return thread;
    }
}
