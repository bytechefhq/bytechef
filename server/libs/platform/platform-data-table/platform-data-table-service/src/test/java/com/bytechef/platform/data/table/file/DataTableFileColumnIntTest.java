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
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.context.annotation.Import;

/**
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
class DataTableFileColumnIntTest extends AbstractDataTableFileColumnIntTest {

    @Test
    void testUploadStoredDuringRemoveColumnIsDeleted() {
        AtomicBoolean stored = new AtomicBoolean();

        doAnswer(invocation -> storeFileAfterFirstCall(invocation, stored))
            .when(dataTableFileService)
            .markColumnDeleted(anyLong(), anyLong(), anyString());

        dataTableService.removeColumn(dataTableId, "photo", ENVIRONMENT_ID);

        assertThat(stored).isTrue();
        assertNoAttachedFile();

        await().untilAsserted(this::assertNothingLeft);
    }

    @Test
    void testUploadStoredDuringDropTableIsDeleted() {
        AtomicBoolean stored = new AtomicBoolean();

        doAnswer(invocation -> storeFileAfterFirstCall(invocation, stored))
            .when(dataTableFileService)
            .markTableDeleted(anyLong(), anyLong());

        dataTableService.dropTable(dataTableId, ENVIRONMENT_ID);

        assertThat(stored).isTrue();
        assertNoAttachedFile();

        await().untilAsserted(this::assertNothingLeft);
    }

    @Test
    void testRowSavedWhileColumnIsRemovedWaits() {
        DataTableStoredUpload dataTableStoredUpload = storeUpload(dataTableId, ENVIRONMENT_ID, "photo");
        AtomicReference<CompletableFuture<Void>> removalReference = new AtomicReference<>();

        transactionTemplate.executeWithoutResult(status -> {
            claimUploadAndInsertRow(dataTableStoredUpload, dataTableId, ENVIRONMENT_ID, "photo");

            CompletableFuture<Void> removalCompletableFuture = CompletableFuture.runAsync(
                () -> dataTableService.removeColumn(dataTableId, "photo", ENVIRONMENT_ID));

            removalReference.set(removalCompletableFuture);

            await().untilAsserted(() -> assertThat(countWaitingLocks()).isPositive());

            assertThat(removalCompletableFuture).isNotDone();
        });

        assertThat(removalReference.get()).succeedsWithin(Duration.ofSeconds(30));
        assertThat(countRows(dataTableId, ENVIRONMENT_ID)).isEqualTo(1);
        assertNoAttachedFile();

        await().untilAsserted(this::assertNothingLeft);
    }

    private Integer countWaitingLocks() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pg_locks WHERE NOT granted", Integer.class);
    }

    private Object storeFileAfterFirstCall(InvocationOnMock invocation, AtomicBoolean stored) throws Throwable {
        Object result = invocation.callRealMethod();

        if (stored.compareAndSet(false, true)) {
            CompletableFuture<Long> fileCompletableFuture = CompletableFuture.supplyAsync(
                () -> storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo"));

            assertThat(fileCompletableFuture).succeedsWithin(Duration.ofSeconds(30));
        }

        return result;
    }
}
