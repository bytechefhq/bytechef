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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.data.table.config.AutomationDataTableIntTestConfiguration;
import com.bytechef.ee.platform.audit.aspect.AuditAspect;
import com.bytechef.ee.platform.audit.aspect.AuditCaptureAspect;
import com.bytechef.ee.platform.audit.aspect.AuditMapperResolver;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.audit.service.AuditEventServiceImpl;
import com.bytechef.exception.NotFoundException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.audit.DataTableAuditEvents;
import com.bytechef.platform.data.table.audit.DataTableAuditMapper;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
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
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationDataTableIntTestConfiguration.class, WorkspaceDataTableFacadeAuditIntTest.AuditConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "bytechef.audit.enabled=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = ProjectOwnershipService.class)
class WorkspaceDataTableFacadeAuditIntTest {

    private static final String ADMIN_LOGIN = "admin";
    private static final List<ColumnSpec> COLUMN_SPECS = List.of(new ColumnSpec("title", ColumnType.STRING));
    private static final long ENVIRONMENT_ID = 0;
    private static final byte[] FILE_CONTENT = {
        1, 2, 3
    };
    private static final String FILE_NAME = "secret-invoice.jpg";
    private static final long OTHER_ENVIRONMENT_ID = 1;
    private static final String STORAGE_URL = "file://secret-place";
    private static final long WORKSPACE_ID = 9101;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileStorage dataTableFileStorage;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    @BeforeEach
    void beforeEach() {
        dropTestTables();

        jdbcTemplate.update(
            "INSERT INTO workspace " +
                "(id, name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)",
            WORKSPACE_ID, "data-table-audit-workspace");

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken(ADMIN_LOGIN, "n/a", List.of()));

