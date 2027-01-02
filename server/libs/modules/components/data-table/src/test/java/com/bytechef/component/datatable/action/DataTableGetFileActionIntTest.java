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

package com.bytechef.component.datatable.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.test.ComponentJobTestExecutor;
import com.bytechef.platform.component.test.annotation.ComponentIntTest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableWorkspaceResolver;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@ComponentIntTest
class DataTableGetFileActionIntTest {

    private static final byte[] CONTENT = {
        0, 1, -1, -128, 127, 10, 13
    };
    private static final long DATA_TABLE_ID = AbstractDataTableActionTest.DATA_TABLE_ID;
    private static final Base64.Encoder ENCODER = Base64.getEncoder();
    private static final long ENVIRONMENT_ID = AbstractDataTableActionTest.ENVIRONMENT_ID;
    private static final DataTableFileInfo FILE_INFO = new DataTableFileInfo(
        5, "photo.jpg", "image/jpeg", CONTENT.length, true);
    private static final long RECORD_ID = 12;
    private static final String TABLE_NAME = AbstractDataTableActionTest.TABLE_NAME;
    private static final long WORKSPACE_ID = AbstractDataTableActionTest.WORKSPACE_ID;

    @Autowired
    private ComponentJobTestExecutor componentJobTestExecutor;

    @Autowired
    private ContextFactory contextFactory;

    @Autowired
    private ObjectMapper objectMapper;

    private final DataTableFileFacade dataTableFileFacade = mock(DataTableFileFacade.class);
    private final DataTableRowService dataTableRowService = mock(DataTableRowService.class);
    private final DataTableService dataTableService = mock(DataTableService.class);
    private final DataTableWorkspaceResolver dataTableWorkspaceResolver = mock(DataTableWorkspaceResolver.class);

    @BeforeEach
    void beforeEach() {
        MapUtils.setObjectMapper(objectMapper);
    }

    @Test
    void testNextStepReadsTheFile() {
        when(dataTableWorkspaceResolver.resolveByWorkflowId(AbstractDataTableActionTest.WORKFLOW_ID))
            .thenReturn(OptionalLong.of(WORKSPACE_ID));
        when(dataTableService.fetchDataTable(WORKSPACE_ID, TABLE_NAME))
            .thenReturn(Optional.of(new DataTable(DATA_TABLE_ID, TABLE_NAME)));
        when(dataTableService.fetchDataTableInfo(DATA_TABLE_ID, ENVIRONMENT_ID))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        DATA_TABLE_ID, TABLE_NAME, WORKSPACE_ID, null,
                        List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
                        Instant.EPOCH)));
        when(dataTableRowService.getRow(DATA_TABLE_ID, RECORD_ID, ENVIRONMENT_ID))
            .thenReturn(
                new DataTableRow(
                    RECORD_ID,
                    Map.of(
                        "photo",
                        Map.of(
                            "id", 5L, "name", "photo.jpg", "size", (long) CONTENT.length, "type", "image/jpeg",
                            "isPicture", true))));
        when(dataTableFileFacade.fetchFileContent(DATA_TABLE_ID, ENVIRONMENT_ID, FILE_INFO))
            .thenReturn(Optional.of(new DataTableFileContent(FILE_INFO, CONTENT)));

        ModifiableActionDefinition actionDefinition = DataTableGetFileAction.of(
            dataTableFileFacade, dataTableService, dataTableRowService, dataTableWorkspaceResolver);
        List<FileEntry> readFileEntries = new ArrayList<>();
        List<byte[]> readContents = new ArrayList<>();

        Job job = componentJobTestExecutor.execute(
            ENCODER.encodeToString("data-table_v1_get_file".getBytes(StandardCharsets.UTF_8)),
            Map.of("recordId", 12, "columnName", "photo"),
            Map.of(
                "dataTable/v1/getFile", createGetFileTaskHandler(actionDefinition),
                "fileReader/v1/read", createReadTaskHandler(readFileEntries, readContents)));

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);
        assertThat(readContents).containsExactly(CONTENT);
        assertThat(readFileEntries).singleElement()
            .satisfies(fileEntry -> {
                assertThat(fileEntry.getName()).isEqualTo("photo.jpg");
                assertThat(fileEntry.getExtension()).isEqualTo("jpg");
                assertThat(fileEntry.getMimeType()).isEqualTo("image/jpeg");
            });

        verify(dataTableFileFacade).fetchFileContent(DATA_TABLE_ID, ENVIRONMENT_ID, FILE_INFO);
    }

    private ActionContext createActionContext(String componentName, String actionName) {
        return contextFactory.createActionContext(
            componentName, 1, actionName, null, null, null, null, AbstractDataTableActionTest.WORKFLOW_ID, null,
            ENVIRONMENT_ID, PlatformType.AUTOMATION, false);
    }

    private TaskHandler<?> createGetFileTaskHandler(ModifiableActionDefinition actionDefinition) {
        return (TaskExecution taskExecution) -> {
            PerformFunction performFunction = (PerformFunction) actionDefinition.getPerform()
                .orElseThrow();

            try {
                return performFunction.apply(
                    ParametersFactory.create(taskExecution.getParameters()), ParametersFactory.create(Map.of()),
                    createActionContext("dataTable", "getFile"));
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        };
    }

    private TaskHandler<?> createReadTaskHandler(List<FileEntry> readFileEntries, List<byte[]> readContents) {
        return (TaskExecution taskExecution) -> {
            Parameters parameters = ParametersFactory.create(taskExecution.getParameters());

            FileEntry fileEntry = parameters.getRequiredFileEntry("file");
            ActionContext actionContext = createActionContext("fileReader", "read");

            byte[] content = actionContext.file(file -> file.readAllBytes(fileEntry));

            readFileEntries.add(fileEntry);
            readContents.add(content);

            return content.length;
        };
    }
}
