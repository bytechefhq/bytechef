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

import com.bytechef.cli.client.automationapp.model.AppDataTableOperationModel;
import com.bytechef.cli.client.automationapp.model.AppHostingTargetModel;
import com.bytechef.cli.client.automationapp.model.AppLinkNeedModel;
import com.bytechef.cli.client.automationapp.model.AppServerSetValueModel;
import com.bytechef.cli.client.automationapp.model.AppTableNeedModel;
import com.bytechef.cli.client.automationapp.model.AppUserAuthModeModel;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
final class AppTableWarnings {

    static final String ADD_FILES = "People can add a file to '%s'. Files are not checked for viruses.";
    static final String ADD_ONLY = "Whoever the app lets in can add rows to this table.";
    static final String OPEN_FILES = "Whoever the app lets in can open these files.";
    static final String OPEN_ROWS = "Whoever the app lets in can %s these rows.";
    static final String OPEN_ENTRIES = "%s can search and see every entry in '%s' (%s), to choose one.";
    static final String OPEN_TABLE_SEARCHERS = "Whoever the app lets in";
    static final String ROW_FILES = "Everyone who can see a row can also open its file.";
    static final String SIGN_IN_OFF = "This table needs sign-in, which is switched off for this app.";
    static final String TABLE_SEARCHERS = "Everyone who can use the app";
    static final Map<AppDataTableOperationModel, String> VERBS;

    private static final String FILE_COLUMN_TYPE = "FILE";
    private static final Set<AppDataTableOperationModel> WRITE_OPERATIONS =
        EnumSet.of(AppDataTableOperationModel.CREATE, AppDataTableOperationModel.UPDATE);

    static {
        Map<AppDataTableOperationModel, String> verbs = new EnumMap<>(AppDataTableOperationModel.class);

        verbs.put(AppDataTableOperationModel.READ, "see");
        verbs.put(AppDataTableOperationModel.CREATE, "add");
        verbs.put(AppDataTableOperationModel.UPDATE, "change");
        verbs.put(AppDataTableOperationModel.DELETE, "delete");

        VERBS = Collections.unmodifiableMap(verbs);
    }

    private AppTableWarnings() {
    }

    static List<String> describe(
        List<AppTableNeedModel> appTableNeedModels, AppHostingTargetModel hostingTarget,
        AppUserAuthModeModel userAuthMode) {

        return appTableNeedModels.stream()
            .flatMap(appTableNeedModel -> describe(appTableNeedModel, hostingTarget, userAuthMode).stream())
            .distinct()
            .toList();
    }

    static List<String> describe(
        AppTableNeedModel appTableNeedModel, AppHostingTargetModel hostingTarget, AppUserAuthModeModel userAuthMode) {

        List<String> warnings = new ArrayList<>();

        if (hostingTarget != AppHostingTargetModel.BYTECHEF) {
            warnings.addAll(describeVisitors(appTableNeedModel, userAuthMode));
        }

        warnings.addAll(describeFiles(appTableNeedModel, hostingTarget));

        return warnings;
    }

    private static boolean dependsOnPerson(AppTableNeedModel appTableNeedModel) {
        Map<String, AppServerSetValueModel> serverSetValues = appTableNeedModel.getServerSetValues();

        if (appTableNeedModel.getOwnerColumn() != null || serverSetValues == null) {
            return appTableNeedModel.getOwnerColumn() != null;
        }

        Collection<AppServerSetValueModel> values = serverSetValues.values();

        return values.stream()
            .anyMatch(serverSetValue -> serverSetValue.getType() == AppServerSetValueModel.TypeEnum.CALLER_ID);
    }

