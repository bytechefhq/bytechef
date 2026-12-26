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
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.ResultSetExtractor;

/**
 * @author Ivica Cardic
 */
@Import(PostgreSQLContainerConfiguration.class)
class DataTableFileRowIntTest extends AbstractDataTableFileRowIntTest {

    @Test
    void testFilesSavedInRowsLinkingToEachOther() {
        addOrderColumn();

        long productId = insertRow(productsId, "Plum", null);
        long orderId = insertRow(ordersId, "order", null);
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);
        DataTableFileService waitingDataTableFileService = mock(
            DataTableFileService.class, delegatesTo(dataTableFileService));

        doAnswer(invocation -> {
            long fileId = dataTableFileService.claimUpload(
                invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                invocation.getArgument(3));

            awaitBarrier(cyclicBarrier);

            return fileId;
        }).when(waitingDataTableFileService)
            .claimUpload(any(), anyLong(), anyLong(), anyString());

        DataTableRowService waitingDataTableRowService = createDataTableRowService(
            waitingDataTableFileService, jdbcTemplate);

        Map<String, Object> productValues = Map.of("photo", storeUpload(productsId, "photo"), "order", orderId);
        Map<String, Object> orderValues = Map.of("receipt", storeUpload(ordersId, "receipt"), "product", productId);

        pauseBetweenUpdateAndLinkCheck(productsId);
        pauseBetweenUpdateAndLinkCheck(ordersId);

        CompletableFuture<DataTableRow> productSave = saveInTransaction(
            () -> waitingDataTableRowService.updateRow(productsId, productId, productValues, ENVIRONMENT_ID));
        CompletableFuture<DataTableRow> orderSave = saveInTransaction(
            () -> waitingDataTableRowService.updateRow(ordersId, orderId, orderValues, ENVIRONMENT_ID));

