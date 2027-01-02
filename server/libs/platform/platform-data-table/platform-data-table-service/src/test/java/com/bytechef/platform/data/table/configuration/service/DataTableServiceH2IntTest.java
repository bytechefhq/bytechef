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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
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
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
@Import(H2DataSourceConfiguration.class)
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
class DataTableServiceH2IntTest {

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
    private DataTableService dataTableService;

    @Autowired
    private DataTableRowService dataTableRowService;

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
        createTable("orders");

        assertThatThrownBy(() -> createTable("orders"))
            .isInstanceOf(DataTableException.class)
            .hasMessage("Data table 'orders' already exists in this environment");
    }

    @Test
    void testRenamingOntoAnExistingNameInTheWorkspaceIsRejected() {
        createTable("orders");

        long invoicesId = createTable("invoices");

        assertThatThrownBy(() -> dataTableService.renameTable(invoicesId, "orders"))
            .isInstanceOf(DataTableException.class)
            .hasMessage("Data table 'orders' already exists in this workspace");
    }

    @Test
    void testDuplicateLandsInTheSourceWorkspaceAndRejectsAnExistingName() {
        long ordersId = createTable("orders");

        long copyId = dataTableService.duplicateTable(ordersId, "orders_copy", DEV_ENVIRONMENT_ID);

        assertEquals(WORKSPACE_ID, dataTableService.getDataTable(copyId)
            .getWorkspaceId());
        assertThatThrownBy(() -> dataTableService.duplicateTable(ordersId, "orders_copy", DEV_ENVIRONMENT_ID))
            .isInstanceOf(DataTableException.class)
            .hasMessage("Data table 'orders_copy' already exists in this workspace");
    }

    @Test
    void testRenameKeepsEveryEnvironmentReachable() {
        long ordersId = createTable("orders");

        dataTableService.createTable(
            WORKSPACE_ID, "orders", null, List.of(new ColumnSpec("title", ColumnType.STRING)), STAGE_ENVIRONMENT_ID);

        dataTableRowService.insertRow(ordersId, Map.of("title", "staged"), STAGE_ENVIRONMENT_ID);

        dataTableService.renameTable(ordersId, "purchases");

        assertThat(dataTableService.fetchDataTable(WORKSPACE_ID, "purchases")).map(DataTable::getId)
            .contains(ordersId);
        assertThat(dataTableRowService.listRows(ordersId, 10, 0, STAGE_ENVIRONMENT_ID)).hasSize(1);
    }

    @Test
    void testCreateTableAndListTables() {
        long createdId = dataTableService.createTable(
            WORKSPACE_ID, "created", "a description", List.of(new ColumnSpec("title", ColumnType.STRING)),
            DEV_ENVIRONMENT_ID);

        List<DataTableInfo> dataTableInfos = dataTableService.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertTrue(
            dataTableInfos.stream()
                .anyMatch(dataTableInfo -> dataTableInfo.id() == createdId && "created".equals(dataTableInfo.name())));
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
    void testAddRenameAndRemoveColumn() {
        long columnsId = createTable("columns");

        dataTableService.addColumn(columnsId, new ColumnSpec("amount", ColumnType.NUMBER), DEV_ENVIRONMENT_ID);
        dataTableService.renameColumn(columnsId, "amount", "total", DEV_ENVIRONMENT_ID);

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            columnsId, Map.of("title", "renamed", "total", 12), DEV_ENVIRONMENT_ID);

        assertTrue(dataTableRow.values()
            .containsKey("total"));

        dataTableService.removeColumn(columnsId, "total", DEV_ENVIRONMENT_ID);
    }

    @Test
    void testExistingColumnWithALongNameCanBeChanged() {
        String longColumnName = "c".repeat(64);
        String otherLongColumnName = "d".repeat(64);

        long columnsId = createTable("columns");

        for (String columnName : List.of(longColumnName, otherLongColumnName)) {
            jdbcTemplate.execute(
                "ALTER TABLE " + getQuotedPhysicalName(columnsId) + " ADD COLUMN \"" + columnName + "\" BIGINT");
        }

        dataTableService.changeColumnType(columnsId, longColumnName, ColumnType.STRING, DEV_ENVIRONMENT_ID);
        dataTableService.renameColumn(columnsId, longColumnName, "summary", DEV_ENVIRONMENT_ID);
        dataTableService.removeColumn(columnsId, otherLongColumnName, DEV_ENVIRONMENT_ID);

        assertThat(getColumnSpecs(columnsId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("summary", ColumnType.STRING));
        assertThatThrownBy(
            () -> dataTableService.changeLinkColumn(
                columnsId, longColumnName, new LinkSpec(columnsId, LinkDeleteRule.CLEAR, null), DEV_ENVIRONMENT_ID))
                    .hasMessage("Link column '" + longColumnName + "' not found on table 'columns'");
        assertThatThrownBy(
            () -> dataTableService.renameColumn(columnsId, "summary", longColumnName, DEV_ENVIRONMENT_ID))
                .hasMessage("Column name must be at most 63 characters");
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
    void testInsertUpdateAndReadRows() {
        long rowsId = createTable("rows");

        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(
            rowsId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        assertNotNull(insertedDataTableRow);
        assertEquals("first", insertedDataTableRow.values()
            .get("title"));

        DataTableRow updatedDataTableRow = dataTableRowService.updateRow(
            rowsId, insertedDataTableRow.id(), Map.of("title", "second"), DEV_ENVIRONMENT_ID);

        assertEquals("second", updatedDataTableRow.values()
            .get("title"));

        DataTableRow fetchedDataTableRow = Objects.requireNonNull(
            dataTableRowService.getRow(rowsId, insertedDataTableRow.id(), DEV_ENVIRONMENT_ID));

        assertEquals("second", fetchedDataTableRow.values()
            .get("title"));

        assertEquals(1, dataTableRowService.listRows(rowsId, 10, 0, DEV_ENVIRONMENT_ID)
            .size());

        assertTrue(dataTableRowService.deleteRow(rowsId, insertedDataTableRow.id(), DEV_ENVIRONMENT_ID));
    }

    @Test
    void testDuplicateAndRenameTable() {
        long sourceId = createTable("source");

        dataTableRowService.insertRow(sourceId, Map.of("title", "copied"), DEV_ENVIRONMENT_ID);

        long duplicateId = dataTableService.duplicateTable(sourceId, "duplicate", DEV_ENVIRONMENT_ID);

        assertEquals(1, dataTableRowService.listRows(duplicateId, 10, 0, DEV_ENVIRONMENT_ID)
            .size());

        dataTableService.renameTable(duplicateId, "renamed");

        assertEquals("renamed", dataTableService.getDataTable(duplicateId)
            .getName());
    }

    @Test
    void testAddFileColumn() {
        long tableId = createTable("products");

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
        long tableId = createTable("products");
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

    private long createTable(String name) {
        return dataTableService.createTable(
            WORKSPACE_ID, name, null, List.of(new ColumnSpec("title", ColumnType.STRING)), DEV_ENVIRONMENT_ID);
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
