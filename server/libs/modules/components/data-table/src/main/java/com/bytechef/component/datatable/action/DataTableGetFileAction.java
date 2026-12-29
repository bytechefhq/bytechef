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

import static com.bytechef.component.datatable.constant.DataTableConstants.COLUMN;
import static com.bytechef.component.datatable.constant.DataTableConstants.ID;
import static com.bytechef.component.datatable.constant.DataTableConstants.TABLE;
import static com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.datatable.util.DataTableUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.definition.BaseProperty.ResourceType;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.DataTableWorkspaceResolver;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.util.Objects;

/**
 * @author Ivica Cardic
 */
public class DataTableGetFileAction {

    private final DataTableFileFacade dataTableFileFacade;
    private final DataTableRowService dataTableRowService;
    private final DataTableService dataTableService;
    private final DataTableWorkspaceResolver dataTableWorkspaceResolver;

    @SuppressFBWarnings("EI")
    public static ModifiableActionDefinition of(
        DataTableFileFacade dataTableFileFacade, DataTableService dataTableService,
        DataTableRowService dataTableRowService, DataTableWorkspaceResolver dataTableWorkspaceResolver) {

        return new DataTableGetFileAction(
            dataTableFileFacade, dataTableService, dataTableRowService, dataTableWorkspaceResolver).build();
    }

    private DataTableGetFileAction(
        DataTableFileFacade dataTableFileFacade, DataTableService dataTableService,
        DataTableRowService dataTableRowService, DataTableWorkspaceResolver dataTableWorkspaceResolver) {

        this.dataTableFileFacade = dataTableFileFacade;
        this.dataTableRowService = dataTableRowService;
        this.dataTableService = dataTableService;
        this.dataTableWorkspaceResolver = dataTableWorkspaceResolver;
    }

    private ModifiableActionDefinition build() {
        return action("getFile")
            .title("Get File")
            .description("Get the file from a File column of a record, as a file that other steps can use")
            .properties(
                string(TABLE)
                    .label("Table")
                    .resourceReference(ResourceType.DATA_TABLE)
                    .required(true)
                    .options(DataTableUtils.getActionTableOptions(dataTableService, dataTableWorkspaceResolver)),
                integer(ID)
                    .label("Record ID")
                    .required(true),
                string(COLUMN)
                    .label("File Column")
                    .description("The File column to read. Only one file is stored per record.")
                    .required(true)
                    .options(DataTableUtils.getActionFileColumnOptions(dataTableService, dataTableWorkspaceResolver))
                    .optionsLookupDependsOn(TABLE))
            .output(outputSchema(fileEntry().description("The file of the record.")))
            .help("", "https://docs.bytechef.io/reference/components/data-table_v1#get-file")
            .perform(this::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private FileEntry perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        String name = inputParameters.getRequiredString(TABLE);

        DataTableInfo dataTableInfo = DataTableUtils.resolveDataTable(
            dataTableService, dataTableWorkspaceResolver, actionContext, name);

        String fileColumnName = DataTableUtils.getFileColumnName(
            dataTableInfo, inputParameters.getRequiredString(COLUMN));

        ActionContextAware actionContextAware = (ActionContextAware) actionContext;

        long environmentId = Objects.requireNonNull(actionContextAware.getEnvironmentId());
        long id = inputParameters.getRequiredLong(ID);

        DataTableRow dataTableRow = dataTableRowService.getRow(dataTableInfo.id(), id, environmentId);

        if (dataTableRow == null) {
            throw new DataTableException(
                "Record %s not found in data table '%s'".formatted(id, dataTableInfo.name()),
                DataTableErrorType.ROW_NOT_FOUND);
        }

        DataTableFileInfo dataTableFileInfo = DataTableUtils.fetchFileInfo(dataTableRow, fileColumnName)
            .orElseThrow(() -> new DataTableException(
                "Record %s of data table '%s' has no file in column '%s'".formatted(
                    id, dataTableInfo.name(), fileColumnName),
                DataTableErrorType.ROW_VALUE_INVALID));

        DataTableFileContent dataTableFileContent = dataTableFileFacade
            .fetchFileContent(dataTableInfo.id(), environmentId, dataTableFileInfo)
            .orElseThrow(() -> new DataTableException(
                ("The file in column '%s' of record %s was removed or replaced while it was read. Run the step again")
                    .formatted(fileColumnName, id),
                DataTableErrorType.FILE_NOT_READ));

        return actionContext.file(file -> file.storeContent(
            dataTableFileInfo.name(), new ByteArrayInputStream(dataTableFileContent.content())));
    }
}