    private static List<String> describeFiles(
        AppTableNeedModel appTableNeedModel, AppHostingTargetModel hostingTarget) {

        Map<String, String> columns = appTableNeedModel.getColumns();

        if (columns == null) {
            return List.of();
        }

        List<String> fileColumns = columns.entrySet()
            .stream()
            .filter(entry -> FILE_COLUMN_TYPE.equalsIgnoreCase(entry.getValue()))
            .map(Map.Entry::getKey)
            .toList();

        List<AppDataTableOperationModel> operations = AppCommandSupport.nullToEmpty(appTableNeedModel.getOperations());
        List<String> warnings = new ArrayList<>();

        if (!fileColumns.isEmpty() && operations.contains(AppDataTableOperationModel.READ) &&
            appTableNeedModel.getOwnerColumn() == null) {

            warnings.add(hostingTarget == AppHostingTargetModel.BYTECHEF ? ROW_FILES : OPEN_FILES);
        }

        for (String fileColumn : fileColumns) {
            if (isWritable(appTableNeedModel, fileColumn)) {
                warnings.add(ADD_FILES.formatted(fileColumn));
            }
        }

        return warnings;
    }

    private static String describeOpenLink(AppLinkNeedModel appLinkNeedModel, String searchers) {
        Map<String, String> columns = appLinkNeedModel.getColumns();
        Set<String> shownColumns = new LinkedHashSet<>();

        shownColumns.add(appLinkNeedModel.getLabelColumn());
        shownColumns.addAll(columns.keySet());

        return OPEN_ENTRIES.formatted(searchers, appLinkNeedModel.getTableName(), String.join(", ", shownColumns));
    }

    private static List<String> describeOpenLinks(AppTableNeedModel appTableNeedModel) {
        Map<String, AppLinkNeedModel> links = appTableNeedModel.getLinks();

        if (links == null) {
            return List.of();
        }

        String searchers = appTableNeedModel.getOwnerColumn() == null ? OPEN_TABLE_SEARCHERS : TABLE_SEARCHERS;
        List<String> warnings = new ArrayList<>();

        for (Map.Entry<String, AppLinkNeedModel> entry : links.entrySet()) {
            if (isWritable(appTableNeedModel, entry.getKey())) {
                warnings.add(describeOpenLink(entry.getValue(), searchers));
            }
        }

        return warnings;
    }

    private static String describeOpenRows(List<AppDataTableOperationModel> operations) {
        List<String> verbs = VERBS.entrySet()
            .stream()
            .filter(entry -> operations.contains(entry.getKey()))
            .map(Map.Entry::getValue)
            .toList();

        if (verbs.equals(List.of("add"))) {
            return ADD_ONLY;
        }

        int lastIndex = verbs.size() - 1;
        String joinedVerbs = lastIndex == 0
            ? verbs.getFirst() : String.join(", ", verbs.subList(0, lastIndex)) + " and " + verbs.get(lastIndex);

        return OPEN_ROWS.formatted(joinedVerbs);
    }

    private static List<String> describeVisitors(
        AppTableNeedModel appTableNeedModel, AppUserAuthModeModel userAuthMode) {

        List<String> warnings = new ArrayList<>();

        List<AppDataTableOperationModel> operations = appTableNeedModel.getOperations();

        if (appTableNeedModel.getOwnerColumn() == null && operations != null && !operations.isEmpty()) {
            warnings.add(describeOpenRows(operations));
        }

        warnings.addAll(describeOpenLinks(appTableNeedModel));

        if (userAuthMode == AppUserAuthModeModel.NONE && dependsOnPerson(appTableNeedModel)) {
            warnings.add(SIGN_IN_OFF);
        }

        return warnings;
    }

    private static boolean isWritable(AppTableNeedModel appTableNeedModel, String column) {
        List<AppDataTableOperationModel> operations = AppCommandSupport.nullToEmpty(appTableNeedModel.getOperations());
        List<String> writableColumns = AppCommandSupport.nullToEmpty(appTableNeedModel.getWritableColumns());

        return !Collections.disjoint(operations, WRITE_OPERATIONS) && writableColumns.stream()
            .anyMatch(column::equalsIgnoreCase);
    }
}
