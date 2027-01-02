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

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.data.table.file.event.DataTableFilesDeletedEvent;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * @author Ivica Cardic
 */
@Component
public class DataTableFilesDeletedEventListener {

    private static final long PERMIT_TIMEOUT_SECONDS = 30;

    private static final Logger log = LoggerFactory.getLogger(DataTableFilesDeletedEventListener.class);

    private final DataTableFileFacade dataTableFileFacade;
    private final Semaphore semaphore;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI2"
    })
    public DataTableFilesDeletedEventListener(
        ApplicationProperties applicationProperties, DataTableFileFacade dataTableFileFacade) {

        ApplicationProperties.DataTable dataTableProperties = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File fileProperties = dataTableProperties.getFile();

        int removalConcurrencyLimit = fileProperties.getRemovalConcurrencyLimit();

        if (removalConcurrencyLimit < 1) {
            throw new IllegalArgumentException(
                "bytechef.data-table.file.removal-concurrency-limit must be at least 1, but was " +
                    removalConcurrencyLimit);
        }

        this.dataTableFileFacade = dataTableFileFacade;
        this.semaphore = new Semaphore(removalConcurrencyLimit, true);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("webhookDeliveryExecutor")
    public void onDataTableFilesDeletedEvent(DataTableFilesDeletedEvent dataTableFilesDeletedEvent) {
        if (!acquirePermit()) {
            return;
        }

        try {
            dataTableFileFacade.removeFiles(dataTableFilesDeletedEvent.fileIds());
        } finally {
            semaphore.release();
        }
    }

    private boolean acquirePermit() {
        try {
            if (semaphore.tryAcquire(PERMIT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                return true;
            }

            log.debug("No permit to remove files; the cleanup job removes them");
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        }

        return false;
    }
}
