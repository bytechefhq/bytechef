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

package com.bytechef.cli.command.automation;

import com.bytechef.cli.client.automationapp.ApiException;
import com.bytechef.cli.client.automationapp.model.AppConfirmedNeedModel;
import com.bytechef.cli.client.automationapp.model.AppConfirmedNeedsModel;
import com.bytechef.cli.client.automationapp.model.AppDraftModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceModel;
import com.bytechef.cli.client.automationapp.model.AppMissingNeedModel;
import com.bytechef.cli.client.automationapp.model.AppNeedKindModel;
import com.bytechef.cli.client.automationapp.model.AppNeedsModel;
import com.bytechef.cli.client.automationapp.model.AppPreviewModel;
import com.bytechef.cli.client.automationapp.model.AppTableNeedModel;
import com.bytechef.cli.client.automationdatatable.model.DataTableModel;
import com.bytechef.cli.core.config.CliConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
final class AppTableStatuses {

    private static final String LINK_MOVED =
        "A link column no longer links to the table it was confirmed for. If it links to a table with another name, or "
            + "to none, change the app first. Otherwise connect the table again.";
    private static final String NOT_CONNECTED = "No data table is connected.";

    private AppTableStatuses() {
    }

    static List<DataTableStatus> read(
        CliConfig config, long appId, AppInstanceModel appInstanceModel, PrintStream err) throws ApiException {

        List<TableFilling> tableFillings;

        try {
            tableFillings = appInstanceModel.getProjectDeploymentId() == null
                ? readPreviewFillings(config, appId) : readDeployedFillings(config, appInstanceModel);
        } catch (ApiException exception) {
            if (exception.getCode() != 403) {
                throw exception;
            }

            err.println(
                "Notice: data tables are not shown: your role may not see what fills the needs of this app "
                    + "(HTTP 403).");

            return null;
        }

        boolean connected = tableFillings.stream()
            .anyMatch(tableFilling -> tableFilling.dataTableId() != null);

        Map<Long, String> dataTableNames = connected
            ? readDataTableNames(
                config,
                AppCommandSupport.required(appInstanceModel.getWorkspaceId(), "the workspace of the app instance"), err)
            : null;

        return tableFillings.stream()
            .sorted(Comparator.comparing(TableFilling::key))
            .map(tableFilling -> toDataTableStatus(tableFilling, appInstanceModel, dataTableNames))
            .toList();
    }

    static List<AppTableNeedModel> getDescribedNeeds(CliConfig config, AppConfirmedNeedModel tableRow) {
        List<Map<String, Object>> liveNeeds = AppCommandSupport.nullToEmpty(tableRow.getLiveNeeds());

        return liveNeeds.isEmpty() ? List.of(toTableNeed(config, tableRow.getNeed()))
            : liveNeeds.stream()
                .map(liveNeed -> toTableNeed(config, liveNeed))
                .toList();
    }

    private static AppTableNeedModel toTableNeed(CliConfig config, Map<String, Object> need) {
        ObjectMapper objectMapper = AutomationClientFactory.appApiClient(config)
            .getObjectMapper();

        return need == null ? new AppTableNeedModel() : objectMapper.convertValue(need, AppTableNeedModel.class);
    }

    static List<AppConfirmedNeedModel> getTableRows(AppConfirmedNeedsModel appConfirmedNeedsModel) {
        List<AppConfirmedNeedModel> needs = appConfirmedNeedsModel == null ? null : appConfirmedNeedsModel.getNeeds();

        return needs == null ? List.of()
            : needs.stream()
                .filter(need -> need.getKind() == AppNeedKindModel.TABLE)
                .toList();
    }

    private static List<AppConfirmedNeedModel> getUsedTableRows(AppConfirmedNeedsModel appConfirmedNeedsModel) {
        return getTableRows(appConfirmedNeedsModel).stream()
            .filter(need -> Boolean.TRUE.equals(need.getUsedByLiveVersion()))
            .toList();
    }

    private static List<TableFilling> readDeployedFillings(CliConfig config, AppInstanceModel appInstanceModel)
        throws ApiException {

        long appInstanceId = AppCommandSupport.required(appInstanceModel.getId(), "the id of the app instance");

        List<AppConfirmedNeedModel> usedTableRows = getUsedTableRows(
            AutomationClientFactory.appNeedApi(config)
                .getAppConfirmedNeeds(appInstanceId, null));

        List<AppMissingNeedModel> missingTables = readMissingTables(config, appInstanceId, appInstanceModel);
        Set<String> movedKeys = new HashSet<>();
        List<TableFilling> tableFillings = new ArrayList<>();

        for (AppMissingNeedModel missingTable : missingTables) {
            if (missingTable.getLinkColumn() == null) {
                tableFillings.add(
                    new TableFilling(
                        missingTable.getKey(), List.of(toTableNeed(config, missingTable.getNeed())), null,
                        NOT_CONNECTED));
            } else {
                movedKeys.add(missingTable.getKey());
            }
        }

        for (AppConfirmedNeedModel usedTableRow : usedTableRows) {
            String key = usedTableRow.getKey();

            tableFillings.add(
                new TableFilling(
                    key, getDescribedNeeds(config, usedTableRow), usedTableRow.getFillingId(),
                    movedKeys.contains(key) ? LINK_MOVED : null));
        }

        return tableFillings;
    }

