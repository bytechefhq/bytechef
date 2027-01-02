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

import static com.bytechef.component.datatable.constant.DataTableConstants.ID;
import static com.bytechef.component.datatable.constant.DataTableConstants.TABLE;
import static com.bytechef.component.datatable.constant.DataTableConstants.VALUES;
import static com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.dynamicProperties;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import static com.bytechef.platform.configuration.domain.Environment.DEVELOPMENT;

import com.bytechef.component.datatable.util.DataTableUtils;
import com.bytechef.component.datatable.util.DataTableUtils.FileColumnField;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.PropertiesFunction;
import com.bytechef.component.definition.Parameters;
import com.bytechef.definition.BaseProperty.ResourceType;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.DataTableWorkspaceResolver;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Update Record: Update values in an existing record
 *
 * @author Ivica Cardic
 */
public class DataTableUpdateRecordAction {

    private final DataTableRowFacade dataTableRowFacade;
    private final DataTableRowService dataTableRowService;
    private final DataTableWorkspaceResolver dataTableWorkspaceResolver;
    private final DataTableService dataTableService;

    @SuppressFBWarnings("EI")
    public static ModifiableActionDefinition of(
        DataTableService dataTableService, DataTableRowFacade dataTableRowFacade,
        DataTableRowService dataTableRowService, DataTableWorkspaceResolver dataTableWorkspaceResolver) {

        return new DataTableUpdateRecordAction(dataTableService, dataTableRowFacade, dataTableRowService,
            dataTableWorkspaceResolver).build();
    }

    private DataTableUpdateRecordAction(
        DataTableService dataTableService, DataTableRowFacade dataTableRowFacade,
        DataTableRowService dataTableRowService, DataTableWorkspaceResolver dataTableWorkspaceResolver) {

        this.dataTableRowFacade = dataTableRowFacade;
        this.dataTableRowService = dataTableRowService;
        this.dataTableService = dataTableService;
        this.dataTableWorkspaceResolver = dataTableWorkspaceResolver;
    }

    private ModifiableActionDefinition build() {
        PropertiesFunction propertiesFunction = DataTableUtils.createDynamicProperties(
            dataTableService, dataTableWorkspaceResolver, true, FileColumnField.REMOVE_FILE);

        return action("updateRecord")
            .title("Update Record")
            .description("Update values in an existing record")
            .properties(
                string(TABLE)
                    .label("Table")
                    .resourceReference(ResourceType.DATA_TABLE)
                    .required(true)
                    .options(DataTableUtils.getActionTableOptions(dataTableService, dataTableWorkspaceResolver)),
                integer(ID)
                    .label("Record ID")
                    .required(true),
                dynamicProperties(VALUES, propertiesFunction)
                    .propertiesLookupDependsOn(TABLE)
                    .required(true))
            .output(this::output)
            .help("", "https://docs.bytechef.io/reference/components/data-table_v1#update-record")
            .perform(this::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private OutputResponse output(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        String name = inputParameters.getRequiredString(TABLE);

        long workspaceId = DataTableUtils.resolveWorkspaceId(dataTableWorkspaceResolver, actionContext);

        DataTableInfo dataTableInfo = DataTableUtils.resolveDataTable(
            dataTableService, workspaceId, name, DEVELOPMENT.ordinal());

        var rowSchema = DataTableUtils.rowObjectSchema(dataTableInfo);

        List<DataTableRow> rows = dataTableRowService.listRows(dataTableInfo.id(), 1, 0, DEVELOPMENT.ordinal());

        if (rows.isEmpty()) {
            return OutputResponse.of(rowSchema);
        }

        DataTableRow firstRow = rows.getFirst();

        Map<String, Object> sampleOutput = DataTableUtils.createSampleOutput(
            dataTableInfo, firstRow.id(), firstRow.values());

        return OutputResponse.of(rowSchema, sampleOutput);
    }

    @SuppressWarnings({
        "unchecked", "PMD.UnusedFormalParameter"
    })
    private Object perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        ActionContextAware actionContextAware = (ActionContextAware) actionContext;

        String name = inputParameters.getRequiredString(TABLE);

        DataTableInfo dataTableInfo = DataTableUtils.resolveDataTable(
            dataTableService, dataTableWorkspaceResolver, actionContext, name);
        long id = inputParameters.getRequiredLong(ID);
        Map<String, Object> values = (Map<String, Object>) inputParameters.getRequired(VALUES, Map.class);

        long environmentId = Objects.requireNonNull(actionContextAware.getEnvironmentId());

        Map<String, Object> updateValues = DataTableUtils.toUpdateValues(
            dataTableInfo, values, () -> dataTableRowService.getRow(dataTableInfo.id(), id, environmentId));

        return DataTableUtils.flattenRow(
            dataTableRowFacade.updateRow(dataTableInfo.id(), id, updateValues, environmentId));
    }
}
