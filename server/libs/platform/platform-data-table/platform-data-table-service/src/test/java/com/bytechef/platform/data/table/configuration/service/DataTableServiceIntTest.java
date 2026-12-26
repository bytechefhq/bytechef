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

package com.bytechef.platform.data.table.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.list;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import javax.sql.DataSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
class DataTableServiceIntTest {

    private static final long DEV_ENVIRONMENT_ID = 0;
    private static final long STAGE_ENVIRONMENT_ID = 1;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private DataTableFileColumnRepository dataTableFileColumnRepository;

    @Autowired
    private DataTableFileService dataTableFileService;

    @Autowired
    private DataTableLinkColumnRepository dataTableLinkColumnRepository;

    @Autowired
    private DataTableRepository dataTableRepository;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);
    }

    @Test
    void testTwoWorkspacesCanOwnTheSameName() {
        long firstId = dataTableService.createTable(
            1L, "orders", null, List.of(new ColumnSpec("title", ColumnType.STRING)), DEV_ENVIRONMENT_ID);
        long secondId = dataTableService.createTable(
            2L, "orders", null, List.of(new ColumnSpec("title", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(firstId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);
        dataTableRowService.insertRow(secondId, Map.of("title", "second"), DEV_ENVIRONMENT_ID);

        assertThat(firstId).isNotEqualTo(secondId);
        assertThat(dataTableService.fetchDataTable(1L, "orders")).map(DataTable::getId)
            .contains(firstId);
        assertThat(dataTableService.fetchDataTable(2L, "orders")).map(DataTable::getId)
            .contains(secondId);
        assertThat(dataTableRowService.listRows(secondId, 10, 0, DEV_ENVIRONMENT_ID))
            .extracting(dataTableRow -> dataTableRow.values()
                .get("title"))
            .containsExactly("second");
    }

    @Test
    void testCreatingTheSameNameTwiceInOneEnvironmentIsRejected() {
        createTable("orders", null, DEV_ENVIRONMENT_ID);

        DataTableException dataTableException = assertThrowsExactly(
            DataTableException.class, () -> createTable("orders", null, DEV_ENVIRONMENT_ID));

        assertEquals(DataTableErrorType.DATA_TABLE_ALREADY_EXISTS, dataTableException.getErrorType());
        assertEquals("Data table 'orders' already exists in this environment", dataTableException.getMessage());
    }

    @Test
    void testRenamingOntoAnExistingNameInTheWorkspaceIsRejected() {
        createTable("orders", null, DEV_ENVIRONMENT_ID);

        long invoicesId = createTable("invoices", null, DEV_ENVIRONMENT_ID);

        assertThatThrownBy(() -> dataTableService.renameTable(invoicesId, "orders"))
            .isInstanceOf(DataTableException.class)
            .hasMessage("Data table 'orders' already exists in this workspace");
    }

    @Test
    void testDuplicateLandsInTheSourceWorkspaceAndRejectsAnExistingName() {
        long ordersId = createTable("orders", null, DEV_ENVIRONMENT_ID);

        long copyId = dataTableService.duplicateTable(ordersId, "orders_copy", DEV_ENVIRONMENT_ID);

        assertEquals(WORKSPACE_ID, dataTableService.getDataTable(copyId)
            .getWorkspaceId());
        assertThatThrownBy(() -> dataTableService.duplicateTable(ordersId, "orders_copy", DEV_ENVIRONMENT_ID))
            .isInstanceOf(DataTableException.class)
            .hasMessage("Data table 'orders_copy' already exists in this workspace");
    }

    @Test
    void testRenameKeepsEveryEnvironmentReachable() {
        long ordersId = createTable("orders", null, DEV_ENVIRONMENT_ID);

        createTable("orders", null, STAGE_ENVIRONMENT_ID);

        dataTableRowService.insertRow(ordersId, Map.of("title", "staged"), STAGE_ENVIRONMENT_ID);

        dataTableService.renameTable(ordersId, "purchases");

        assertThat(dataTableService.fetchDataTable(WORKSPACE_ID, "purchases")).map(DataTable::getId)
            .contains(ordersId);
        assertThat(dataTableService.fetchDataTable(WORKSPACE_ID, "orders")).isEmpty();
        assertThat(dataTableRowService.listRows(ordersId, 10, 0, STAGE_ENVIRONMENT_ID)).hasSize(1);
    }

    @Test
    void testCreateTableRegistersTheTable() {
        long registeredId = createTable("registered", "a description", DEV_ENVIRONMENT_ID);

        assertEquals("registered", dataTableService.getDataTable(registeredId)
            .getName());
        assertTrue(
            listedIn(DEV_ENVIRONMENT_ID, registeredId),
            "A created table must be visible to listTables, which skips tables without a physical table");
        assertFalse(listedIn(STAGE_ENVIRONMENT_ID, registeredId));
    }

    @Test
    void testTheSameNameInASecondEnvironmentReusesTheRegistryRow() {
        long devId = createTable("shared", "a description", DEV_ENVIRONMENT_ID);
        long stageId = createTable("shared", "a description", STAGE_ENVIRONMENT_ID);

        assertEquals(devId, stageId);
        assertTrue(listedIn(DEV_ENVIRONMENT_ID, devId));
        assertTrue(listedIn(STAGE_ENVIRONMENT_ID, devId));
        assertEquals(1, dataTableService.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID)
            .size());
    }

    @Test
    void testCreateTableRegistersAMixedCaseNameUnderItsLowercasedForm() {
        long registeredId = createTable("Registered", "a description", DEV_ENVIRONMENT_ID);

        assertEquals("registered", dataTableService.getDataTable(registeredId)
            .getName());
        assertThat(dataTableService.fetchDataTable(WORKSPACE_ID, "Registered")).map(DataTable::getId)
            .contains(registeredId);
        assertThat(dataTableService.fetchDataTable(WORKSPACE_ID, "registered")).map(DataTable::getId)
            .contains(registeredId);
    }

    @Test
    void testInvalidNamesAreRejected() {
        for (String name : List.of("", "dt_orders", "has space", "1orders")) {
            DataTableException dataTableException = assertThrowsExactly(
                DataTableException.class, () -> createTable(name, null, DEV_ENVIRONMENT_ID));

            assertEquals(DataTableErrorType.DATA_TABLE_NAME_INVALID, dataTableException.getErrorType());
        }
    }

    @Test
    void testATableWithoutAWorkspaceIsFoundOnlyWithoutAWorkspace() {
        long unscopedId = dataTableService.createTable(
            null, "unscoped", null, List.of(new ColumnSpec("title", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        assertThat(dataTableService.fetchDataTable(null, "unscoped")).map(DataTable::getId)
            .contains(unscopedId);
        assertThat(dataTableService.fetchDataTable(WORKSPACE_ID, "unscoped")).isEmpty();
        assertEquals(
            unscopedId,
            dataTableService.createTable(
                null, "unscoped", null, List.of(new ColumnSpec("title", ColumnType.STRING)), STAGE_ENVIRONMENT_ID));
    }

    @Test
    void testDuplicateTableRegistersTheCopy() {
        long originalId = createTable("original", null, DEV_ENVIRONMENT_ID);

        long copyId = dataTableService.duplicateTable(originalId, "copy", DEV_ENVIRONMENT_ID);

        assertEquals("copy", dataTableService.getDataTable(copyId)
            .getName());

        dataTableRowService.insertRow(copyId, Map.of("title", "a"), DEV_ENVIRONMENT_ID);

        assertEquals(1, dataTableRowService.listRows(copyId, 100, 0, DEV_ENVIRONMENT_ID)
            .size());
    }

    @Test
    void testDuplicateTableCopiesTheExternalIds() {
        long originalId = createTable("original", null, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(originalId, Map.of("title", "a"), "ORD-1", DEV_ENVIRONMENT_ID);

        long copyId = dataTableService.duplicateTable(originalId, "copy", DEV_ENVIRONMENT_ID);

        Optional<DataTableRow> dataTableRowOptional = dataTableRowService.fetchRowByExternalId(
            copyId, "ORD-1", DEV_ENVIRONMENT_ID);

        assertTrue(dataTableRowOptional.isPresent());
        assertEquals(Map.of("title", "a"), dataTableRowOptional.get()
            .values());
    }

    @Test
    void testDropTableShouldDeleteMetadataWhenNoPhysicalTablesRemain() {
        long droppedId = createTable("dropped", null, DEV_ENVIRONMENT_ID);

        assertTrue(dataTableService.dropTable(droppedId, DEV_ENVIRONMENT_ID));
        assertFalse(physicalTableExists("dt_0_" + droppedId));
        assertFalse(
            dataTableRepository.existsById(droppedId),
            "The registry row must go once the last physical table is dropped");
        assertFalse(dataTableService.dropTable(droppedId, DEV_ENVIRONMENT_ID));
    }

    @Test
    void testDropTableShouldPreserveMetadataWhenPhysicalTablesExistInOtherEnvironments() {
        long droppedId = createTable("dropped", null, DEV_ENVIRONMENT_ID);

        createTable("dropped", null, STAGE_ENVIRONMENT_ID);

        dataTableService.dropTable(droppedId, DEV_ENVIRONMENT_ID);

        assertFalse(physicalTableExists("dt_0_" + droppedId));
        assertTrue(physicalTableExists("dt_1_" + droppedId));
        assertTrue(
            dataTableRepository.existsById(droppedId),
            "The registry row must survive while another environment still has the physical table");
    }

    @Test
    void testFetchDataTableInfoIsPerEnvironment() {
        long registeredId = createTable("registered", "a description", DEV_ENVIRONMENT_ID);

        DataTableInfo devDataTableInfo = dataTableService.fetchDataTableInfo(registeredId, DEV_ENVIRONMENT_ID)
            .orElseThrow();

        assertEquals("registered", devDataTableInfo.name());
        assertEquals("a description", devDataTableInfo.description());
        assertEquals(WORKSPACE_ID, devDataTableInfo.workspaceId());
        assertEquals(
            List.of("title"),
            devDataTableInfo.columns()
                .stream()
                .map(ColumnSpec::name)
                .toList());
        assertTrue(physicalColumnExists("dt_0_" + registeredId, "external_id"));
        assertTrue(
            dataTableService.fetchDataTableInfo(registeredId, STAGE_ENVIRONMENT_ID)
                .isEmpty());
        assertTrue(
            dataTableService.fetchDataTableInfo(registeredId + 1000, DEV_ENVIRONMENT_ID)
                .isEmpty());
    }

    @Test
    void testGetDataTableInfosReadsEveryTableLikeASingleRead() {
        long customersId = dataTableService.createTable(
            WORKSPACE_ID, "customers", "People", List.of(new ColumnSpec("name", ColumnType.STRING)),
            DEV_ENVIRONMENT_ID);
        long clientsId = dataTableService.createTable(
            WORKSPACE_ID, "clients", null, List.of(new ColumnSpec("name", ColumnType.STRING)), DEV_ENVIRONMENT_ID);
        long ordersId = dataTableService.createTable(
            WORKSPACE_ID, "orders", null,
            List.of(
                new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER),
                new ColumnSpec("pieces", ColumnType.INTEGER), new ColumnSpec("ordered_on", ColumnType.DATE),
                new ColumnSpec("shipped_at", ColumnType.DATE_TIME), new ColumnSpec("paid", ColumnType.BOOLEAN),
                new ColumnSpec("customer", ColumnType.LINK, new LinkSpec(customersId, LinkDeleteRule.CLEAR, null)),
                new ColumnSpec("client", ColumnType.LINK, new LinkSpec(clientsId, LinkDeleteRule.BLOCK, null))),
            DEV_ENVIRONMENT_ID);
        long otherWorkspaceClientsId = dataTableService.createTable(
            2L, "clients", null, List.of(new ColumnSpec("name", ColumnType.STRING)), DEV_ENVIRONMENT_ID);
        long otherWorkspaceOrdersId = dataTableService.createTable(
            2L, "orders", null,
            List.of(
                new ColumnSpec("customer", ColumnType.INTEGER),
                new ColumnSpec("client", ColumnType.LINK,
                    new LinkSpec(otherWorkspaceClientsId, LinkDeleteRule.BLOCK, null))),
            DEV_ENVIRONMENT_ID);
        long stagedId = dataTableService.createTable(
            WORKSPACE_ID, "staged", null, List.of(new ColumnSpec("title", ColumnType.STRING)), STAGE_ENVIRONMENT_ID);

        List<Long> dataTableIds = List.of(customersId, clientsId, ordersId, otherWorkspaceOrdersId);

        List<DataTableInfo> expectedDataTableInfos = dataTableIds.stream()
            .map(dataTableId -> dataTableService.fetchDataTableInfo(dataTableId, DEV_ENVIRONMENT_ID))
            .map(Optional::orElseThrow)
            .toList();

        assertThat(
            dataTableService.getDataTableInfos(
                List.of(customersId, clientsId, ordersId, otherWorkspaceOrdersId, stagedId, 987654L),
                DEV_ENVIRONMENT_ID))
                    .containsExactlyInAnyOrderElementsOf(expectedDataTableInfos);
        assertThat(dataTableService.getDataTableInfos(dataTableIds, STAGE_ENVIRONMENT_ID)).isEmpty();
        assertThat(dataTableService.getDataTableInfos(List.of(), DEV_ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testReservedColumnNamesAreRejected() {
        for (String columnName : List.of("id", "external_id", "EXTERNAL_ID")) {
            DataTableException createTableException = assertThrowsExactly(
                DataTableException.class, () -> dataTableService.createTable(
                    WORKSPACE_ID, "registered", null, List.of(new ColumnSpec(columnName, ColumnType.STRING)),
                    DEV_ENVIRONMENT_ID));

            assertEquals(DataTableErrorType.COLUMN_NAME_INVALID, createTableException.getErrorType());
        }

        long registeredId = createTable("registered", null, DEV_ENVIRONMENT_ID);

        DataTableException addColumnException = assertThrowsExactly(
            DataTableException.class,
            () -> dataTableService.addColumn(
                registeredId, new ColumnSpec("external_id", ColumnType.STRING), DEV_ENVIRONMENT_ID));

        assertEquals(DataTableErrorType.COLUMN_NAME_INVALID, addColumnException.getErrorType());
    }

    @Test
    void testColumnNamesAreAtMost63Characters() {
        String longestColumnName = "c".repeat(63);
        String tooLongColumnName = "c".repeat(64);

        long tableId = createTable("products", null, DEV_ENVIRONMENT_ID);

        assertColumnNameTooLong(
            () -> dataTableService.createTable(
                WORKSPACE_ID, "orders", null, List.of(new ColumnSpec(tooLongColumnName, ColumnType.STRING)),
                DEV_ENVIRONMENT_ID));
        assertColumnNameTooLong(
            () -> dataTableService.addColumn(
                tableId, new ColumnSpec(tooLongColumnName, ColumnType.FILE), DEV_ENVIRONMENT_ID));
        assertColumnNameTooLong(
            () -> dataTableService.renameColumn(tableId, "title", tooLongColumnName, DEV_ENVIRONMENT_ID));

        assertThat(getColumnSpecs(tableId)).containsExactly(new ColumnSpec("title", ColumnType.STRING));

        dataTableService.addColumn(
            tableId, new ColumnSpec(longestColumnName, ColumnType.FILE), DEV_ENVIRONMENT_ID);

        assertThat(getColumnSpecs(tableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec(longestColumnName, ColumnType.FILE));

        String otherLongestColumnName = "d".repeat(63);

        dataTableService.renameColumn(tableId, longestColumnName, otherLongestColumnName, DEV_ENVIRONMENT_ID);

        assertThat(getColumnSpecs(tableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec(otherLongestColumnName, ColumnType.FILE));
    }

    @Test
    void testColumnChangesReportTypedErrors() {
        long registeredId = dataTableService.createTable(
            WORKSPACE_ID, "registered", null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("note", ColumnType.STRING)),
            DEV_ENVIRONMENT_ID);

        assertEquals(
            DataTableErrorType.COLUMN_ALREADY_EXISTS,
            assertThrowsExactly(
                DataTableException.class,
                () -> dataTableService.addColumn(
                    registeredId, new ColumnSpec("title", ColumnType.STRING), DEV_ENVIRONMENT_ID))
                        .getErrorType());
        assertEquals(
            DataTableErrorType.COLUMN_NOT_FOUND,
            assertThrowsExactly(
                DataTableException.class,
                () -> dataTableService.removeColumn(registeredId, "missing", DEV_ENVIRONMENT_ID))
                    .getErrorType());
        assertEquals(
            DataTableErrorType.COLUMN_NOT_FOUND,
            assertThrowsExactly(
                DataTableException.class,
                () -> dataTableService.renameColumn(registeredId, "missing", "other", DEV_ENVIRONMENT_ID))
                    .getErrorType());
        assertEquals(
            DataTableErrorType.COLUMN_ALREADY_EXISTS,
            assertThrowsExactly(
                DataTableException.class,
                () -> dataTableService.renameColumn(registeredId, "title", "note", DEV_ENVIRONMENT_ID))
                    .getErrorType());
        assertEquals(
            DataTableErrorType.DATA_TABLE_NOT_FOUND,
            assertThrowsExactly(
                DataTableException.class,
                () -> dataTableService.addColumn(
                    registeredId, new ColumnSpec("other", ColumnType.STRING), STAGE_ENVIRONMENT_ID))
                        .getErrorType());
    }

    @Test
    void testChangeColumnTypeIntegerToString() {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null, List.of(new ColumnSpec("amount", ColumnType.INTEGER)), DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(tableId, Map.of("amount", 42), DEV_ENVIRONMENT_ID);

        dataTableService.changeColumnType(tableId, "amount", ColumnType.STRING, DEV_ENVIRONMENT_ID);

        assertEquals(ColumnType.STRING, findColumnType(tableId, "amount"));
        assertThat(dataTableRowService.listRows(tableId, 10, 0, DEV_ENVIRONMENT_ID))
            .extracting(dataTableRow -> dataTableRow.values()
                .get("amount"))
            .containsExactly("42");
    }

    @Test
    void testAddedStringColumnStoresTextLongerThan255Characters() {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "notes", null, List.of(new ColumnSpec("title", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        dataTableService.addColumn(tableId, new ColumnSpec("summary", ColumnType.STRING), DEV_ENVIRONMENT_ID);

        String longSummary = "a".repeat(5000);

        dataTableRowService.insertRow(tableId, Map.of("summary", longSummary), DEV_ENVIRONMENT_ID);

        assertThat(dataTableRowService.listRows(tableId, 10, 0, DEV_ENVIRONMENT_ID))
            .extracting(dataTableRow -> dataTableRow.values()
                .get("summary"))
            .containsExactly(longSummary);
    }

    @Test
    void testColumnChangedToStringStoresTextLongerThan255Characters() {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null, List.of(new ColumnSpec("amount", ColumnType.INTEGER)), DEV_ENVIRONMENT_ID);

        dataTableService.changeColumnType(tableId, "amount", ColumnType.STRING, DEV_ENVIRONMENT_ID);

        String longAmount = "1".repeat(5000);

        dataTableRowService.insertRow(tableId, Map.of("amount", longAmount), DEV_ENVIRONMENT_ID);

        assertThat(dataTableRowService.listRows(tableId, 10, 0, DEV_ENVIRONMENT_ID))
            .extracting(dataTableRow -> dataTableRow.values()
                .get("amount"))
            .containsExactly(longAmount);
    }

    @Test
    void testChangeColumnTypeStringToIntegerConvertsNumericText() {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null, List.of(new ColumnSpec("amount", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(tableId, Map.of("amount", "7"), DEV_ENVIRONMENT_ID);

        dataTableService.changeColumnType(tableId, "amount", ColumnType.INTEGER, DEV_ENVIRONMENT_ID);

        assertEquals(ColumnType.INTEGER, findColumnType(tableId, "amount"));
        assertThat(dataTableRowService.listRows(tableId, 10, 0, DEV_ENVIRONMENT_ID))
            .extracting(dataTableRow -> ((Number) dataTableRow.values()
                .get("amount")).intValue())
            .containsExactly(7);
    }

    @Test
    void testChangeColumnTypeStringToIntegerWithNonNumericFails() {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null, List.of(new ColumnSpec("amount", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(tableId, Map.of("amount", "abc"), DEV_ENVIRONMENT_ID);

        assertThatThrownBy(
            () -> dataTableService.changeColumnType(tableId, "amount", ColumnType.INTEGER, DEV_ENVIRONMENT_ID))
                .isInstanceOf(RuntimeException.class);

        assertEquals(ColumnType.STRING, findColumnType(tableId, "amount"));
        assertThat(dataTableRowService.listRows(tableId, 10, 0, DEV_ENVIRONMENT_ID))
            .extracting(dataTableRow -> dataTableRow.values()
                .get("amount"))
            .containsExactly("abc");
    }

    @ParameterizedTest
    @CsvSource({
        "INTEGER, STRING", "NUMBER, STRING", "BOOLEAN, STRING", "DATE, STRING", "DATE_TIME, STRING",
        "STRING, INTEGER", "NUMBER, INTEGER", "BOOLEAN, INTEGER", "STRING, NUMBER", "INTEGER, NUMBER",
        "BOOLEAN, NUMBER", "STRING, BOOLEAN", "INTEGER, BOOLEAN", "NUMBER, BOOLEAN", "STRING, DATE",
        "DATE_TIME, DATE", "STRING, DATE_TIME", "DATE, DATE_TIME"
    })
    void testChangeColumnTypeKeepsNullValuesNull(ColumnType fromColumnType, ColumnType toColumnType) {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null,
            List.of(new ColumnSpec("label", ColumnType.STRING), new ColumnSpec("amount", fromColumnType)),
            DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(tableId, Map.of("label", "empty"), DEV_ENVIRONMENT_ID);

        dataTableService.changeColumnType(tableId, "amount", toColumnType, DEV_ENVIRONMENT_ID);

        assertEquals(toColumnType, findColumnType(tableId, "amount"));

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(tableId, 10, 0, DEV_ENVIRONMENT_ID);

        assertThat(dataTableRows).hasSize(1);

        DataTableRow dataTableRow = dataTableRows.getFirst();

        assertNull(dataTableRow.values()
            .get("amount"));
    }

    @ParameterizedTest
    @CsvSource({
        "INTEGER", "NUMBER"
    })
    void testChangeColumnTypeBooleanToNumericMapsTrueToOneAndFalseToZero(ColumnType toColumnType) {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null,
            List.of(new ColumnSpec("label", ColumnType.STRING), new ColumnSpec("flag", ColumnType.BOOLEAN)),
            DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(tableId, Map.of("label", "yes", "flag", true), DEV_ENVIRONMENT_ID);
        dataTableRowService.insertRow(tableId, Map.of("label", "no", "flag", false), DEV_ENVIRONMENT_ID);
        dataTableRowService.insertRow(tableId, Map.of("label", "unknown"), DEV_ENVIRONMENT_ID);

        dataTableService.changeColumnType(tableId, "flag", toColumnType, DEV_ENVIRONMENT_ID);

        Map<Object, @Nullable Object> flagsByLabel = new HashMap<>();

        for (DataTableRow dataTableRow : dataTableRowService.listRows(tableId, 10, 0, DEV_ENVIRONMENT_ID)) {
            Map<String, Object> values = dataTableRow.values();

            Object flag = values.get("flag");

            flagsByLabel.put(values.get("label"), flag == null ? null : ((Number) flag).intValue());
        }

        assertThat(flagsByLabel).containsEntry("yes", 1)
            .containsEntry("no", 0)
            .containsEntry("unknown", null);
    }

    @Test
    void testChangeColumnTypeRejectsLinkColumn() {
        long targetId = createTable("targets", null, DEV_ENVIRONMENT_ID);
        long sourceId = createTable("sources", null, DEV_ENVIRONMENT_ID);

        dataTableService.addColumn(
            sourceId,
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetId, LinkDeleteRule.BLOCK, null)),
            DEV_ENVIRONMENT_ID);

        assertThrowsExactly(
            IllegalArgumentException.class,
            () -> dataTableService.changeColumnType(sourceId, "target", ColumnType.STRING, DEV_ENVIRONMENT_ID));
        assertThrowsExactly(
            IllegalArgumentException.class,
            () -> dataTableService.changeColumnType(sourceId, "title", ColumnType.LINK, DEV_ENVIRONMENT_ID));
        assertEquals(ColumnType.LINK, findColumnType(sourceId, "target"));
        assertEquals(ColumnType.STRING, findColumnType(sourceId, "title"));
    }

    @Test
    void testAddFileColumn() {
        long tableId = createTable("products", null, DEV_ENVIRONMENT_ID);

        long firstRowId = insertRow(tableId, "first");
        long secondRowId = insertRow(tableId, "second");

        dataTableService.addColumn(tableId, new ColumnSpec("photo", ColumnType.FILE), DEV_ENVIRONMENT_ID);

        long thirdRowId = insertRow(tableId, "third");

        assertThat(getColumnSpecs(tableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));
        assertThat(selectFileIds(tableId)).containsExactly(null, null, null);

        setFileId(tableId, firstRowId, 5L);

        assertThatThrownBy(() -> setFileId(tableId, secondRowId, 5L)).isInstanceOf(DuplicateKeyException.class);

        setFileId(tableId, thirdRowId, 6L);

        assertThat(selectFileIds(tableId)).containsExactly(5L, null, 6L);
    }

    @Test
    void testAddFileColumnFailureLeavesNoMarker() {
        long tableId = createTable("products", null, DEV_ENVIRONMENT_ID);
        String tableName = getQuotedPhysicalName(tableId);
        JdbcTemplate failingJdbcTemplate = spy(new JdbcTemplate(dataSource));

        doAnswer(invocation -> {
            jdbcTemplate.execute("ALTER TABLE " + tableName + " ADD COLUMN \"title\" BIGINT");

            return null;
        }).when(failingJdbcTemplate)
            .execute(startsWith("ALTER TABLE"));

        DataTableService failingDataTableService = new DataTableServiceImpl(
            dataTableFileColumnRepository, dataTableFileService, dataTableLinkColumnRepository, dataTableRepository,
            failingJdbcTemplate);
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        ColumnSpec columnSpec = new ColumnSpec("photo", ColumnType.FILE);

        assertThatThrownBy(
            () -> transactionTemplate.executeWithoutResult(
                status -> failingDataTableService.addColumn(tableId, columnSpec, DEV_ENVIRONMENT_ID)))
                    .isInstanceOf(BadSqlGrammarException.class);

        assertThat(dataTableFileColumnRepository.count()).isZero();
        assertThat(getColumnSpecs(tableId)).containsExactly(new ColumnSpec("title", ColumnType.STRING));

        dataTableService.addColumn(tableId, columnSpec, DEV_ENVIRONMENT_ID);

        assertThat(getColumnSpecs(tableId)).contains(columnSpec);
    }

    @Test
    void testCreateTableWithFileColumn() {
        List<ColumnSpec> columnSpecs = List.of(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));

        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "products", null, columnSpecs, DEV_ENVIRONMENT_ID);

        assertThat(getColumnSpecs(tableId)).containsExactlyElementsOf(columnSpecs);

        long firstRowId = insertRow(tableId, "first");
        long secondRowId = insertRow(tableId, "second");

        assertThat(selectFileIds(tableId)).containsExactly(null, null);

        setFileId(tableId, firstRowId, 5L);

        assertThatThrownBy(() -> setFileId(tableId, secondRowId, 5L)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void testChangeColumnTypeToFileIsRefused() {
        long tableId = createTable("products", null, DEV_ENVIRONMENT_ID);

        assertThatThrownBy(
            () -> dataTableService.changeColumnType(tableId, "title", ColumnType.FILE, DEV_ENVIRONMENT_ID))
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'title'")
                .hasMessageEndingWith("is not supported for FILE columns");

        assertEquals(ColumnType.STRING, findColumnType(tableId, "title"));
    }

    @Test
    void testChangeLinkColumnWithSameTargetTableKeepsValuesAndAppliesNewDeleteRule() {
        long targetId = createTable("link_targets", null, DEV_ENVIRONMENT_ID);
        long sourceId = createTable("link_sources", null, DEV_ENVIRONMENT_ID);

        dataTableService.addColumn(
            sourceId,
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetId, LinkDeleteRule.BLOCK, null)),
            DEV_ENVIRONMENT_ID);

        DataTableRow targetRow = dataTableRowService.insertRow(targetId, Map.of("title", "a"), DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(
            sourceId, Map.of("title", "linked", "target", targetRow.id()), DEV_ENVIRONMENT_ID);

        dataTableService.changeLinkColumn(
            sourceId, "target", new LinkSpec(targetId, LinkDeleteRule.CLEAR, "title"), DEV_ENVIRONMENT_ID);

        assertThat(dataTableService.fetchDataTableInfo(sourceId, DEV_ENVIRONMENT_ID))
            .get()
            .extracting(DataTableInfo::columns)
            .asInstanceOf(list(ColumnSpec.class))
            .contains(
                new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetId, LinkDeleteRule.CLEAR, "title")));
        assertEquals(targetRow.id(), selectLinkValue(sourceId, "target"));

        dataTableRowService.deleteRow(targetId, targetRow.id(), DEV_ENVIRONMENT_ID);

        assertNull(selectLinkValue(sourceId, "target"));
    }

    @Test
    void testChangeLinkColumnWithNewTargetTableClearsValues() {
        long firstTargetId = createTable("first_targets", null, DEV_ENVIRONMENT_ID);
        long secondTargetId = createTable("second_targets", null, DEV_ENVIRONMENT_ID);
        long sourceId = createTable("link_sources", null, DEV_ENVIRONMENT_ID);

        dataTableService.addColumn(
            sourceId,
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(firstTargetId, LinkDeleteRule.BLOCK, null)),
            DEV_ENVIRONMENT_ID);

        DataTableRow targetRow = dataTableRowService.insertRow(
            firstTargetId, Map.of("title", "a"), DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(
            sourceId, Map.of("title", "linked", "target", targetRow.id()), DEV_ENVIRONMENT_ID);

        dataTableService.changeLinkColumn(
            sourceId, "target", new LinkSpec(secondTargetId, LinkDeleteRule.BLOCK, null), DEV_ENVIRONMENT_ID);

        assertNull(selectLinkValue(sourceId, "target"));
        assertThat(dataTableService.getLinksTo(secondTargetId, DEV_ENVIRONMENT_ID)).hasSize(1);
        assertThat(dataTableService.getLinksTo(firstTargetId, DEV_ENVIRONMENT_ID)).isEmpty();
        assertTrue(dataTableService.dropTable(firstTargetId, DEV_ENVIRONMENT_ID));
    }

    @Test
    void testChangeColumnTypeRejectsUnsupportedConversion() {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null, List.of(new ColumnSpec("born", ColumnType.DATE)), DEV_ENVIRONMENT_ID);

        IllegalArgumentException illegalArgumentException = assertThrowsExactly(
            IllegalArgumentException.class,
            () -> dataTableService.changeColumnType(tableId, "born", ColumnType.INTEGER, DEV_ENVIRONMENT_ID));

        assertThat(illegalArgumentException.getMessage()).contains("DATE")
            .contains("INTEGER");
    }

    @Test
    void testChangeColumnTypeOnMissingColumnReportsTypedError() {
        long tableId = createTable("typed", null, DEV_ENVIRONMENT_ID);

        assertEquals(
            DataTableErrorType.COLUMN_NOT_FOUND,
            assertThrowsExactly(
                DataTableException.class,
                () -> dataTableService.changeColumnType(tableId, "missing", ColumnType.INTEGER, DEV_ENVIRONMENT_ID))
                    .getErrorType());
    }

    @Test
    void testChangeColumnTypeAffectsOnlyTheGivenEnvironment() {
        long tableId = dataTableService.createTable(
            WORKSPACE_ID, "typed", null, List.of(new ColumnSpec("amount", ColumnType.INTEGER)), DEV_ENVIRONMENT_ID);

        dataTableService.createTable(
            WORKSPACE_ID, "typed", null, List.of(new ColumnSpec("amount", ColumnType.INTEGER)), STAGE_ENVIRONMENT_ID);

        dataTableService.changeColumnType(tableId, "amount", ColumnType.STRING, STAGE_ENVIRONMENT_ID);

        assertEquals(ColumnType.STRING, findColumnType(tableId, "amount", STAGE_ENVIRONMENT_ID));
        assertEquals(ColumnType.INTEGER, findColumnType(tableId, "amount", DEV_ENVIRONMENT_ID));
    }

    @Test
    void testUpdateDescription() {
        long registeredId = createTable("registered", "before", DEV_ENVIRONMENT_ID);

        dataTableService.updateDescription(registeredId, "after");

        assertEquals(
            "after",
            dataTableService.fetchDataTableInfo(registeredId, DEV_ENVIRONMENT_ID)
                .map(DataTableInfo::description)
                .orElseThrow());

        dataTableService.updateDescription(registeredId, null);

        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(registeredId, DEV_ENVIRONMENT_ID)
            .orElseThrow();

        assertNull(dataTableInfo.description());
        assertEquals(
            DataTableErrorType.DATA_TABLE_NOT_FOUND,
            assertThrowsExactly(
                DataTableException.class, () -> dataTableService.updateDescription(registeredId + 1000, "x"))
                    .getErrorType());
    }

    @Test
    void testAConcurrentCreateOfTheSameNameIsTheWorkspaceConflict() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<?> concurrentCreateFuture = transactionTemplate.execute(transactionStatus -> {
                createTable("orders", null, DEV_ENVIRONMENT_ID);

                Future<?> future = executorService.submit(() -> createTable("orders", null, DEV_ENVIRONMENT_ID));

                awaitABlockedInsert();

                return future;
            });

            assertThat(concurrentCreateFuture).isNotNull();

            ExecutionException executionException = assertThrows(
                ExecutionException.class, () -> concurrentCreateFuture.get(30, TimeUnit.SECONDS));

            assertThat(executionException.getCause())
                .isInstanceOf(DataTableException.class)
                .hasMessage("Data table 'orders' already exists in this workspace");
            assertEquals(
                DataTableErrorType.DATA_TABLE_ALREADY_EXISTS,
                ((DataTableException) executionException.getCause()).getErrorType());
        }
    }

    private static void assertColumnNameTooLong(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                DataTableException.class,
                dataTableException -> assertEquals(
                    DataTableErrorType.COLUMN_NAME_INVALID, dataTableException.getErrorType()))
            .hasMessage("Column name must be at most 63 characters");
    }

    private void awaitABlockedInsert() {
        long deadline = System.currentTimeMillis() + 30_000;

        while (System.currentTimeMillis() < deadline) {
            jdbcTemplate.queryForList("SELECT pg_stat_clear_snapshot()");

            Integer blockedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' "
                    + "AND query ILIKE 'INSERT INTO%data_table%'",
                Integer.class);

            if (blockedCount != null && blockedCount > 0) {
                return;
            }

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
        }

        throw new IllegalStateException("The concurrent create never blocked on the registry insert");
    }

    private ColumnType findColumnType(long dataTableId, String columnName) {
        return findColumnType(dataTableId, columnName, DEV_ENVIRONMENT_ID);
    }

    private ColumnType findColumnType(long dataTableId, String columnName, long environmentId) {
        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(dataTableId, environmentId)
            .orElseThrow();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            if (columnName.equals(columnSpec.name())) {
                return columnSpec.type();
            }
        }

        throw new AssertionError("Column not found: " + columnName);
    }

    private @Nullable Long selectLinkValue(long dataTableId, String columnName) {
        return jdbcTemplate.queryForObject(
            "SELECT " + columnName + " FROM " + DataTablePhysicalNameUtils.getPhysicalName(
                DEV_ENVIRONMENT_ID, dataTableId),
            Long.class);
    }

    private long createTable(String name, @Nullable String description, long environmentId) {
        return dataTableService.createTable(
            WORKSPACE_ID, name, description, List.of(new ColumnSpec("title", ColumnType.STRING)), environmentId);
    }

    private boolean listedIn(long environmentId, long dataTableId) {
        return dataTableService.listTables(WORKSPACE_ID, environmentId)
            .stream()
            .anyMatch(dataTableInfo -> dataTableInfo.id() == dataTableId);
    }

    private boolean physicalColumnExists(String physicalName, String columnName) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = current_schema() "
                + "AND table_name = ? AND column_name = ?",
            Integer.class, physicalName, columnName);

        return count != null && count > 0;
    }

    private boolean physicalTableExists(String physicalName) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = ?",
            Integer.class, physicalName);

        return count != null && count > 0;
    }

    private List<ColumnSpec> getColumnSpecs(long dataTableId) {
        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(dataTableId, DEV_ENVIRONMENT_ID)
            .orElseThrow();

        return dataTableInfo.columns();
    }

    private static String getQuotedPhysicalName(long dataTableId) {
        return '"' + DataTablePhysicalNameUtils.getPhysicalName(DEV_ENVIRONMENT_ID, dataTableId) + '"';
    }

    private long insertRow(long dataTableId, String title) {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            dataTableId, Map.of("title", title), DEV_ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private List<Long> selectFileIds(long dataTableId) {
        return jdbcTemplate.queryForList(
            "SELECT \"photo\" FROM " + getQuotedPhysicalName(dataTableId) + " ORDER BY \"id\"", Long.class);
    }

    private void setFileId(long dataTableId, long rowId, long fileId) {
        jdbcTemplate.update(
            "UPDATE " + getQuotedPhysicalName(dataTableId) + " SET \"photo\" = ? WHERE \"id\" = ?", fileId, rowId);
    }
}
