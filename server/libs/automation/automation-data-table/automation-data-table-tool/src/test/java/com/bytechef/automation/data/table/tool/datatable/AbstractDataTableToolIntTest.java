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

package com.bytechef.automation.data.table.tool.datatable;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.config.DataTableToolIntTestConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = DataTableToolIntTestConfiguration.class)
abstract class AbstractDataTableToolIntTest {

    protected static final long ENVIRONMENT_ID = 0;
    protected static final long OTHER_ENVIRONMENT_ID = 1;
    protected static final long OTHER_WORKSPACE_ID = 9202;
    protected static final long WORKSPACE_ID = 9201;

    protected final JsonMapper jsonMapper = new JsonMapper();

    @Autowired
    protected ApplicationProperties applicationProperties;

    @Autowired
    protected DataTableFileFacade dataTableFileFacade;

    @Autowired
    protected DataTableFileStorage dataTableFileStorage;

    @Autowired
    protected DataTableService dataTableService;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected WorkspaceDataTableFacade workspaceDataTableFacade;

    private long originalMaxSizeBytes;

    @BeforeEach
    void beforeEachDataTableToolIntTest() {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        originalMaxSizeBytes = dataTable.getMaxSizeBytes();

        dropTestTables();

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);

            jdbcTemplate.update(
                "INSERT INTO workspace " +
                    "(id, name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                    "VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)",
                workspaceId, "data-table-tool-workspace-" + workspaceId);
        }
    }

    @AfterEach
    void afterEachDataTableToolIntTest() {
        setMaxSizeBytes(originalMaxSizeBytes);

        dropTestTables();

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        }
    }

    protected long createTable(String name, List<ColumnSpec> columnSpecs) {
        return workspaceDataTableFacade.createTable(name, null, columnSpecs, WORKSPACE_ID, ENVIRONMENT_ID);
    }

    protected DataTableRow insertRowWithFile(long dataTableId, String columnName) {
        when(dataTableFileStorage.deleteFile(anyString())).thenReturn(true);
        when(dataTableFileStorage.storeFile(anyString(), any())).thenReturn(new FileEntry("photo.jpg", "url"));

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(dataTableId, ENVIRONMENT_ID, columnName, "photo.jpg", "image/jpeg", true, 7, 9),
            new byte[] {
                1
            });

        return workspaceDataTableFacade.insertRow(
            dataTableId, Map.of(columnName, new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, 9)),
            ENVIRONMENT_ID);
    }

    protected List<DataTableRow> listRows(long dataTableId) {
        return workspaceDataTableFacade.listRows(dataTableId, 1_000, 0, ENVIRONMENT_ID);
    }

    protected List<String> listTableNames() {
        List<DataTableInfo> dataTableInfos = workspaceDataTableFacade.listTables(WORKSPACE_ID, ENVIRONMENT_ID);

        return dataTableInfos.stream()
            .map(DataTableInfo::name)
            .toList();
    }

    protected void setMaxSizeBytes(long maxSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        dataTable.setMaxSizeBytes(maxSizeBytes);
    }

    protected static ToolContext toolContext() {
        return toolContext(WORKSPACE_ID, ENVIRONMENT_ID);
    }

    protected static ToolContext toolContext(long workspaceId, long environmentId) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .environmentId(environmentId)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }

    protected static ToolContext workspaceOnlyToolContext() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(WORKSPACE_ID)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }

    private void dropTestTables() {
        List<DataTable> dataTables = new ArrayList<>(dataTableService.getWorkspaceDataTables(WORKSPACE_ID));

        dataTables.addAll(dataTableService.getWorkspaceDataTables(OTHER_WORKSPACE_ID));

        dataTables.sort(Comparator.comparing(DataTable::getId, Comparator.reverseOrder()));

        for (DataTable dataTable : dataTables) {
            dataTableService.dropTable(dataTable.getId(), ENVIRONMENT_ID);
            dataTableService.dropTable(dataTable.getId(), OTHER_ENVIRONMENT_ID);
        }
    }
}
