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

package com.bytechef.platform.data.table.file;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * @author Ivica Cardic
 */
@Import(H2DataSourceConfiguration.class)
class DataTableFileColumnH2IntTest extends AbstractDataTableFileColumnIntTest {

    @Test
    void testFailedRemoveColumnKeepsFiles() {
        assertFilesKeptWhileRowIsLocked(() -> dataTableService.removeColumn(dataTableId, "photo", ENVIRONMENT_ID));
    }

    @Test
    void testFailedDropTableKeepsFiles() {
        assertFilesKeptWhileRowIsLocked(() -> dataTableService.dropTable(dataTableId, ENVIRONMENT_ID));
    }

    private void assertFilesKeptWhileRowIsLocked(Runnable removal) {
        long fileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        transactionTemplate.executeWithoutResult(status -> {
            updateTitles();

            assertThat(CompletableFuture.runAsync(removal)).failsWithin(Duration.ofSeconds(30))
                .withThrowableOfType(ExecutionException.class)
                .withStackTraceContaining("Timeout trying to lock table");
        });

        assertPhotoUnchanged(fileId);
    }
}