    private static List<AppMissingNeedModel> readMissingTables(
        CliConfig config, long appInstanceId, AppInstanceModel appInstanceModel) throws ApiException {

        Integer projectVersion = appInstanceModel.getProjectVersion();

        if (!Boolean.TRUE.equals(appInstanceModel.getInVersion()) || projectVersion == null) {
            return List.of();
        }

        List<AppMissingNeedModel> missingNeeds = AutomationClientFactory.appNeedApi(config)
            .getAppMissingNeeds(appInstanceId, projectVersion, null);

        return missingNeeds == null ? List.of()
            : missingNeeds.stream()
                .filter(missingNeed -> missingNeed.getKind() == AppNeedKindModel.TABLE)
                .toList();
    }

    private static List<TableFilling> readPreviewFillings(CliConfig config, long appId) throws ApiException {
        AppDraftModel appDraftModel = AppCommandSupport.required(
            AutomationClientFactory.appDraftApi(config)
                .getAppDraft(appId, null),
            "the draft of app " + appId);
        AppNeedsModel acceptedNeeds = appDraftModel.getAcceptedNeeds();

        Map<String, AppTableNeedModel> acceptedTables = acceptedNeeds == null ? null : acceptedNeeds.getTables();

        if (acceptedTables == null || acceptedTables.isEmpty()) {
            return List.of();
        }

        AppPreviewModel appPreviewModel = AppCommandSupport.required(
            AutomationClientFactory.appPreviewApi(config)
                .getAppPreview(appId, null),
            "the preview of app " + appId);
        List<String> missingNeeds = AppCommandSupport.nullToEmpty(appPreviewModel.getMissingNeeds());
        List<AppConfirmedNeedModel> usedTableRows = getUsedTableRows(appPreviewModel.getChoices());
        List<TableFilling> tableFillings = new ArrayList<>();

        for (Map.Entry<String, AppTableNeedModel> entry : acceptedTables.entrySet()) {
            String key = entry.getKey();

            Optional<Long> dataTableId = usedTableRows.stream()
                .filter(usedTableRow -> key.equals(usedTableRow.getKey()))
                .map(AppConfirmedNeedModel::getFillingId)
                .findFirst();

            String problem = dataTableId.isEmpty() ? NOT_CONNECTED : null;

            if (dataTableId.isPresent() && missingNeeds.contains("table " + key)) {
                problem = LINK_MOVED;
            }

            tableFillings.add(new TableFilling(key, List.of(entry.getValue()), dataTableId.orElse(null), problem));
        }

        return tableFillings;
    }

    private static Map<Long, String> readDataTableNames(CliConfig config, long workspaceId, PrintStream err) {
        Map<Long, String> dataTableNames = new HashMap<>();

        try {
            for (DataTableModel dataTableModel : AppCommandSupport.required(
                AutomationClientFactory.dataTableApi(config)
                    .listDataTables(workspaceId, null, null),
                "the data tables")) {

                dataTableNames.put(dataTableModel.getId(), dataTableModel.getName());
            }
        } catch (com.bytechef.cli.client.automationdatatable.ApiException exception) {
            if (exception.getCode() != 403) {
                throw AutomationClientFactory.toCliException(exception);
            }

            err.println(
                "Notice: the names of the data tables, and whether they still exist, are not shown: your role may not "
                    + "see the data tables of the workspace (HTTP 403).");

            return null;
        }

        return dataTableNames;
    }

    private static DataTableStatus toDataTableStatus(
        TableFilling tableFilling, AppInstanceModel appInstanceModel, Map<Long, String> dataTableNames) {

        List<AppTableNeedModel> needs = tableFilling.needs();
        AppTableNeedModel firstNeed = needs.getFirst();
        Long dataTableId = tableFilling.dataTableId();
        boolean checked = dataTableId == null || dataTableNames != null;
        String dataTableName = dataTableId != null && checked ? dataTableNames.get(dataTableId) : null;
        String problem = tableFilling.problem();

        if (dataTableId != null && checked && dataTableName == null) {
            problem = "Data table " + dataTableId + " no longer exists here.";
        }

        return new DataTableStatus(
            tableFilling.key(), firstNeed.getTableName(), dataTableId, dataTableName, problem == null, checked,
            problem,
            AppTableWarnings.describe(needs, appInstanceModel.getHostingTarget(), appInstanceModel.getUserAuthMode()));
    }

    public record DataTableStatus(
        String key, String tableName, Long dataTableId, String dataTableName, boolean filled, boolean checked,
        String problem, List<String> warnings) {

        public DataTableStatus {
            warnings = List.copyOf(warnings);
        }
    }

    private record TableFilling(String key, List<AppTableNeedModel> needs, Long dataTableId, String problem) {
    }
}
