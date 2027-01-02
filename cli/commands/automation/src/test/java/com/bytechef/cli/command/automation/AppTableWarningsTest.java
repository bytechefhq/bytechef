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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.client.automationapp.model.AppDataTableOperationModel;
import com.bytechef.cli.client.automationapp.model.AppHostingTargetModel;
import com.bytechef.cli.client.automationapp.model.AppLinkNeedModel;
import com.bytechef.cli.client.automationapp.model.AppServerSetValueModel;
import com.bytechef.cli.client.automationapp.model.AppTableNeedModel;
import com.bytechef.cli.client.automationapp.model.AppUserAuthModeModel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @author Ivica Cardic
 */
class AppTableWarningsTest {

    private static final String SCREEN_TEXTS_FILE =
        "client/src/pages/automation/apps/utils/appTableVisitorTexts.ts";

    private static final String SCREEN_LINK_TEXTS_FILE = "client/src/pages/automation/apps/utils/appLinkTexts.ts";

    private static final Pattern SCREEN_VERB_PATTERN =
        Pattern.compile("AppDataTableOperation\\.(\\w+)[\\s,:\\]]+['\"`](\\w+)['\"`]");

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "READ | Whoever the app lets in can see these rows.",
        "CREATE | Whoever the app lets in can add rows to this table.",
        "UPDATE | Whoever the app lets in can change these rows.",
        "DELETE | Whoever the app lets in can delete these rows.",
        "CREATE,READ | Whoever the app lets in can see and add these rows.",
        "DELETE,UPDATE,CREATE,READ | Whoever the app lets in can see, add, change and delete these rows."
    })
    void testAnOpenTableNamesWhatVisitorsCanDo(String operations, String warning) {
        assertEquals(
            List.of(warning),
            AppTableWarnings.describe(
                tableNeed(operations), AppHostingTargetModel.SELF_HOSTED, AppUserAuthModeModel.NONE));
    }

    @Test
    void testATableThatNeedsAPersonWarnsWhenSignInIsOff() {
        AppTableNeedModel ownerNeed = tableNeed("READ").ownerColumn("owner");
        AppTableNeedModel callerNeed = tableNeed("CREATE").putServerSetValuesItem(
            "author", new AppServerSetValueModel().type(AppServerSetValueModel.TypeEnum.CALLER_ID));

        assertEquals(
            List.of(AppTableWarnings.SIGN_IN_OFF),
            AppTableWarnings.describe(ownerNeed, AppHostingTargetModel.VERCEL, AppUserAuthModeModel.NONE));
        assertEquals(
            List.of(AppTableWarnings.ADD_ONLY, AppTableWarnings.SIGN_IN_OFF),
            AppTableWarnings.describe(callerNeed, AppHostingTargetModel.VERCEL, AppUserAuthModeModel.NONE));
        assertEquals(
            List.of(),
            AppTableWarnings.describe(ownerNeed, AppHostingTargetModel.VERCEL, AppUserAuthModeModel.OPTIONAL));
    }

    @Test
    void testALinkPeopleChooseFromWarnsAboutTheLinkedTable() {
        AppTableNeedModel openNeed = linkNeed("READ,CREATE");
        AppTableNeedModel ownerNeed = linkNeed("CREATE").ownerColumn("owner");

        assertEquals(
            List.of(
                "Whoever the app lets in can see and add these rows.",
                "Whoever the app lets in can search and see every entry in 'customers' (name, city), to choose one."),
            AppTableWarnings.describe(openNeed, AppHostingTargetModel.SELF_HOSTED, AppUserAuthModeModel.NONE));
        assertEquals(
            List.of(
                "Everyone who can use the app can search and see every entry in 'customers' (name, city), to choose "
                    + "one."),
            AppTableWarnings.describe(ownerNeed, AppHostingTargetModel.SELF_HOSTED, AppUserAuthModeModel.REQUIRED));
    }

    @Test
    void testALinkNobodyCanChooseWarnsAboutNothing() {
        String openRows = "Whoever the app lets in can %s these rows.";

        assertEquals(
            List.of(openRows.formatted("see and delete")),
            AppTableWarnings.describe(
                linkNeed("READ,DELETE"), AppHostingTargetModel.SELF_HOSTED, AppUserAuthModeModel.NONE));
        assertEquals(
            List.of(openRows.formatted("see and change")),
            AppTableWarnings.describe(
                linkNeed("READ,UPDATE").writableColumns(List.of("title")), AppHostingTargetModel.SELF_HOSTED,
                AppUserAuthModeModel.NONE));
    }

    @Test
    void testAnAppRunByByteChefHasNoWarnings() {
        assertEquals(
            List.of(),
            AppTableWarnings.describe(
                tableNeed("READ"), AppHostingTargetModel.BYTECHEF, AppUserAuthModeModel.REQUIRED));
    }

    @ParameterizedTest(name = "{0}, operations {1}, writable {2}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
        "SELF_HOSTED | READ | title | Whoever the app lets in can open these files.",
        "VERCEL | DELETE,READ | photo | Whoever the app lets in can open these files.",
        "BYTECHEF | READ | title | Everyone who can see a row can also open its file.",
        "SELF_HOSTED | CREATE | Photo | People can add a file to 'photo'. Files are not checked for viruses.",
        "BYTECHEF | UPDATE | photo | People can add a file to 'photo'. Files are not checked for viruses.",
        "SELF_HOSTED | UPDATE | title | null",
        "BYTECHEF | DELETE | photo | null"
    })
    void testAFileColumnWarnsWhoCanOpenAndAddFiles(
        AppHostingTargetModel hostingTarget, String operations, String writableColumn, String warning) {

        assertEquals(
            warning == null ? List.of() : List.of(warning),
            describeFiles(fileNeed(operations).writableColumns(List.of(writableColumn)), hostingTarget));
    }

    @ParameterizedTest
    @EnumSource(AppHostingTargetModel.class)
    void testFilesOfOwnRowsWarnOnlyThatPeopleCanAddThem(AppHostingTargetModel hostingTarget) {
        AppTableNeedModel ownerNeed = fileNeed("CREATE,READ").ownerColumn("owner");

        assertEquals(List.of(), describeFiles(ownerNeed, hostingTarget));
        assertEquals(
            List.of(
                "People can add a file to 'photo'. Files are not checked for viruses.",
                "People can add a file to 'contract'. Files are not checked for viruses."),
            describeFiles(
                ownerNeed.putColumnsItem("contract", "FILE")
                    .writableColumns(List.of("contract", "photo")),
                hostingTarget));
    }

    @ParameterizedTest
    @EnumSource(AppHostingTargetModel.class)
    void testATableWithoutAFileColumnWarnsAboutNoFiles(AppHostingTargetModel hostingTarget) {
        AppTableNeedModel need = tableNeed("CREATE,READ").putColumnsItem("title", "STRING")
            .writableColumns(List.of("title"));

        assertEquals(List.of(), describeFiles(need, hostingTarget));
    }

    @Test
    void testTheWarningsNameTheRowsBeforeTheFiles() {
        assertEquals(
            List.of(
                "Whoever the app lets in can see these rows.", "Whoever the app lets in can open these files."),
            AppTableWarnings.describe(
                fileNeed("READ"), AppHostingTargetModel.SELF_HOSTED, AppUserAuthModeModel.OPTIONAL));
    }

    @Test
    void testTheSentencesAreThoseOfTheScreens() throws IOException {
        String screenTexts = Files.readString(repositoryRoot().resolve(SCREEN_TEXTS_FILE));

        assertEquals(AppTableWarnings.ADD_ONLY, getScreenConstant(screenTexts, "TABLE_ADD_ROWS_SENTENCE"));
        assertEquals(AppTableWarnings.SIGN_IN_OFF, getScreenConstant(screenTexts, "TABLE_SIGN_IN_OFF_SENTENCE"));
        assertEquals(
            AppTableWarnings.OPEN_ROWS.formatted("{verbs}"),
            getScreenConstant(screenTexts, "TABLE_OPEN_ROWS_SENTENCE"));
        assertEquals(
            AppTableWarnings.ADD_FILES.formatted("{column}"),
            getScreenConstant(screenTexts, "TABLE_ADD_FILES_SENTENCE"));
        assertEquals(AppTableWarnings.OPEN_FILES, getScreenConstant(screenTexts, "TABLE_OPEN_FILES_SENTENCE"));
        assertEquals(AppTableWarnings.ROW_FILES, getScreenConstant(screenTexts, "TABLE_ROW_FILES_SENTENCE"));

        String screenLinkTexts = Files.readString(repositoryRoot().resolve(SCREEN_LINK_TEXTS_FILE));

        assertEquals(
            AppTableWarnings.OPEN_TABLE_SEARCHERS, getScreenConstant(screenLinkTexts, "OPEN_TABLE_SEARCHERS"));
        assertEquals(AppTableWarnings.TABLE_SEARCHERS, getScreenConstant(screenLinkTexts, "TABLE_SEARCHERS"));

        List<String> screenVerbs = new ArrayList<>();
        Matcher matcher = SCREEN_VERB_PATTERN.matcher(screenTexts);

        while (matcher.find()) {
            screenVerbs.add(
                matcher.group(1)
                    .toUpperCase() + " " + matcher.group(2));
        }

        List<String> verbs = AppTableWarnings.VERBS.entrySet()
            .stream()
            .map(entry -> entry.getKey() + " " + entry.getValue())
            .toList();

        assertEquals(verbs, screenVerbs);
    }

    private static List<String> describeFiles(
        AppTableNeedModel appTableNeedModel, AppHostingTargetModel hostingTarget) {

        List<String> warnings = AppTableWarnings.describe(
            appTableNeedModel, hostingTarget, AppUserAuthModeModel.REQUIRED);

        return warnings.stream()
            .filter(warning -> warning.contains("file"))
            .toList();
    }

    private static AppTableNeedModel fileNeed(String operations) {
        Map<String, String> columns = new LinkedHashMap<>();

        columns.put("title", "STRING");
        columns.put("photo", "FILE");

        return tableNeed(operations).columns(columns);
    }

    private static String getScreenConstant(String screenTexts, String name) {
        Pattern pattern = Pattern.compile("\\b" + name + "\\b[^=;]*=\\s*(['\"`])(.*?)\\1", Pattern.DOTALL);

        Matcher matcher = pattern.matcher(screenTexts);

        assertTrue(matcher.find(), name + " is not a text constant in " + SCREEN_TEXTS_FILE);

        return matcher.group(2);
    }

    private static AppTableNeedModel linkNeed(String operations) {
        Map<String, String> linkedColumns = new LinkedHashMap<>();

        linkedColumns.put("city", "STRING");
        linkedColumns.put("name", "STRING");

        AppLinkNeedModel appLinkNeedModel = new AppLinkNeedModel()
            .tableName("customers")
            .columns(linkedColumns)
            .labelColumn("name");

        return tableNeed(operations)
            .writableColumns(List.of("Customer"))
            .putLinksItem("customer", appLinkNeedModel);
    }

    private static Path repositoryRoot() {
        Path directory = Path.of("")
            .toAbsolutePath();

        while (directory != null && !Files.exists(directory.resolve(SCREEN_TEXTS_FILE))) {
            directory = directory.getParent();
        }

        return Objects.requireNonNull(directory, "No directory above the module holds " + SCREEN_TEXTS_FILE);
    }

    private static AppTableNeedModel tableNeed(String operations) {
        AppTableNeedModel appTableNeedModel = new AppTableNeedModel();

        for (String operation : operations.split(",")) {
            appTableNeedModel.addOperationsItem(AppDataTableOperationModel.fromValue(operation));
        }

        return appTableNeedModel;
    }
}