        assertLinked(productSave, "order", orderId);
        assertLinked(orderSave, "product", productId);
    }

    @Test
    void testFilesClearedByUpsertsOfRowsLinkingToEachOther() {
        addOrderColumn();

        long productId = insertRow(productsId, "Plum", "e1");
        long orderId = insertRow(ordersId, "order", "e1");

        attachPhoto(productId);
        attachFile(ordersId, orderId, "receipt", "receipt.pdf", "application/pdf", false);

        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

        DataTableRowService waitingDataTableRowService = createDataTableRowService(
            dataTableFileService,
            new HookedJdbcTemplate(jdbcTemplate.getDataSource(), sql -> {
                if (sql.startsWith("SELECT") && sql.endsWith("UPDATE")) {
                    awaitBarrier(cyclicBarrier);
                }
            }, sql -> {}));

        CompletableFuture<DataTableRow> productSave = saveInTransaction(
            () -> waitingDataTableRowService.upsertRow(
                productsId, "e1", toClearedValues("photo", "order", orderId), ENVIRONMENT_ID)
                .row());
        CompletableFuture<DataTableRow> orderSave = saveInTransaction(
            () -> waitingDataTableRowService.upsertRow(
                ordersId, "e1", toClearedValues("receipt", "product", productId), ENVIRONMENT_ID)
                .row());

        assertLinked(productSave, "order", orderId);
        assertLinked(orderSave, "product", productId);
    }

    @Test
    void testLinkColumnRemovedWhileInsertLooksUpItsLink() {
        assertLinkColumnRemovalWaits(
            dataTableRowService -> dataTableRowService.insertRow(
                ordersId, Map.of("title", "saved", "product", Map.of("externalId", "e1")), ENVIRONMENT_ID));
    }

    @Test
    void testLinkColumnRemovedWhileUpdateLooksUpItsLink() {
        long orderId = insertRow(ordersId, "order", null);

        assertLinkColumnRemovalWaits(
            dataTableRowService -> dataTableRowService.updateRow(
                ordersId, orderId, Map.of("title", "saved", "product", Map.of("externalId", "e1")), ENVIRONMENT_ID));
    }

    @Override
    Integer countBlockedSessions() {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM pg_locks WHERE NOT granted", Integer.class);
    }

    private void addOrderColumn() {
        dataTableService.addColumn(
            productsId,
            new ColumnSpec("order", ColumnType.LINK, new LinkSpec(ordersId, LinkDeleteRule.CLEAR, "title")),
            ENVIRONMENT_ID);
    }

    private void assertLinkColumnRemovalWaits(Function<DataTableRowService, DataTableRow> save) {
        long productId = insertRow(productsId, "Plum", "e1");
        AtomicReference<CompletableFuture<Void>> removalReference = new AtomicReference<>();

        DataTableRowService hookedDataTableRowService = createDataTableRowService(
            dataTableFileService,
            new HookedJdbcTemplate(jdbcTemplate.getDataSource(), sql -> {}, sql -> {
                if (sql.contains("dt_0_" + productsId) && removalReference.get() == null) {
                    removalReference.set(
                        CompletableFuture.runAsync(
                            () -> dataTableService.removeColumn(ordersId, "product", ENVIRONMENT_ID)));

                    await().untilAsserted(() -> assertThat(countBlockedSessions()).isPositive());
                }
            }));

        DataTableRow dataTableRow = transactionTemplate.execute(status -> save.apply(hookedDataTableRowService));

        assertThat(dataTableRow).isNotNull();
        assertThat(dataTableRow.values()).containsEntry("product", productId);
        assertThat(removalReference.get()).succeedsWithin(Duration.ofSeconds(30));

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(ordersId, 10, 0, ENVIRONMENT_ID);

        assertThat(dataTableRows).singleElement()
            .satisfies(
                savedDataTableRow -> assertThat(savedDataTableRow.values()).containsEntry("title", "saved")
                    .doesNotContainKey("product"));
    }

    private static void assertLinked(CompletableFuture<DataTableRow> save, String columnName, long linkedRowId) {
        assertThat(save).succeedsWithin(Duration.ofSeconds(30))
            .satisfies(dataTableRow -> assertThat(dataTableRow.values()).containsEntry(columnName, linkedRowId));
    }

    private static void awaitBarrier(CyclicBarrier cyclicBarrier) {
        try {
            cyclicBarrier.await(30, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void pauseBetweenUpdateAndLinkCheck(long dataTableId) {
        jdbcTemplate.execute(
            "CREATE OR REPLACE FUNCTION pause_update() RETURNS trigger LANGUAGE plpgsql AS " +
                "'BEGIN PERFORM pg_sleep(1); RETURN NULL; END'");
        jdbcTemplate.execute(
            "CREATE TRIGGER \"A_pause\" AFTER UPDATE ON \"dt_0_" + dataTableId +
                "\" FOR EACH ROW EXECUTE FUNCTION pause_update()");
    }

    private CompletableFuture<DataTableRow> saveInTransaction(Supplier<DataTableRow> save) {
        return CompletableFuture.supplyAsync(() -> transactionTemplate.execute(status -> save.get()));
    }

    private static Map<String, Object> toClearedValues(
        String fileColumnName, String linkColumnName, long linkedRowId) {

        Map<String, Object> values = new HashMap<>();

        values.put(fileColumnName, null);
        values.put(linkColumnName, linkedRowId);

        return values;
    }

    private static class HookedJdbcTemplate extends JdbcTemplate {

        private final Consumer<String> afterQuery;
        private final Consumer<String> beforeQuery;

        private HookedJdbcTemplate(
            DataSource dataSource, Consumer<String> beforeQuery, Consumer<String> afterQuery) {

            super(dataSource);

            this.afterQuery = afterQuery;
            this.beforeQuery = beforeQuery;
        }

        @Override
        @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
        public <T> @Nullable T query(
            String sql, @Nullable PreparedStatementSetter preparedStatementSetter,
            ResultSetExtractor<T> resultSetExtractor) {

            beforeQuery.accept(sql);

            T result = super.query(sql, preparedStatementSetter, resultSetExtractor);

            afterQuery.accept(sql);

            return result;
        }
    }
}
