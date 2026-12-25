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
import com.bytechef.cli.client.automationapp.model.AppServerSetValueModel;
import com.bytechef.cli.client.automationapp.model.AppTableNeedModel;
import com.bytechef.cli.client.automationapp.model.AppUserAuthModeModel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class AppTableWarningsTest {

    private static final String SCREEN_TEXTS_FILE =
        "client/src/pages/automation/apps/utils/appTableVisitorTexts.ts";

    private static final Pattern SCREEN_VERB_PATTERN =
        Pattern.compile("\\[AppDataTableOperation\\.(\\w+), '(\\w+)'\\]");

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
    void testAnAppRunByByteChefHasNoWarnings() {
        assertEquals(
            List.of(),
            AppTableWarnings.describe(
                tableNeed("READ"), AppHostingTargetModel.BYTECHEF, AppUserAuthModeModel.REQUIRED));
    }

    @Test
    void testTheSentencesAreThoseOfTheScreens() throws IOException {
        String screenTexts = Files.readString(repositoryRoot().resolve(SCREEN_TEXTS_FILE));

        assertTrue(screenTexts.contains("'" + AppTableWarnings.ADD_ONLY + "'"), AppTableWarnings.ADD_ONLY);
        assertTrue(screenTexts.contains("'" + AppTableWarnings.SIGN_IN_OFF + "'"), AppTableWarnings.SIGN_IN_OFF);
        assertTrue(
            screenTexts.contains("`" + AppTableWarnings.OPEN_ROWS.formatted("${joinNames(verbs)}") + "`"),
            AppTableWarnings.OPEN_ROWS);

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