        persistenceAuditEventRepository.deleteAll();
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        dropTestTables();

        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", WORKSPACE_ID);

        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    void testCreateTableRecordsTheTableAndWorkspace() {
        workspaceDataTableFacade.createTable("audited", null, COLUMN_SPECS, WORKSPACE_ID, ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_CREATED);

        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo(ADMIN_LOGIN);
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("name", "audited")
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testCreateOfAnExistingTableRecordsAnError() {
        workspaceDataTableFacade.createTable("audited", null, COLUMN_SPECS, WORKSPACE_ID, ENVIRONMENT_ID);

        persistenceAuditEventRepository.deleteAll();

        assertThatThrownBy(
            () -> workspaceDataTableFacade.createTable("audited", null, COLUMN_SPECS, WORKSPACE_ID, ENVIRONMENT_ID))
                .isInstanceOf(DataTableException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_CREATED);

        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", DataTableException.class.getName())
            .containsEntry("name", "audited")
            .containsEntry("workspaceId", String.valueOf(WORKSPACE_ID))
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID));
    }

    @Test
    void testDuplicateTableRecordsTheSourceTableAndNewName() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "audited", null, COLUMN_SPECS, WORKSPACE_ID, ENVIRONMENT_ID);

        persistenceAuditEventRepository.deleteAll();

        workspaceDataTableFacade.duplicateTable(dataTableId, "audited_copy", ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_DUPLICATED);

        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("sourceDataTableId", String.valueOf(dataTableId))
            .containsEntry("newName", "audited_copy")
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testDuplicateOfAnUnknownTableRecordsAnError() {
        assertThatThrownBy(
            () -> workspaceDataTableFacade.duplicateTable(Long.MAX_VALUE, "audited_copy", ENVIRONMENT_ID))
                .isInstanceOf(DataTableException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_DUPLICATED);

        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", DataTableException.class.getName())
            .containsEntry("sourceDataTableId", String.valueOf(Long.MAX_VALUE))
            .containsEntry("newName", "audited_copy")
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID));
    }

    @Test
    void testAddColumnRecordsTheColumn() {
        long dataTableId = createAuditedTable();

        workspaceDataTableFacade.addColumn(dataTableId, new ColumnSpec("amount", ColumnType.NUMBER), ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_COLUMN_ADDED);

        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo(ADMIN_LOGIN);
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("columnName", "amount")
            .containsEntry("columnType", ColumnType.NUMBER.name())
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testAddColumnToAnUnknownTableRecordsAnError() {
        ColumnSpec columnSpec = new ColumnSpec("amount", ColumnType.NUMBER);

        assertThatThrownBy(() -> workspaceDataTableFacade.addColumn(Long.MAX_VALUE, columnSpec, ENVIRONMENT_ID))
            .isInstanceOf(DataTableException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_COLUMN_ADDED);

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", DataTableException.class.getName())
            .containsEntry("dataTableId", String.valueOf(Long.MAX_VALUE))
            .containsEntry("columnName", "amount")
            .containsEntry("columnType", ColumnType.NUMBER.name())
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID));
    }

    @Test
    void testChangeColumnTypeRecordsTheNewType() {
        long dataTableId = createAuditedTable();

        workspaceDataTableFacade.changeColumnType(dataTableId, "title", ColumnType.INTEGER, ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(
            DataTableAuditEvents.DATA_TABLE_COLUMN_TYPE_CHANGED);

        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("columnName", "title")
            .containsEntry("columnType", ColumnType.INTEGER.name())
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testChangeLinkColumnRecordsTheNewLink() {
        long targetDataTableId = workspaceDataTableFacade.createTable(
            "audited_target", null, List.of(new ColumnSpec("name", ColumnType.STRING)), WORKSPACE_ID, ENVIRONMENT_ID);
        long dataTableId = createAuditedTable();

        workspaceDataTableFacade.addColumn(
            dataTableId,
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, null)),
            ENVIRONMENT_ID);

        workspaceDataTableFacade.changeLinkColumn(
            dataTableId, "target", new LinkSpec(targetDataTableId, LinkDeleteRule.CLEAR, null), ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(
            DataTableAuditEvents.DATA_TABLE_COLUMN_LINK_CHANGED);

        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("columnName", "target")
            .containsEntry("targetDataTableId", String.valueOf(targetDataTableId))
            .containsEntry("onDelete", LinkDeleteRule.CLEAR.name())
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");

        workspaceDataTableFacade.removeColumn(dataTableId, "target", ENVIRONMENT_ID);
    }

    @Test
    void testDropTableRecordsTheTable() {
        long dataTableId = createAuditedTable();

        boolean dropped = workspaceDataTableFacade.dropTable(dataTableId, ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_DELETED);

        assertThat(dropped).isTrue();
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testDropOfATableMissingFromTheEnvironmentIsNotRecorded() {
        long dataTableId = createAuditedTable();

        boolean dropped = workspaceDataTableFacade.dropTable(dataTableId, OTHER_ENVIRONMENT_ID);

        assertThat(dropped).isFalse();
        assertThat(findEventTypes()).doesNotContain(DataTableAuditEvents.DATA_TABLE_DELETED);
    }

    @Test
    void testDropOfAMissingTableIsNotRecorded() {
        boolean dropped = workspaceDataTableFacade.dropTable(Long.MAX_VALUE, ENVIRONMENT_ID);

        assertThat(dropped).isFalse();
        assertThat(findEventTypes()).doesNotContain(DataTableAuditEvents.DATA_TABLE_DELETED);
    }

    @Test
    void testRemoveColumnRecordsTheColumn() {
        long dataTableId = createAuditedTable();

        workspaceDataTableFacade.removeColumn(dataTableId, "title", ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_COLUMN_REMOVED);

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("columnName", "title")
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testRenameColumnRecordsBothColumnNames() {
        long dataTableId = createAuditedTable();

        workspaceDataTableFacade.renameColumn(dataTableId, "title", "headline", ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_COLUMN_RENAMED);

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("fromColumnName", "title")
            .containsEntry("toColumnName", "headline")
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testRenameTableRecordsTheNewName() {
        long dataTableId = createAuditedTable();

        workspaceDataTableFacade.renameTable(dataTableId, "audited_renamed");

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_RENAMED);

        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("newName", "audited_renamed")
            .doesNotContainKeys("dataError", "errorClass");
    }

    @Test
    void testRenameOfAnUnknownTableRecordsAnError() {
        assertThatThrownBy(() -> workspaceDataTableFacade.renameTable(Long.MAX_VALUE, "audited_renamed"))
            .isInstanceOf(DataTableException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_RENAMED);

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", DataTableException.class.getName())
            .containsEntry("dataTableId", String.valueOf(Long.MAX_VALUE))
            .containsEntry("newName", "audited_renamed");
    }

    @Test
    void testExportCsvRecordsTheTableWithoutItsRows() {
        long dataTableId = createAuditedTable();

        workspaceDataTableFacade.importCsv(dataTableId, "title\nconfidential title\n", ENVIRONMENT_ID);

        String csv = workspaceDataTableFacade.exportCsv(dataTableId, ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_EXPORTED);

        assertThat(csv).contains("confidential title");
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainValue("confidential title")
            .doesNotContainKeys("dataError", "errorClass");
        assertThat(findEventTypes()).containsExactly(DataTableAuditEvents.DATA_TABLE_EXPORTED);
    }

    @Test
    void testExportOfAnUnknownTableRecordsAnError() {
        assertThatThrownBy(() -> workspaceDataTableFacade.exportCsv(Long.MAX_VALUE, ENVIRONMENT_ID))
            .isInstanceOf(IllegalArgumentException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_EXPORTED);

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", IllegalArgumentException.class.getName())
            .containsEntry("dataTableId", String.valueOf(Long.MAX_VALUE));
    }

    @Test
    void testGetFileContentRecordsTheCellWithoutTheFileName() {
        long dataTableId = createAuditedFileTable();

        DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);

        workspaceDataTableFacade.getFileContent(dataTableId, dataTableRow.id(), "photo", ENVIRONMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_FILE_DOWNLOADED);

        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo(ADMIN_LOGIN);
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("rowId", String.valueOf(dataTableRow.id()))
            .containsEntry("columnName", "photo")
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
            .doesNotContainKeys("dataError", "errorClass")
            .doesNotContainValue(FILE_NAME)
            .doesNotContainValue(STORAGE_URL);
        assertThat(findEventTypes()).containsExactly(DataTableAuditEvents.DATA_TABLE_FILE_DOWNLOADED);
    }

    @Test
    void testGetFileContentOfAnEmptyCellRecordsAnError() {
        long dataTableId = createAuditedFileTable();

        assertThatThrownBy(() -> workspaceDataTableFacade.getFileContent(dataTableId, 1, "photo", ENVIRONMENT_ID))
            .isInstanceOf(NotFoundException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent(DataTableAuditEvents.DATA_TABLE_FILE_DOWNLOADED);

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", NotFoundException.class.getName())
            .containsEntry("dataTableId", String.valueOf(dataTableId))
            .containsEntry("rowId", "1")
            .containsEntry("columnName", "photo")
            .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID));
    }

    private long createAuditedFileTable() {
        long dataTableId = dataTableService.createTable(
            WORKSPACE_ID, "audited", null, List.of(new ColumnSpec("photo", ColumnType.FILE)), ENVIRONMENT_ID);

        persistenceAuditEventRepository.deleteAll();

        return dataTableId;
    }

    private DataTableRow insertRowWithPhoto(long dataTableId) {
        doReturn(new FileEntry("stored", STORAGE_URL)).when(dataTableFileStorage)
            .storeFile(anyString(), any());
        doReturn(FILE_CONTENT).when(dataTableFileStorage)
            .readFile(anyString(), eq(STORAGE_URL));

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(dataTableId, ENVIRONMENT_ID, "photo", FILE_NAME, "image/jpeg", true, 7, 9),
            FILE_CONTENT);

        return dataTableRowService.insertRow(
            dataTableId, Map.of("photo", new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, 9)),
            ENVIRONMENT_ID);
    }

    private long createAuditedTable() {
        long dataTableId = workspaceDataTableFacade.createTable(
            "audited", null, COLUMN_SPECS, WORKSPACE_ID, ENVIRONMENT_ID);

        persistenceAuditEventRepository.deleteAll();

        return dataTableId;
    }

    private void dropTestTables() {
        for (DataTable dataTable : dataTableService.getWorkspaceDataTables(WORKSPACE_ID)) {
            dataTableService.dropTable(dataTable.getId(), ENVIRONMENT_ID);
        }
    }

    private List<String> findEventTypes() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        return page.getContent()
            .stream()
            .map(PersistentAuditEvent::getEventType)
            .toList();
    }

    private PersistentAuditEvent findSingleEvent(String eventType) {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent()
            .stream()
            .filter(persistentAuditEvent -> eventType.equals(persistentAuditEvent.getEventType()))
            .toList();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    @Nested
    @ContextConfiguration(classes = PreAuthorizeEnforcement.MethodSecurityConfiguration.class)
    class PreAuthorizeEnforcement {

        private static final String DATA_TABLE_VIEW = "DATA_TABLE_VIEW";

        @Autowired
        private PermissionService permissionService;

        @BeforeEach
        void beforeEach() {
            reset(permissionService);
        }

        @Test
        void testGetFileContentIsAllowedForAViewerOfTheTable() {
            long dataTableId = createAuditedFileTable();

            DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);

            when(permissionService.hasResourceScopeInEnvironment(
                dataTableId, "DataTable", DATA_TABLE_VIEW, Environment.DEVELOPMENT)).thenReturn(true);

            DataTableFileContent dataTableFileContent = workspaceDataTableFacade.getFileContent(
                dataTableId, dataTableRow.id(), "photo", ENVIRONMENT_ID);

            assertThat(dataTableFileContent.content()).isEqualTo(FILE_CONTENT);
        }

        @Test
        void testGetFileContentIsRefusedForAViewerOfAnotherTableAndRecorded() {
            long dataTableId = createAuditedFileTable();

            DataTableRow dataTableRow = insertRowWithPhoto(dataTableId);

            when(permissionService.hasResourceScopeInEnvironment(
                dataTableId + 1, "DataTable", DATA_TABLE_VIEW, Environment.DEVELOPMENT)).thenReturn(true);

            clearInvocations(dataTableFileStorage);

            assertThatThrownBy(
                () -> workspaceDataTableFacade.getFileContent(
                    dataTableId, dataTableRow.id(), "photo", ENVIRONMENT_ID))
                        .isInstanceOf(AccessDeniedException.class);

            verifyNoInteractions(dataTableFileStorage);

            PersistentAuditEvent persistentAuditEvent = findSingleEvent(
                DataTableAuditEvents.DATA_TABLE_FILE_DOWNLOADED);

            assertThat(persistentAuditEvent.getData())
                .containsEntry("result", "DENIED")
                .containsEntry("dataTableId", String.valueOf(dataTableId))
                .containsEntry("rowId", String.valueOf(dataTableRow.id()))
                .containsEntry("columnName", "photo")
                .containsEntry("environmentId", String.valueOf(ENVIRONMENT_ID))
                .doesNotContainValue(FILE_NAME);
        }

        @Test
        void testGetFileStorageUsageIsRefusedForAViewerOfAnotherWorkspace() {
            when(permissionService.hasWorkspaceScope(
                WORKSPACE_ID + 1, DATA_TABLE_VIEW, Environment.DEVELOPMENT)).thenReturn(true);

            assertThatThrownBy(() -> workspaceDataTableFacade.getFileStorageUsage(WORKSPACE_ID, ENVIRONMENT_ID))
                .isInstanceOf(AccessDeniedException.class);

            when(permissionService.hasWorkspaceScope(
                WORKSPACE_ID, DATA_TABLE_VIEW, Environment.DEVELOPMENT)).thenReturn(true);

            DataTableStorageUsage dataTableStorageUsage = workspaceDataTableFacade.getFileStorageUsage(
                WORKSPACE_ID, ENVIRONMENT_ID);

            assertThat(dataTableStorageUsage.usedBytes()).isZero();
        }

        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        static class MethodSecurityConfiguration {

            @Bean("permissionService")
            PermissionService permissionService() {
                return mock(PermissionService.class);
            }
        }
    }

    @Configuration
    @Import({
        AuditAspect.class, AuditCaptureAspect.class, AuditEventServiceImpl.class, AuditMapperResolver.class,
        DataTableAuditMapper.class
    })
    static class AuditConfiguration {
    }
}
