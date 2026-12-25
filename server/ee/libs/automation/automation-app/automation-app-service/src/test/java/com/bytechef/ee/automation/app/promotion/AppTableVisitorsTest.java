/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppTableVisitorsTest {

    private static final String SCREEN_TEXTS_DIRECTORY = "client/src/pages/automation/apps/utils";

    private static final Pattern SCREEN_VERB_PATTERN =
        Pattern.compile("AppDataTableOperation\\.(\\w+)[\\s,:\\]]+['\"`](\\w+)['\"`]");

    private static String linkTexts;
    private static String visitorTexts;

    @BeforeAll
    static void beforeAll() throws IOException {
        Path screenTextsPath = getScreenTextsPath();

        linkTexts = Files.readString(screenTextsPath.resolve("appLinkTexts.ts"));
        visitorTexts = Files.readString(screenTextsPath.resolve("appTableVisitorTexts.ts"));
    }

    @Test
    void testTheOpenRowsAreDescribedAsOnTheScreens() {
        AppTableVisitors visitors = new AppTableVisitors(true, true);
        Map<AppDataTableOperation, String> screenVerbs = getScreenVerbs();

        assertThat(screenVerbs).containsOnlyKeys(AppDataTableOperation.values());

        for (Set<AppDataTableOperation> operations : getOperationSets()) {
            String sentence = getScreenConstant(visitorTexts, "TABLE_ADD_ROWS_SENTENCE");

            if (!operations.equals(Set.of(AppDataTableOperation.CREATE))) {
                List<String> verbs = screenVerbs.entrySet()
                    .stream()
                    .filter(entry -> operations.contains(entry.getKey()))
                    .map(Map.Entry::getValue)
                    .toList();

                String openRowsSentence = getScreenConstant(visitorTexts, "TABLE_OPEN_ROWS_SENTENCE");

                sentence = openRowsSentence.replace("{verbs}", joinVerbs(verbs));
            }

            assertThat(visitors.describeRows(tableNeed(operations, null))).containsExactly(toPart(sentence));
        }
    }

    @Test
    void testTheMissingSignInIsDescribedAsOnTheScreens() {
        AppTableVisitors visitors = new AppTableVisitors(true, true);

        assertThat(visitors.describeRows(tableNeed(Set.of(AppDataTableOperation.READ), "owner")))
            .containsExactly(toPart(getScreenConstant(visitorTexts, "TABLE_SIGN_IN_OFF_SENTENCE")));
    }

    @Test
    void testTheSearchersOfALinkedTableAreNamedAsOnTheScreens() {
        TableNeed need = tableNeed(Set.of(AppDataTableOperation.CREATE), null);

        AppTableVisitors bytechefVisitors = new AppTableVisitors(false, false);
        AppTableVisitors standaloneVisitors = new AppTableVisitors(true, false);

        assertThat(standaloneVisitors.describeSearchers(need))
            .isEqualTo(toPart(getScreenConstant(linkTexts, "OPEN_TABLE_SEARCHERS")));
        assertThat(bytechefVisitors.describeSearchers(need))
            .isEqualTo(toPart(getScreenConstant(linkTexts, "TABLE_SEARCHERS")));
    }

    private static List<Set<AppDataTableOperation>> getOperationSets() {
        List<Set<AppDataTableOperation>> operationSets = new ArrayList<>();
        AppDataTableOperation[] allOperations = AppDataTableOperation.values();

        for (int bits = 1; bits < 1 << allOperations.length; bits++) {
            Set<AppDataTableOperation> operations = EnumSet.noneOf(AppDataTableOperation.class);

            for (int index = 0; index < allOperations.length; index++) {
                if ((bits & 1 << index) != 0) {
                    operations.add(allOperations[index]);
                }
            }

            operationSets.add(operations);
        }

        return operationSets;
    }

    private static String getScreenConstant(String screenTexts, String name) {
        Pattern pattern = Pattern.compile("\\b" + name + "\\b[^=;]*=\\s*(['\"`])(.*?)\\1", Pattern.DOTALL);

        Matcher matcher = pattern.matcher(screenTexts);

        assertThat(matcher.find())
            .as("%s is a text constant in %s", name, SCREEN_TEXTS_DIRECTORY)
            .isTrue();

        return matcher.group(2);
    }

    private static Path getScreenTextsPath() {
        Path directory = Path.of("")
            .toAbsolutePath();

        while (directory != null && !Files.exists(directory.resolve(SCREEN_TEXTS_DIRECTORY))) {
            directory = directory.getParent();
        }

        Path rootPath = Objects.requireNonNull(
            directory, "No directory above the module holds " + SCREEN_TEXTS_DIRECTORY);

        return rootPath.resolve(SCREEN_TEXTS_DIRECTORY);
    }

    private static Map<AppDataTableOperation, String> getScreenVerbs() {
        Map<AppDataTableOperation, String> screenVerbs = new LinkedHashMap<>();
        Matcher matcher = SCREEN_VERB_PATTERN.matcher(visitorTexts);

        while (matcher.find()) {
            String operation = matcher.group(1);

            screenVerbs.put(AppDataTableOperation.valueOf(operation.toUpperCase(Locale.ROOT)), matcher.group(2));
        }

        return screenVerbs;
    }

    private static String joinVerbs(List<String> verbs) {
        String joinedVerbs = String.join(", ", verbs);

        return joinedVerbs.replaceFirst(", (\\w+)$", " and $1");
    }

    private static TableNeed tableNeed(Set<AppDataTableOperation> operations, @Nullable String ownerColumn) {
        return new TableNeed("requests", Map.of(), operations, ownerColumn, List.of(), Map.of());
    }

    private static String toPart(String sentence) {
        String firstLetter = sentence.substring(0, 1);
        String withoutPeriod = sentence.replaceFirst("\\.$", "");

        return firstLetter.toLowerCase(Locale.ROOT) + withoutPeriod.substring(1);
    }
}
