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

package com.bytechef.automation.data.table.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.data.table.config.AutomationDataTableIntTestConfiguration;
import com.bytechef.automation.data.table.configuration.domain.DataTableLinkOption;
import com.bytechef.automation.data.table.configuration.exception.WorkspaceDataTableErrorType;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.NotFoundException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStorageUsage;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.exception.DataTableStorageLimitExceededException;
import com.bytechef.platform.data.table.execution.domain.CreateStrategy;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.execution.service.DataTableStorageService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AutomationDataTableIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class WorkspaceDataTableFacadeIntTest {

    private static final long DEV_ENVIRONMENT_ID = 0;
    private static final byte[] FILE_CONTENT = {
        1, 2, 3
    };
    private static final long STAGE_ENVIRONMENT_ID = 1;
    private static final long WORKSPACE_ID = 9001;
    private static final long SECOND_WORKSPACE_ID = 9002;
    private static final List<ColumnSpec> COLUMN_SPECS = List.of(new ColumnSpec("title", ColumnType.STRING));

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileStorage dataTableFileStorage;

    @MockitoSpyBean
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableStorageService dataTableStorageService;

    @Autowired
    private HikariDataSource hikariDataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private TagService tagService;

    @Autowired
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    private long originalMaxSizeBytes;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        originalMaxSizeBytes = dataTable.getMaxSizeBytes();

        dropTestTables();

        jdbcTemplate.update("DELETE FROM tag WHERE name LIKE 'dt-tag-%'");

        for (long workspaceId : List.of(WORKSPACE_ID, SECOND_WORKSPACE_ID)) {
            jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);

            jdbcTemplate.update(
                "INSERT INTO workspace " +
                    "(id, name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                    "VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)",
                workspaceId, "data-table-workspace-" + workspaceId);
        }
    }

    @AfterEach
    void afterEach() {
        setLimit(originalMaxSizeBytes);

        dropTestTables();

        jdbcTemplate.update("DELETE FROM tag WHERE name LIKE 'dt-tag-%'");

        for (long workspaceId : List.of(WORKSPACE_ID, SECOND_WORKSPACE_ID)) {
            jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        }
    }

    @Test
    void testCreateTableAssignsTableToWorkspace() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "events", "Events", COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(workspaceDataTableFacade.getWorkspaceId(dataTableId)).isEqualTo(WORKSPACE_ID);
        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::id, DataTableInfo::name)
            .containsExactly(tuple(dataTableId, "events"));
    }

    @Test
    void testTwoWorkspacesCreateTheSameName() {
        long firstDataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long secondDataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(secondDataTableId).isNotEqualTo(firstDataTableId);
        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::id)
            .containsExactly(firstDataTableId);
        assertThat(workspaceDataTableFacade.listTables(SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::id)
            .containsExactly(secondDataTableId);
    }

    @Test
    void testDropTableInTheLastEnvironmentRemovesTheTableFromTheWorkspace() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "dropped", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.dropTable(dataTableId, DEV_ENVIRONMENT_ID);

        assertThat(dataTableService.getWorkspaceDataTables(WORKSPACE_ID)).isEmpty();
        assertThatThrownBy(() -> workspaceDataTableFacade.getWorkspaceId(dataTableId))
            .isInstanceOf(DataTableException.class);
    }

    @Test
    void testDropTableKeepsTheTableWhileAnotherEnvironmentHasIt() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "dropped", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long stageDataTableId = workspaceDataTableFacade.createTable(
            "dropped", null, COLUMN_SPECS, WORKSPACE_ID, STAGE_ENVIRONMENT_ID);

        assertThat(stageDataTableId).isEqualTo(dataTableId);

        workspaceDataTableFacade.dropTable(dataTableId, DEV_ENVIRONMENT_ID);

        assertThat(workspaceDataTableFacade.getWorkspaceId(dataTableId)).isEqualTo(WORKSPACE_ID);
        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID)).isEmpty();
        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, STAGE_ENVIRONMENT_ID))
            .extracting(DataTableInfo::name)
            .containsExactly("dropped");
    }

    @Test
    void testDuplicateTableIsListedInSourceWorkspace() {
        long originalDataTableId = workspaceDataTableFacade.createTable(
            "original", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        long copyDataTableId = workspaceDataTableFacade.duplicateTable(originalDataTableId, "copy", DEV_ENVIRONMENT_ID);

        assertThat(copyDataTableId).isNotEqualTo(originalDataTableId);
        assertThat(workspaceDataTableFacade.getWorkspaceId(copyDataTableId)).isEqualTo(WORKSPACE_ID);
        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::name)
            .containsExactlyInAnyOrder("original", "copy");
        assertThat(workspaceDataTableFacade.listTables(SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testDuplicateTableIsRejectedWhenTheCopyWouldExceedTheStorageLimit() {
        long originalDataTableId = workspaceDataTableFacade.createTable(
            "original", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(originalDataTableId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        limitStorageToLiveBytesPlus(0);

        assertThatThrownBy(
            () -> workspaceDataTableFacade.duplicateTable(originalDataTableId, "copy", DEV_ENVIRONMENT_ID))
                .isInstanceOf(DataTableStorageLimitExceededException.class);

        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::name)
            .containsExactly("original");
    }

    @Test
    void testDuplicateTableWithoutSourceWorkspaceLeavesTheCopyWithoutWorkspace() {
        long eventsDataTableId = dataTableService.createTable(null, "events", null, COLUMN_SPECS, DEV_ENVIRONMENT_ID);

        long eventsCopyDataTableId = workspaceDataTableFacade.duplicateTable(
            eventsDataTableId, "events_copy", DEV_ENVIRONMENT_ID);

        DataTable eventsCopyDataTable = dataTableService.getDataTable(eventsCopyDataTableId);

        assertThat(eventsCopyDataTable.getWorkspaceId()).isNull();
        assertThat(dataTableService.listTables(null, DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::name)
            .contains("events", "events_copy");
    }

    @Test
    void testRenameTableKeepsItsRowsAndWorkspace() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(dataTableId, Map.of("title", "first"), DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.renameTable(dataTableId, "renamed_events");

        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, DEV_ENVIRONMENT_ID);

        assertThat(dataTableInfo.name()).isEqualTo("renamed_events");
        assertThat(workspaceDataTableFacade.getWorkspaceId(dataTableId)).isEqualTo(WORKSPACE_ID);
        assertThat(workspaceDataTableFacade.listRows(dataTableId, 10, 0, DEV_ENVIRONMENT_ID)).hasSize(1);
    }

    @Test
    void testGetWorkspaceIdOfATableWithoutWorkspaceIsRejected() {
        long dataTableId = dataTableService.createTable(null, "events", null, COLUMN_SPECS, DEV_ENVIRONMENT_ID);

        assertThatThrownBy(() -> workspaceDataTableFacade.getWorkspaceId(dataTableId))
            .isInstanceOf(DataTableException.class);
    }

    @Test
    void testGetTagsByTableIdListsEveryWorkspaceTable() {
        long eventsDataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long originalDataTableId = workspaceDataTableFacade.createTable(
            "original", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.createTable("copy", null, COLUMN_SPECS, SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        Map<Long, List<Tag>> tagsByTableId = workspaceDataTableFacade.getTagsByTableId(
            WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(tagsByTableId).containsOnlyKeys(eventsDataTableId, originalDataTableId);
    }

    @Test
    void testGetDataTableTagsScopesToWorkspace() {
        long eventsDataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long ordersDataTableId = workspaceDataTableFacade.createTable(
            "orders", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long copyDataTableId = workspaceDataTableFacade.createTable(
            "copy", null, COLUMN_SPECS, SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.updateTags(eventsDataTableId, List.of(new Tag("dt-tag-a")));
        workspaceDataTableFacade.updateTags(ordersDataTableId, List.of(new Tag("dt-tag-b")));
        workspaceDataTableFacade.updateTags(copyDataTableId, List.of(new Tag("dt-tag-c")));

        assertThat(workspaceDataTableFacade.getDataTableTags(WORKSPACE_ID, DEV_ENVIRONMENT_ID))
            .extracting(Tag::getName)
            .containsExactlyInAnyOrder("dt-tag-a", "dt-tag-b");
    }

    @Test
    void testGetDataTableTagsSkipsTagLookupWhenNoTagIds() {
        workspaceDataTableFacade.createTable("events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        clearInvocations(tagService);

        assertThat(workspaceDataTableFacade.getDataTableTags(WORKSPACE_ID, DEV_ENVIRONMENT_ID)).isEmpty();

        verify(tagService, never()).getTags(anyList());
    }

    @Test
    void testGetTagsByTableIdResolvesTagsForWorkspaceTables() {
        long eventsDataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long ordersDataTableId = workspaceDataTableFacade.createTable(
            "orders", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long copyDataTableId = workspaceDataTableFacade.createTable(
            "copy", null, COLUMN_SPECS, SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.updateTags(eventsDataTableId, List.of(new Tag("dt-tag-a"), new Tag("dt-tag-b")));
        workspaceDataTableFacade.updateTags(copyDataTableId, List.of(new Tag("dt-tag-c")));

        Map<Long, List<Tag>> tagsByTableId = workspaceDataTableFacade.getTagsByTableId(
            WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(tagsByTableId).containsOnlyKeys(eventsDataTableId, ordersDataTableId);
        assertThat(tagsByTableId.get(eventsDataTableId))
            .extracting(Tag::getName)
            .containsExactlyInAnyOrder("dt-tag-a", "dt-tag-b");
        assertThat(tagsByTableId.get(ordersDataTableId)).isEmpty();
    }

    @Test
    void testUpdateTagsSavesNewTagsAndStoresAllTagIds() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        List<Tag> existingTags = tagService.save(List.of(new Tag("dt-tag-existing")));

        Tag existingTag = existingTags.getFirst();

        workspaceDataTableFacade.updateTags(dataTableId, List.of(existingTag, new Tag("dt-tag-new")));

        List<Tag> tags = workspaceDataTableFacade.getDataTableTags(WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(tags).extracting(Tag::getName)
            .containsExactlyInAnyOrder("dt-tag-existing", "dt-tag-new");
        assertThat(tags).extracting(Tag::getId)
            .doesNotContainNull()
            .contains(existingTag.getId());
    }

    @Test
    void testUpdateTagsWithNoTagsClearsTagIds() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.updateTags(dataTableId, List.of(new Tag("dt-tag-a")));

        clearInvocations(tagService);

        workspaceDataTableFacade.updateTags(dataTableId, List.of());

        assertThat(workspaceDataTableFacade.getDataTableTags(WORKSPACE_ID, DEV_ENVIRONMENT_ID)).isEmpty();

        verify(tagService, never()).save(anyList());
    }

    @Test
    void testListTablesReturnsOnlyWorkspaceTables() {
        workspaceDataTableFacade.createTable("events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        workspaceDataTableFacade.createTable(
            "events_copy", null, COLUMN_SPECS, SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(dataTableService.listAllTables(DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::name)
            .contains("events", "events_copy");
        assertThat(workspaceDataTableFacade.listTables(WORKSPACE_ID, DEV_ENVIRONMENT_ID))
            .extracting(DataTableInfo::name)
            .containsExactly("events");
    }

    @Test
    void testLinkOptionsSearchDisplayColumnInIdOrder() {
        long customersDataTableId = workspaceDataTableFacade.createTable(
            "events", null, List.of(new ColumnSpec("name", ColumnType.STRING)), WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long ordersDataTableId = workspaceDataTableFacade.createTable(
            "events_copy", null, List.of(new ColumnSpec("title", ColumnType.STRING)), WORKSPACE_ID,
            DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.addColumn(
            ordersDataTableId,
            new ColumnSpec("customer", ColumnType.LINK,
                new LinkSpec(customersDataTableId, LinkDeleteRule.BLOCK, "name")),
            DEV_ENVIRONMENT_ID);

        DataTableRow banana = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("name", "Banana"), DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(customersDataTableId, Map.of("name", "Cherry"), DEV_ENVIRONMENT_ID);

        DataTableRow andrew = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("name", "ANDREW"), DEV_ENVIRONMENT_ID);

        assertThat(workspaceDataTableFacade.getLinkOptions(ordersDataTableId, "Customer", "an", 20, DEV_ENVIRONMENT_ID))
            .containsExactly(
                new DataTableLinkOption(banana.id(), "Banana"), new DataTableLinkOption(andrew.id(), "ANDREW"));
        assertThat(workspaceDataTableFacade.getLinkOptions(ordersDataTableId, "customer", null, 2, DEV_ENVIRONMENT_ID))
            .hasSize(2);
        assertThat(workspaceDataTableFacade.getLinkOptions(ordersDataTableId, "customer", "", 0, DEV_ENVIRONMENT_ID))
            .hasSize(3);
    }

    @Test
    void testLinkOptionsWithoutDisplayColumnUseHashId() {
        long customersDataTableId = workspaceDataTableFacade.createTable(
            "events", null, List.of(new ColumnSpec("name", ColumnType.STRING)), WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long ordersDataTableId = workspaceDataTableFacade.createTable(
            "events_copy", null, List.of(new ColumnSpec("title", ColumnType.STRING)), WORKSPACE_ID,
            DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.addColumn(
            ordersDataTableId,
            new ColumnSpec("customer", ColumnType.LINK, new LinkSpec(customersDataTableId, LinkDeleteRule.BLOCK, null)),
            DEV_ENVIRONMENT_ID);

        DataTableRow first = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("name", "Ana"), DEV_ENVIRONMENT_ID);
        DataTableRow second = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("name", "Bob"), DEV_ENVIRONMENT_ID);

        assertThat(
            workspaceDataTableFacade.getLinkOptions(ordersDataTableId, "customer", "Ana", 20, DEV_ENVIRONMENT_ID))
                .containsExactly(
                    new DataTableLinkOption(first.id(), "#" + first.id()),
                    new DataTableLinkOption(second.id(), "#" + second.id()));
    }

    @Test
    void testLinkOptionsIgnoreSearchWhenDisplayColumnIsNotText() {
        long customersDataTableId = workspaceDataTableFacade.createTable(
            "events", null, List.of(new ColumnSpec("code", ColumnType.INTEGER)), WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long ordersDataTableId = workspaceDataTableFacade.createTable(
            "events_copy", null, List.of(new ColumnSpec("title", ColumnType.STRING)), WORKSPACE_ID,
            DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.addColumn(
            ordersDataTableId,
            new ColumnSpec(
                "customer", ColumnType.LINK, new LinkSpec(customersDataTableId, LinkDeleteRule.BLOCK, "code")),
            DEV_ENVIRONMENT_ID);

        DataTableRow first = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("code", 10), DEV_ENVIRONMENT_ID);
        DataTableRow second = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("code", 20), DEV_ENVIRONMENT_ID);

        assertThat(
            workspaceDataTableFacade.getLinkOptions(ordersDataTableId, "customer", "abc", 20, DEV_ENVIRONMENT_ID))
                .containsExactly(new DataTableLinkOption(first.id(), "10"), new DataTableLinkOption(second.id(), "20"));
    }

    @Test
    void testLinkOptionsWithoutDisplayColumnFindRowPastLimitById() {
        long customersDataTableId = workspaceDataTableFacade.createTable(
            "events", null, List.of(new ColumnSpec("name", ColumnType.STRING)), WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long ordersDataTableId = workspaceDataTableFacade.createTable(
            "events_copy", null, List.of(new ColumnSpec("title", ColumnType.STRING)), WORKSPACE_ID,
            DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.addColumn(
            ordersDataTableId,
            new ColumnSpec("customer", ColumnType.LINK, new LinkSpec(customersDataTableId, LinkDeleteRule.BLOCK, null)),
            DEV_ENVIRONMENT_ID);

        List<Long> customerIds = new ArrayList<>();

        for (int index = 1; index <= 150; index++) {
            DataTableRow customer = workspaceDataTableFacade.insertRow(
                customersDataTableId, Map.of("name", "Customer " + index), DEV_ENVIRONMENT_ID);

            customerIds.add(customer.id());
        }

        long targetId = customerIds.get(119);

        assertThat(
            workspaceDataTableFacade.getLinkOptions(
                ordersDataTableId, "customer", String.valueOf(targetId), 20, DEV_ENVIRONMENT_ID))
                    .containsExactly(new DataTableLinkOption(targetId, "#" + targetId));
        assertThat(
            workspaceDataTableFacade.getLinkOptions(
                ordersDataTableId, "customer", "#" + targetId, 20, DEV_ENVIRONMENT_ID))
                    .containsExactly(new DataTableLinkOption(targetId, "#" + targetId));
    }

    @Test
    void testLinkOptionsWithTextDisplayColumnMatchRowIdAndDisplay() {
        long customersDataTableId = workspaceDataTableFacade.createTable(
            "events", null, List.of(new ColumnSpec("name", ColumnType.STRING)), WORKSPACE_ID, DEV_ENVIRONMENT_ID);
        long ordersDataTableId = workspaceDataTableFacade.createTable(
            "events_copy", null, List.of(new ColumnSpec("title", ColumnType.STRING)), WORKSPACE_ID,
            DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.addColumn(
            ordersDataTableId,
            new ColumnSpec("customer", ColumnType.LINK,
                new LinkSpec(customersDataTableId, LinkDeleteRule.BLOCK, "name")),
            DEV_ENVIRONMENT_ID);

        DataTableRow first = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("name", "Alpha"), DEV_ENVIRONMENT_ID);
        DataTableRow second = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("name", "Beta"), DEV_ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(customersDataTableId, Map.of("name", "Gamma"), DEV_ENVIRONMENT_ID);

        DataTableRow fourth = workspaceDataTableFacade.insertRow(
            customersDataTableId, Map.of("name", "Room #" + second.id()), DEV_ENVIRONMENT_ID);

        assertThat(
            workspaceDataTableFacade.getLinkOptions(
                ordersDataTableId, "customer", "#" + second.id(), 20, DEV_ENVIRONMENT_ID))
                    .containsExactly(
                        new DataTableLinkOption(second.id(), "Beta"),
                        new DataTableLinkOption(fourth.id(), "Room #" + second.id()));
        assertThat(
            workspaceDataTableFacade.getLinkOptions(
                ordersDataTableId, "customer", String.valueOf(first.id()), 20, DEV_ENVIRONMENT_ID))
                    .containsExactly(new DataTableLinkOption(first.id(), "Alpha"));
    }

    @Test
    void testLinkOptionsOfANonLinkColumnAreRejected() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "events", null, COLUMN_SPECS, WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThatThrownBy(
            () -> workspaceDataTableFacade.getLinkOptions(dataTableId, "title", null, 20, DEV_ENVIRONMENT_ID))
                .isInstanceOf(DataTableException.class);
    }

    @Test
    void testFileCellTakesNoOtherFile() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "products", null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
            WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        when(dataTableFileStorage.storeFile(anyString(), any())).thenReturn(new FileEntry("photo.jpg", "url"));

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(dataTableId, DEV_ENVIRONMENT_ID, "photo", "photo.jpg", "image/jpeg", true, 7, 9),
            new byte[] {
                1
            });

        DataTableRow dataTableRow = workspaceDataTableFacade.insertRow(
            dataTableId,
            Map.of("title", "Plum", "photo", new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, 9)),
            DEV_ENVIRONMENT_ID);

        Map<?, ?> fileValue = (Map<?, ?>) dataTableRow.values()
            .get("photo");

        long otherFileId = (Long) fileValue.get("id") + 1;

        assertThatThrownBy(
            () -> workspaceDataTableFacade.updateRow(
                dataTableId, dataTableRow.id(), Map.of("photo", otherFileId), DEV_ENVIRONMENT_ID))
                    .isInstanceOf(DataTableColumnException.class)
                    .hasMessage(
                        "Column 'photo' accepts only an uploaded file, the file it already has, or nothing");
        assertThatThrownBy(
            () -> workspaceDataTableFacade.insertRows(
                dataTableId, List.of(new NewRow(Map.of("title", "Fig", "photo", otherFileId), null)),
                CreateStrategy.INSERT, DEV_ENVIRONMENT_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Record 1: Column 'photo' accepts no files here; no record was inserted");

        assertThat(workspaceDataTableFacade.listRows(dataTableId, 10, 0, DEV_ENVIRONMENT_ID))
            .containsExactly(dataTableRow);
    }

    @Test
    void testGetFileContentReturnsTheFileOfTheCell() {
        long dataTableId = createFileTable("products");

        DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);

        List<Integer> activeConnections = new ArrayList<>();
        List<Boolean> activeTransactions = new ArrayList<>();

        doAnswer(invocation -> {
            HikariPoolMXBean hikariPoolMXBean = hikariDataSource.getHikariPoolMXBean();

            activeConnections.add(hikariPoolMXBean.getActiveConnections());
            activeTransactions.add(TransactionSynchronizationManager.isActualTransactionActive());

            return FILE_CONTENT;
        })
            .when(dataTableFileStorage)
            .readFile(anyString(), eq("url"));

        DataTableFileContent dataTableFileContent = workspaceDataTableFacade.getFileContent(
            dataTableId, dataTableRow.id(), "photo", DEV_ENVIRONMENT_ID);

        Map<?, ?> fileValue = (Map<?, ?>) dataTableRow.values()
            .get("photo");

        assertThat(dataTableFileContent.file()).isEqualTo(
            new DataTableFileInfo((Long) fileValue.get("id"), "photo.jpg", "image/jpeg", FILE_CONTENT.length, true));
        assertThat(dataTableFileContent.content()).isEqualTo(FILE_CONTENT);
        assertThat(activeConnections).containsExactly(0);
        assertThat(activeTransactions).containsExactly(false);
    }

    @Test
    void testGetFileContentAnswersEveryMissAlike() {
        long dataTableId = createFileTable("products");
        long otherDataTableId = createFileTable("other_products");

        DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);
        DataTableRow emptyDataTableRow = workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "Fig"), DEV_ENVIRONMENT_ID);

        doReturn(FILE_CONTENT).when(dataTableFileStorage)
            .readFile(anyString(), anyString());

        assertFileNotFound(dataTableId, emptyDataTableRow.id(), "photo", DEV_ENVIRONMENT_ID);
        assertFileNotFound(dataTableId, Long.MAX_VALUE, "photo", DEV_ENVIRONMENT_ID);
        assertFileNotFound(dataTableId, dataTableRow.id(), "title", DEV_ENVIRONMENT_ID);
        assertFileNotFound(dataTableId, dataTableRow.id(), "id", DEV_ENVIRONMENT_ID);
        assertFileNotFound(dataTableId, dataTableRow.id(), "missing", DEV_ENVIRONMENT_ID);
        assertFileNotFound(dataTableId, dataTableRow.id(), "photo", STAGE_ENVIRONMENT_ID);
        assertFileNotFound(otherDataTableId, dataTableRow.id(), "photo", DEV_ENVIRONMENT_ID);
        assertFileNotFound(Long.MAX_VALUE, dataTableRow.id(), "photo", DEV_ENVIRONMENT_ID);

        doAnswer(invocation -> {
            jdbcTemplate.update("UPDATE data_table_file SET state = ?", DataTableFileState.DELETED.ordinal());

            throw new IllegalStateException("Failed to open file url");
        })
            .when(dataTableFileStorage)
            .readFile(anyString(), anyString());

        assertFileNotFound(dataTableId, dataTableRow.id(), "photo", DEV_ENVIRONMENT_ID);
    }

    @Test
    void testGetFileContentOfATableThatIsDroppedMeanwhileIsNotFound() {
        long dataTableId = createFileTable("products");

        DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);

        doAnswer(invocation -> {
            dataTableService.dropTable(dataTableId, DEV_ENVIRONMENT_ID);

            return invocation.callRealMethod();
        })
            .when(dataTableRowService)
            .getRow(dataTableId, dataTableRow.id(), DEV_ENVIRONMENT_ID);

        assertFileNotFound(dataTableId, dataTableRow.id(), "photo", DEV_ENVIRONMENT_ID);
    }

    @Test
    void testGetFileContentOfAColumnThatIsDroppedWhileTheRowIsReadIsNotFound() {
        long dataTableId = createFileTable("products");

        DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);

        doThrow(new BadSqlGrammarException("query", "SELECT photo", new SQLException("column photo does not exist")))
            .when(dataTableRowService)
            .getRow(dataTableId, dataTableRow.id(), DEV_ENVIRONMENT_ID);

        assertFileNotFound(dataTableId, dataTableRow.id(), "photo", DEV_ENVIRONMENT_ID);
    }

    @Test
    void testGetFileContentKeepsOtherErrorsOfTheDatabase() {
        long dataTableId = createFileTable("products");

        DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);

        doThrow(new QueryTimeoutException("Timeout"))
            .when(dataTableRowService)
            .getRow(dataTableId, dataTableRow.id(), DEV_ENVIRONMENT_ID);

        assertThatThrownBy(
            () -> workspaceDataTableFacade.getFileContent(
                dataTableId, dataTableRow.id(), "photo", DEV_ENVIRONMENT_ID))
                    .isInstanceOf(QueryTimeoutException.class);
    }

    @Test
    void testGetFileStorageUsageCountsTheFilesOfTheWorkspaceAndEnvironment() {
        long dataTableId = createFileTable("products");

        insertRowWithPhoto(dataTableId);

        DataTableStorageUsage dataTableStorageUsage = workspaceDataTableFacade.getFileStorageUsage(
            WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(dataTableStorageUsage).isEqualTo(new DataTableStorageUsage(FILE_CONTENT.length, 0, 0.0, true));

        DataTableStorageUsage stageDataTableStorageUsage = workspaceDataTableFacade.getFileStorageUsage(
            WORKSPACE_ID, STAGE_ENVIRONMENT_ID);

        assertThat(stageDataTableStorageUsage.usedBytes()).isZero();

        DataTableStorageUsage secondDataTableStorageUsage = workspaceDataTableFacade.getFileStorageUsage(
            SECOND_WORKSPACE_ID, DEV_ENVIRONMENT_ID);

        assertThat(secondDataTableStorageUsage.usedBytes()).isZero();
    }

    private void assertFileNotFound(long dataTableId, long rowId, String columnName, long environmentId) {
        assertThatThrownBy(
            () -> workspaceDataTableFacade.getFileContent(dataTableId, rowId, columnName, environmentId))
                .isExactlyInstanceOf(NotFoundException.class)
                .hasMessage("The file does not exist")
                .hasNoCause()
                .extracting(throwable -> ((NotFoundException) throwable).getErrorKey())
                .isEqualTo(WorkspaceDataTableErrorType.FILE_NOT_FOUND.getErrorKey());
    }

    private long createFileTable(String name) {
        return workspaceDataTableFacade.createTable(
            name, null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
            WORKSPACE_ID, DEV_ENVIRONMENT_ID);
    }

    private DataTableRow insertRowWithPhoto(long dataTableId) {
        doReturn(new FileEntry("photo.jpg", "url")).when(dataTableFileStorage)
            .storeFile(anyString(), any());

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(dataTableId, DEV_ENVIRONMENT_ID, "photo", "photo.jpg", "image/jpeg", true, 7, 9),
            FILE_CONTENT);

        return workspaceDataTableFacade.insertRow(
            dataTableId,
            Map.of("title", "Plum", "photo", new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, 9)),
            DEV_ENVIRONMENT_ID);
    }

    private void limitStorageToLiveBytesPlus(long headroomBytes) {
        List<String> physicalTableNames = jdbcTemplate.queryForList(
            "SELECT tablename FROM pg_tables WHERE schemaname = current_schema() AND tablename LIKE 'dt\\_%' " +
                "ESCAPE '\\'",
            String.class);

        long liveBytes = physicalTableNames.stream()
            .mapToLong(physicalTableName -> {
                String[] physicalTableNameParts = physicalTableName.split("_", 3);

                return dataTableStorageService.getTableBytes(
                    Long.parseLong(physicalTableNameParts[2]), Long.parseLong(physicalTableNameParts[1]));
            })
            .sum();

        setLimit(liveBytes + headroomBytes);
    }

    private void setLimit(long maxSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        dataTable.setMaxSizeBytes(maxSizeBytes);
    }

    private void dropTestTables() {
        List<DataTable> dataTables = new ArrayList<>(dataTableService.getWorkspaceDataTables(WORKSPACE_ID));

        dataTables.addAll(dataTableService.getWorkspaceDataTables(SECOND_WORKSPACE_ID));

        dataTableService.fetchDataTable(null, "events")
            .ifPresent(dataTables::add);
        dataTableService.fetchDataTable(null, "events_copy")
            .ifPresent(dataTables::add);

        dataTables.sort(Comparator.comparing(DataTable::getId, Comparator.nullsFirst(Comparator.reverseOrder())));

        for (DataTable dataTable : dataTables) {
            dataTableService.dropTable(dataTable.getId(), DEV_ENVIRONMENT_ID);
            dataTableService.dropTable(dataTable.getId(), STAGE_ENVIRONMENT_ID);
        }
    }
}
