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

package com.bytechef.component.datatable;

import static com.bytechef.component.datatable.constant.DataTableConstants.DATA_TABLE;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.tool;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.datatable.action.DataTableClearTableAction;
import com.bytechef.component.datatable.action.DataTableCreateRecordsAction;
import com.bytechef.component.datatable.action.DataTableDeleteRecordsAction;
import com.bytechef.component.datatable.action.DataTableFindRecordsAction;
import com.bytechef.component.datatable.action.DataTableGetFileAction;
import com.bytechef.component.datatable.action.DataTableGetRecordAction;
import com.bytechef.component.datatable.action.DataTableUpdateRecordAction;
import com.bytechef.component.datatable.action.DataTableUpdateRecordsAction;
import com.bytechef.component.datatable.trigger.DataTableRecordCreatedTrigger;
import com.bytechef.component.datatable.trigger.DataTableRecordDeletedTrigger;
import com.bytechef.component.datatable.trigger.DataTableRecordUpdatedTrigger;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.platform.component.definition.AbstractComponentDefinitionWrapper;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.DataTableWorkspaceResolver;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import org.springframework.stereotype.Component;

/**
 * Data Table component providing actions and triggers for table row events.
 *
 * @author Ivica Cardic
 */
@Component(DATA_TABLE + "_v1_ComponentHandler")
public class DataTableComponentHandler implements ComponentHandler {

    private final ComponentDefinition componentDefinition;

    public DataTableComponentHandler(
        DataTableService dataTableService, DataTableRowFacade dataTableRowFacade,
        DataTableRowService dataTableRowService, DataTableWebhookService dataTableWebhookService,
        DataTableWorkspaceResolver dataTableWorkspaceResolver, DataTableFileFacade dataTableFileFacade) {

        this.componentDefinition = new DataTableComponentDefinitionImpl(
            dataTableService, dataTableRowFacade, dataTableRowService, dataTableWebhookService,
            dataTableWorkspaceResolver, dataTableFileFacade);
    }

    @Override
    public ComponentDefinition getDefinition() {
        return componentDefinition;
    }

    private static class DataTableComponentDefinitionImpl extends AbstractComponentDefinitionWrapper {

        public DataTableComponentDefinitionImpl(
            DataTableService dataTableService, DataTableRowFacade dataTableRowFacade,
            DataTableRowService dataTableRowService, DataTableWebhookService dataTableWebhookService,
            DataTableWorkspaceResolver dataTableWorkspaceResolver, DataTableFileFacade dataTableFileFacade) {

            super(
                buildDefinition(
                    dataTableService, dataTableRowFacade, dataTableRowService, dataTableWebhookService,
                    dataTableWorkspaceResolver, dataTableFileFacade));
        }

        private static ComponentDefinition buildDefinition(
            DataTableService dataTableService, DataTableRowFacade dataTableRowFacade,
            DataTableRowService dataTableRowService, DataTableWebhookService dataTableWebhookService,
            DataTableWorkspaceResolver dataTableWorkspaceResolver, DataTableFileFacade dataTableFileFacade) {

            ActionDefinition createRecordsAction = DataTableCreateRecordsAction.of(
                dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);
            ActionDefinition deleteRecordsAction = DataTableDeleteRecordsAction.of(
                dataTableService, dataTableRowService, dataTableWorkspaceResolver);
            ActionDefinition updateRecordAction = DataTableUpdateRecordAction.of(
                dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);
            ActionDefinition updateRecordsAction = DataTableUpdateRecordsAction.of(
                dataTableService, dataTableRowFacade, dataTableRowService, dataTableWorkspaceResolver);
            ActionDefinition getRecordAction = DataTableGetRecordAction.of(
                dataTableService, dataTableRowService, dataTableWorkspaceResolver);
            ActionDefinition getFileAction = DataTableGetFileAction.of(
                dataTableFileFacade, dataTableService, dataTableRowService, dataTableWorkspaceResolver);
            ActionDefinition findRecordsAction = DataTableFindRecordsAction.of(
                dataTableService, dataTableRowService, dataTableWorkspaceResolver);
            ActionDefinition clearTableAction = DataTableClearTableAction.of(
                dataTableService, dataTableRowService, dataTableWorkspaceResolver);

            return component(DATA_TABLE)
                .title("Data Table")
                .description("Work with ByteChef Data Tables and react to row changes.")
                .icon("path:assets/data-table.svg")
                .categories(ComponentCategory.HELPERS)
                .actions(
                    createRecordsAction,
                    deleteRecordsAction,
                    updateRecordAction,
                    updateRecordsAction,
                    getRecordAction,
                    getFileAction,
                    findRecordsAction,
                    clearTableAction)
                .clusterElements(
                    tool(createRecordsAction),
                    tool(deleteRecordsAction),
                    tool(updateRecordAction),
                    tool(updateRecordsAction),
                    tool(getRecordAction),
                    tool(getFileAction),
                    tool(findRecordsAction),
                    tool(clearTableAction))
                .triggers(
                    DataTableRecordCreatedTrigger.of(
                        dataTableRowService, dataTableService, dataTableWebhookService, dataTableWorkspaceResolver),
                    DataTableRecordUpdatedTrigger.of(
                        dataTableRowService, dataTableService, dataTableWebhookService, dataTableWorkspaceResolver),
                    DataTableRecordDeletedTrigger.of(
                        dataTableRowService, dataTableService, dataTableWebhookService, dataTableWorkspaceResolver));
        }
    }
}
