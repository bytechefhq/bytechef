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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

/**
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
class DataTableFileColumnIntTest extends AbstractDataTableFileColumnIntTest {

    @Autowired
    private DataTableRowService dataTableRowService;

    @MockitoSpyBean
    private DataTableFileService spiedDataTableFileService;

    @Test
    void testUploadStoredDuringRemoveColumnIsDeleted() {
        AtomicReference<CompletableFuture<Long>> saveReference = new AtomicReference<>();

        doAnswer(invocation -> markWhileRowIsSaved(invocation, saveReference))
            .when(spiedDataTableFileService)
            .markColumnDeleted(anyLong(), anyLong(), anyString());

        dataTableService.removeColumn(dataTableId, "photo", ENVIRONMENT_ID);

        assertSaveFailed(saveReference.get(), "The file is no longer there. Please choose it again.");
    }

    @Test
    void testUploadStoredDuringDropTableIsDeleted() {
        AtomicReference<CompletableFuture<Long>> saveReference = new AtomicReference<>();

        doAnswer(invocation -> markWhileRowIsSaved(invocation, saveReference))
            .when(spiedDataTableFileService)
            .markTableDeleted(anyLong(), anyLong());

        dataTableService.dropTable(dataTableId, ENVIRONMENT_ID);

        assertSaveFailed(saveReference.get(), "does not exist");
    }

    @Test
    void testRolledBackRemoveColumnChangesNothing() {
        assertUnchangedAfterRollback(() -> dataTableService.removeColumn(dataTableId, "photo", ENVIRONMENT_ID));
    }

    @Test
    void testRolledBackDropTableChangesNothing() {
        assertUnchangedAfterRollback(() -> dataTableService.dropTable(dataTableId, ENVIRONMENT_ID));
    }

    @Test
    void testRolledBackRenameColumnChangesNothing() {
        assertUnchangedAfterRollback(
            () -> dataTableService.renameColumn(dataTableId, "photo", "picture", ENVIRONMENT_ID));
    }

    @Test
    void testFileIndexOfCopiedTableIsNoKeyOfItsRows() {
        long copyDataTableId = dataTableService.duplicateTable(dataTableId, "products_copy", ENVIRONMENT_ID);

        List<Boolean> partialIndexes = jdbcTemplate.queryForList(
            "SELECT pg_index.indpred IS NOT NULL FROM pg_index "
                + "JOIN pg_class ON pg_class.oid = pg_index.indexrelid "
                + "JOIN pg_class table_class ON table_class.oid = pg_index.indrelid "
                + "WHERE pg_index.indisunique AND pg_class.relname LIKE 'uk_dt_file_%' AND table_class.relname = ?",
            Boolean.class, "dt_0_" + copyDataTableId);

        assertThat(partialIndexes).containsExactly(true);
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

    @Test
    void testColumnRenamedWhileRowIsInsertedWaits() {
        DataTableFileUpload dataTableFileUpload = toUpload(storeUpload(dataTableId, ENVIRONMENT_ID, "photo"));
        AtomicReference<CompletableFuture<Void>> renameReference = new AtomicReference<>();
        DataTableFileService targetDataTableFileService = AopTestUtils.getTargetObject(spiedDataTableFileService);

        doAnswer(invocation -> {
            Object fileId = invocation.callRealMethod();

            renameReference.set(
                runUntilItWaits(
                    () -> dataTableService.renameColumn(dataTableId, "photo", "picture", ENVIRONMENT_ID)));

            return fileId;
        }).when(targetDataTableFileService)
            .claimUpload(any(), anyLong(), anyLong(), anyString());

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            dataTableId, Map.of("title", "row", "photo", dataTableFileUpload), ENVIRONMENT_ID);

        assertThat(renameReference.get()).succeedsWithin(Duration.ofSeconds(30));

        DataTableRow renamedDataTableRow = dataTableRowService.getRow(
            dataTableId, dataTableRow.id(), ENVIRONMENT_ID);

        assertThat(renamedDataTableRow).isNotNull();

        Map<String, Object> values = dataTableRow.values();
        Map<String, Object> renamedValues = renamedDataTableRow.values();

        Object fileValue = renamedValues.get("picture");

        assertThat(fileValue).isInstanceOf(Map.class)
            .isEqualTo(values.get("photo"));
        assertAttached((long) ((Map<?, ?>) fileValue).get("id"), "picture");
    }

    @Test
    void testColumnRemovedWhileRowIsDeletedWaits() {
        storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(dataTableId, 10, 0, ENVIRONMENT_ID);

        DataTableRow dataTableRow = dataTableRows.getFirst();
        AtomicReference<CompletableFuture<Void>> removalReference = new AtomicReference<>();

        doAnswer(invocation -> {
            removalReference.set(
                runUntilItWaits(() -> dataTableService.removeColumn(dataTableId, "photo", ENVIRONMENT_ID)));

            return invocation.callRealMethod();
        }).when(spiedDataTableFileService)
            .markFilesDeleted(anyLong(), anyLong(), anyCollection());

        assertThat(dataTableRowService.deleteRow(dataTableId, dataTableRow.id(), ENVIRONMENT_ID)).isTrue();

        assertThat(removalReference.get()).succeedsWithin(Duration.ofSeconds(30));
        assertThat(countRows(dataTableId, ENVIRONMENT_ID)).isZero();

        await().untilAsserted(this::assertNothingLeft);
    }

    private void assertSaveFailed(CompletableFuture<Long> saveCompletableFuture, String message) {
        assertThat(saveCompletableFuture).failsWithin(Duration.ofSeconds(30))
            .withThrowableOfType(ExecutionException.class)
            .withStackTraceContaining(message);

        assertNoAttachedFile();

        await().untilAsserted(this::assertNothingLeft);
    }

    private void assertUnchangedAfterRollback(Runnable change) {
        long fileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");
        DataTableStoredUpload dataTableStoredUpload = storeUpload(dataTableId, ENVIRONMENT_ID, "photo");

        transactionTemplate.executeWithoutResult(status -> {
            change.run();

            status.setRollbackOnly();
        });

        assertPhotoUnchanged(fileId);

        claimUploadAndInsertRow(dataTableStoredUpload, dataTableId, ENVIRONMENT_ID, "photo");
    }

    private Integer countWaitingLocks() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pg_locks WHERE NOT granted", Integer.class);
    }

    private Object markWhileRowIsSaved(
        InvocationOnMock invocation, AtomicReference<CompletableFuture<Long>> saveReference) throws Throwable {

        CompletableFuture<Long> saveCompletableFuture = CompletableFuture.supplyAsync(
            () -> storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo"));

        saveReference.set(saveCompletableFuture);

        await().untilAsserted(() -> assertThat(countWaitingLocks()).isPositive());

        assertThat(saveCompletableFuture).isNotDone();

        return invocation.callRealMethod();
    }

    private CompletableFuture<Void> runUntilItWaits(Runnable runnable) {
        CompletableFuture<Void> completableFuture = CompletableFuture.runAsync(runnable);

        await().untilAsserted(() -> assertThat(countWaitingLocks()).isPositive());

        assertThat(completableFuture).isNotDone();

        return completableFuture;
    }
}
