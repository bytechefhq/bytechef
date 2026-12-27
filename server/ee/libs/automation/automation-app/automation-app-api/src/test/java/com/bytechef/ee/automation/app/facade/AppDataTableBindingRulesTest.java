/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppDataTableBindingRulesTest {

    private static final Pattern JSON_EXAMPLE_PATTERN = Pattern.compile("```json\\s*\\n(.*?)```", Pattern.DOTALL);

    private static final LinkNeed CUSTOMER_LINK = new LinkNeed(
        "customers", Map.of("name", ColumnType.STRING, "visits", ColumnType.NUMBER), "name");

    private static final DataTableInfo REQUESTS = new DataTableInfo(
        5L, "Requests", 1L, null,
        List.of(
            new ColumnSpec("requester", ColumnType.STRING), new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("Status", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER),
            new ColumnSpec("quantity", ColumnType.INTEGER), new ColumnSpec("approved", ColumnType.BOOLEAN),
            new ColumnSpec("due", ColumnType.DATE), new ColumnSpec("created_at", ColumnType.DATE_TIME)),
        Instant.EPOCH);

    @Test
    void testNormalizeUsesTheStoredColumnNames() {
        AppDataTableBindingDTO binding = AppDataTableBindingRules.normalize(
            REQUESTS,
            binding(
                Set.of(AppDataTableOperation.CREATE), "REQUESTER", List.of("TITLE"),
                Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"))));

        assertThat(binding.ownerColumn()).isEqualTo("requester");
        assertThat(binding.writableColumns()).containsExactly("title");
        assertThat(binding.serverSetValues()).containsOnlyKeys("Status");
    }

    @Test
    void testNormalizeRefusesNoOperations() {
        assertInvalid(() -> AppDataTableBindingRules.normalize(REQUESTS, binding(Set.of(), null, List.of(), Map.of())));
    }

    @Test
    void testNormalizeRefusesUnknownAndDuplicateWritableColumns() {
        assertInvalid(() -> AppDataTableBindingRules.normalize(REQUESTS, writing(List.of("missing"))));
        assertInvalid(() -> AppDataTableBindingRules.normalize(REQUESTS, writing(List.of("title", "TITLE"))));
    }

    @Test
    void testNormalizeRefusesTheOwnerColumnAsWritableOrServerSet() {
        assertInvalid(
            () -> AppDataTableBindingRules.normalize(
                REQUESTS, binding(Set.of(AppDataTableOperation.CREATE), "requester", List.of("requester"), Map.of())));
        assertInvalid(
            () -> AppDataTableBindingRules.normalize(
                REQUESTS,
                binding(
                    Set.of(AppDataTableOperation.CREATE), "requester", List.of(),
                    Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)))));
    }

    @Test
    void testNormalizeRefusesAnUnknownOwnerColumn() {
        assertInvalid(
            () -> AppDataTableBindingRules.normalize(
                REQUESTS, binding(Set.of(AppDataTableOperation.READ), "missing", List.of(), Map.of())));
    }

    @Test
    void testNormalizeRefusesServerSetValuesOnWritableUnknownOrRepeatedColumns() {
        AppServerSetValue waiting = new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting");

        assertInvalid(
            () -> AppDataTableBindingRules.normalize(
                REQUESTS,
                binding(Set.of(AppDataTableOperation.CREATE), null, List.of("title"), Map.of("title", waiting))));
        assertInvalid(() -> AppDataTableBindingRules.normalize(REQUESTS, serverSetting(Map.of("missing", waiting))));

        Map<String, AppServerSetValue> repeatedServerSetValues = new LinkedHashMap<>();

        repeatedServerSetValues.put("status", waiting);
        repeatedServerSetValues.put("STATUS", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Approved"));

        assertInvalid(() -> AppDataTableBindingRules.normalize(REQUESTS, serverSetting(repeatedServerSetValues)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "id", "ID", "external_id"
    })
    void testNormalizeRefusesBuiltInColumns(String columnName) {
        assertInvalid(() -> AppDataTableBindingRules.normalize(REQUESTS, writing(List.of(columnName))));
        assertInvalid(
            () -> AppDataTableBindingRules.normalize(
                REQUESTS, binding(Set.of(AppDataTableOperation.READ), columnName, List.of(), Map.of())));
        assertInvalid(
            () -> AppDataTableBindingRules.normalize(
                REQUESTS,
                serverSetting(Map.of(columnName, new AppServerSetValue(AppServerSetValueType.CONSTANT, "x")))));
    }

    @ParameterizedTest
    @MethodSource("serverSetValuesTheColumnTypeCannotHold")
    void testNormalizeRefusesServerSetValuesTheColumnTypeCannotHold(
        String columnName, AppServerSetValue serverSetValue) {

        assertInvalid(
            () -> AppDataTableBindingRules.normalize(REQUESTS, serverSetting(Map.of(columnName, serverSetValue))));
    }

    @ParameterizedTest
    @MethodSource("serverSetValuesTheColumnTypeCanHold")
    void testNormalizeAcceptsServerSetValuesTheColumnTypeCanHold(String columnName, AppServerSetValue serverSetValue) {
        AppDataTableBindingDTO binding = AppDataTableBindingRules.normalize(
            REQUESTS, serverSetting(Map.of(columnName, serverSetValue)));

        assertThat(binding.serverSetValues()).containsExactly(Map.entry(columnName, serverSetValue));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "quantity", "approved", "due", "created_at"
    })
    void testNormalizeRefusesAnOwnerColumnThatCannotHoldAUserId(String columnName) {
        assertInvalid(
            () -> AppDataTableBindingRules.normalize(
                REQUESTS, binding(Set.of(AppDataTableOperation.READ), columnName, List.of(), Map.of())));
    }

    @Test
    void testNormalizeAcceptsAnOwnerColumnOfNumberType() {
        AppDataTableBindingDTO binding = AppDataTableBindingRules.normalize(
            REQUESTS, binding(Set.of(AppDataTableOperation.READ), "amount", List.of(), Map.of()));

        assertThat(binding.ownerColumn()).isEqualTo("amount");
    }

    @Test
    void testCheckColumnsRefusesAColumnOfAnotherTypeOrMissing() {
        assertInvalid(() -> AppDataTableBindingRules.checkColumns(REQUESTS, Map.of("title", ColumnType.NUMBER)));
        assertInvalid(() -> AppDataTableBindingRules.checkColumns(REQUESTS, Map.of("missing", ColumnType.STRING)));

        AppDataTableBindingRules.checkColumns(REQUESTS, Map.of("TITLE", ColumnType.STRING));
    }

    @Test
    void testCheckColumnsTellsAFileColumnFromAnotherType() {
        DataTableInfo dataTableInfo = new DataTableInfo(
            6L, "requests", 1L, null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
            Instant.EPOCH);

        assertInvalid(() -> AppDataTableBindingRules.checkColumns(dataTableInfo, Map.of("title", ColumnType.FILE)));
        assertInvalid(() -> AppDataTableBindingRules.checkColumns(dataTableInfo, Map.of("photo", ColumnType.STRING)));

        AppDataTableBindingRules.checkColumns(dataTableInfo, Map.of("photo", ColumnType.FILE));
    }

    @Test
    void testAnotherNeedMayNotWriteOrServerSetTheOwnerColumn() {
        List<AppDataTableBindingDTO> ownerBindings = List.of(owning("mine", "requester"));

        assertInvalid(
            () -> AppDataTableBindingRules.checkOwnerColumnConflicts(
                keyed("others", writing(List.of("Requester"))), ownerBindings));
        assertInvalid(
            () -> AppDataTableBindingRules.checkOwnerColumnConflicts(
                keyed(
                    "others",
                    serverSetting(Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)))),
                ownerBindings));
    }

    @Test
    void testAnOwnerColumnMayNotBeWrittenOrServerSetByAnotherNeed() {
        assertInvalid(
            () -> AppDataTableBindingRules.checkOwnerColumnConflicts(
                owning("mine", "REQUESTER"), List.of(keyed("others", writing(List.of("requester"))))));
        assertInvalid(
            () -> AppDataTableBindingRules.checkOwnerColumnConflicts(
                owning("mine", "requester"),
                List.of(
                    keyed(
                        "others",
                        serverSetting(
                            Map.of("requester", new AppServerSetValue(AppServerSetValueType.CONSTANT, "someone")))))));
    }

    @Test
    void testOtherNeedsWithoutTheOwnerColumnAreAllowed() {
        AppDataTableBindingRules.checkOwnerColumnConflicts(
            keyed("others", writing(List.of("title"))), List.of(owning("mine", "requester")));
        AppDataTableBindingRules.checkOwnerColumnConflicts(owning("mine", "requester"), List.of());
    }

    @Test
    void testSavedNeedsOfOneTableMayNotWriteEachOthersOwnerColumn() {
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();

        tableNeeds.put("mine", tableNeed("requests", "requester", List.of()));
        tableNeeds.put("others", tableNeed("requests", null, List.of("requester")));

        assertInvalid(() -> AppDataTableBindingRules.normalizeNeeds(tableNeeds));
    }

    @Test
    void testSavedNeedsOfAnotherTableMayUseTheColumnName() {
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();

        tableNeeds.put("mine", tableNeed("requests", "requester", List.of()));
        tableNeeds.put("others", tableNeed("tickets", null, List.of("requester")));

        assertThat(AppDataTableBindingRules.normalizeNeeds(tableNeeds)).containsOnlyKeys("mine", "others");
    }

    @Test
    void testSavedNeedsRefuseBuiltInAndBadlyNamedColumns() {
        assertInvalid(
            () -> AppDataTableBindingRules.normalizeNeeds(
                Map.of(
                    "mine",
                    new TableNeed(
                        "requests", Map.of("external_id", ColumnType.STRING), Set.of(AppDataTableOperation.READ),
                        null, List.of(), Map.of()))));
        assertInvalid(
            () -> AppDataTableBindingRules.normalizeNeeds(
                Map.of(
                    "mine",
                    new TableNeed(
                        "requests", Map.of("Title", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null,
                        List.of(), Map.of()))));
    }

    @Test
    void testSavedNeedsKeepAWritableFileColumn() {
        TableNeed fileNeed = fileNeed(null, List.of("photo"), Map.of());

        Map<String, TableNeed> normalizedNeeds = AppDataTableBindingRules.normalizeNeeds(Map.of("mine", fileNeed));

        TableNeed normalizedNeed = normalizedNeeds.get("mine");

        assertThat(normalizedNeed).isEqualTo(fileNeed);
        assertThat(AppDataTableBindingRules.isWritable(normalizedNeed, "photo")).isTrue();
    }

    @Test
    void testSavedNeedsRefuseAFileColumnOfALinkedTable() {
        TableNeed tableNeed = linkingNeed(List.of(), Map.of("customer", newLinkNeed("photo", ColumnType.FILE)));

        assertThatThrownBy(() -> AppDataTableBindingRules.normalizeNeeds(Map.of("mine", tableNeed)))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "The link column 'customer' lists 'photo', which is a file column. An app cannot show files of a " +
                    "linked table");
    }

    @Test
    void testSavedNeedsRefuseAFileColumnAsOwnerColumn() {
        assertInvalid(
            () -> AppDataTableBindingRules.normalizeNeeds(Map.of("mine", fileNeed("photo", List.of(), Map.of()))),
            "'photo' of type FILE cannot hold a user id");
    }

    @ParameterizedTest
    @MethodSource("serverSetValuesOfEveryKind")
    void testSavedNeedsRefuseAFileColumnAsServerSetColumn(AppServerSetValue serverSetValue) {
        assertInvalid(
            () -> AppDataTableBindingRules.normalizeNeeds(
                Map.of("mine", fileNeed(null, List.of(), Map.of("photo", serverSetValue)))),
            "'photo' of type FILE cannot hold the server-set value");
    }

    @Test
    void testSavedNeedsKeepLinksAndNormalizeTheirTableNames() {
        Map<String, TableNeed> normalizedNeeds = AppDataTableBindingRules.normalizeNeeds(
            Map.of(
                "mine",
                linkingNeed(
                    List.of("customer"),
                    Map.of("customer", new LinkNeed("Customers", CUSTOMER_LINK.columns(), "name")))));

        TableNeed normalizedNeed = normalizedNeeds.get("mine");

        assertThat(normalizedNeed.links()).containsExactly(Map.entry("customer", CUSTOMER_LINK));
        assertThat(normalizedNeed.columns()).containsEntry("customer", ColumnType.LINK);
        assertThat(normalizedNeed.writableColumns()).containsExactly("customer");
    }

    @Test
    void testSavedNeedsRefuseALinkColumnWithoutALink() {
        assertLinksInvalid(Map.of(), "'customer'");
        assertInvalid(
            () -> AppDataTableBindingRules.normalizeNeeds(
                Map.of(
                    "mine",
                    new TableNeed(
                        "requests", Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK),
                        Set.of(AppDataTableOperation.READ), null, List.of(), Map.of()))),
            "'customer'");
    }

    @Test
    void testSavedNeedsRefuseALinkForAnotherColumn() {
        assertLinksInvalid(Map.of("customer", CUSTOMER_LINK, "title", CUSTOMER_LINK), "'title'");
        assertLinksInvalid(Map.of("customer", CUSTOMER_LINK, "supplier", CUSTOMER_LINK), "'supplier'");
        assertLinksInvalid(Map.of("customer", CUSTOMER_LINK, "CUSTOMER", CUSTOMER_LINK), "'CUSTOMER'");
    }

    @Test
    void testSavedNeedsRefuseInvalidLinkedColumns() {
        assertLinkInvalid(
            new LinkNeed("customers", Map.of(), "name"),
            "The link column 'customer' lists no column of data table 'customers'");
        assertLinkInvalid(newLinkNeed("parent", ColumnType.LINK), "'parent'");
        assertLinkInvalid(newLinkNeed("id", ColumnType.NUMBER), "'id'");
        assertLinkInvalid(newLinkNeed("External_Id", ColumnType.STRING), "'External_Id'");
        assertLinkInvalid(newLinkNeed("Name", ColumnType.STRING), "'Name'");
        assertLinkInvalid(newLinkNeed("first name", ColumnType.STRING), "'first name'");
    }

    @Test
    void testSavedNeedsRefuseALinkWithoutATypeOrAValue() {
        Map<String, LinkNeed> links = new LinkedHashMap<>();

        links.put("customer", null);

        assertLinksInvalid(links, "The link column 'customer' of data table 'requests' needs an entry in links");

        Map<String, ColumnType> linkedColumns = new LinkedHashMap<>();

        linkedColumns.put("name", ColumnType.STRING);
        linkedColumns.put("city", null);

        assertLinkInvalid(
            new LinkNeed("customers", linkedColumns, "name"),
            "The link column 'customer' lists 'city' without a type");
    }

    @Test
    void testSavedNeedsRefuseAnInvalidLabelColumn() {
        assertLinkInvalid(new LinkNeed("customers", CUSTOMER_LINK.columns(), "city"), "'city'");
        assertLinkInvalid(new LinkNeed("customers", CUSTOMER_LINK.columns(), "NAME"), "'NAME'");
        assertLinkInvalid(new LinkNeed("customers", CUSTOMER_LINK.columns(), "visits"), "'visits'");
        assertLinkInvalid(
            new LinkNeed("customers", CUSTOMER_LINK.columns(), null),
            "The link column 'customer' needs a label column");
    }

    @Test
    void testSavedNeedsRefuseALinkColumnAsOwnerOrServerSetColumn() {
        assertInvalid(
            () -> AppDataTableBindingRules.normalizeNeeds(
                Map.of("mine", linkingNeed("customer", List.of(), Map.of(), Map.of("customer", CUSTOMER_LINK)))),
            "'customer'");

        List<AppServerSetValue> serverSetValues = List.of(
            new AppServerSetValue(AppServerSetValueType.CONSTANT, 5),
            new AppServerSetValue(AppServerSetValueType.CONSTANT, "5"),
            new AppServerSetValue(AppServerSetValueType.CALLER_ID, null),
            new AppServerSetValue(AppServerSetValueType.NOW, null));

        for (AppServerSetValue serverSetValue : serverSetValues) {
            assertInvalid(
                () -> AppDataTableBindingRules.normalizeNeeds(
                    Map.of(
                        "mine",
                        linkingNeed(
                            null, List.of(), Map.of("customer", serverSetValue),
                            Map.of("customer", CUSTOMER_LINK)))),
                "'customer'");
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "my customers", "dt_customers", "1customers"
    })
    void testSavedNeedsRefuseALinkWithAMalformedTableName(String tableName) {
        assertLinkInvalid(
            new LinkNeed(tableName, CUSTOMER_LINK.columns(), "name"),
            "The link column 'customer' of data table 'requests' does not name a valid data table: ");
    }

    @Test
    void testSavedNeedsRefuseALinkToTheirOwnTable() {
        assertLinkInvalid(new LinkNeed("Requests", CUSTOMER_LINK.columns(), "name"), "'customer'");
    }

    @Test
    void testSavedNeedsRefuseALinkToATableWithAnOwnerColumn() {
        TableNeed linkingNeed = linkingNeed(List.of(), Map.of("customer", CUSTOMER_LINK));
        TableNeed ownedNeed = tableNeed("Customers", "requester", List.of());

        Map<String, TableNeed> linkingFirstNeeds = new LinkedHashMap<>();

        linkingFirstNeeds.put("requests", linkingNeed);
        linkingFirstNeeds.put("customers", ownedNeed);

        Map<String, TableNeed> ownedFirstNeeds = new LinkedHashMap<>();

        ownedFirstNeeds.put("customers", ownedNeed);
        ownedFirstNeeds.put("requests", linkingNeed);

        assertInvalid(() -> AppDataTableBindingRules.normalizeNeeds(linkingFirstNeeds), "'customer'");
        assertInvalid(() -> AppDataTableBindingRules.normalizeNeeds(ownedFirstNeeds), "'customer'");

        Map<String, TableNeed> withoutOwnerNeeds = Map.of(
            "requests", linkingNeed, "customers", tableNeed("customers", null, List.of("title")));

        assertThat(AppDataTableBindingRules.normalizeNeeds(withoutOwnerNeeds))
            .containsOnlyKeys("requests", "customers");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "claude-code-plugin/bytechef/skills/bytechef-app-builder/SKILL.md",
        "sdks/frontend/automation/app/create/template/AGENTS.md"
    })
    void testTheExamplesForAgentsAreValidTableNeeds(String file) throws IOException {
        List<Map<String, TableNeed>> examples = readTableNeedExamples(file);

        assertThat(examples).isNotEmpty();
        assertThat(examples).allSatisfy(
            tableNeeds -> assertThat(AppDataTableBindingRules.normalizeNeeds(tableNeeds))
                .containsOnlyKeys(tableNeeds.keySet()));
    }

    private static Path getRepositoryFile(String file) {
        Path directory = Path.of("")
            .toAbsolutePath();

        while (directory != null && !Files.exists(directory.resolve(file))) {
            directory = directory.getParent();
        }

        Path rootPath = Objects.requireNonNull(directory, "No directory above the module holds " + file);

        return rootPath.resolve(file);
    }

    private static List<Map<String, TableNeed>> readTableNeedExamples(String file) throws IOException {
        List<Map<String, TableNeed>> examples = new ArrayList<>();
        Matcher matcher = JSON_EXAMPLE_PATTERN.matcher(Files.readString(getRepositoryFile(file)));

        while (matcher.find()) {
            String example = matcher.group(1);

            if (example.contains("\"tables\"")) {
                Map<String, ?> needs = JsonUtils.readMap(example);

                examples.add(toTableNeeds((Map<?, ?>) needs.get("tables")));
            }
        }

        return examples;
    }

    private static Map<String, TableNeed> toTableNeeds(Map<?, ?> tables) {
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : tables.entrySet()) {
            Map<Object, Object> tableNeed = new HashMap<>((Map<?, ?>) entry.getValue());

            tableNeed.putIfAbsent("serverSetValues", Map.of());

            tableNeeds.put(
                String.valueOf(entry.getKey()), JsonUtils.read(JsonUtils.write(tableNeed), TableNeed.class));
        }

        return tableNeeds;
    }

    private static Stream<AppServerSetValue> serverSetValuesOfEveryKind() {
        return Stream.of(
            new AppServerSetValue(AppServerSetValueType.CONSTANT, 5),
            new AppServerSetValue(AppServerSetValueType.CONSTANT, "photo.png"),
            new AppServerSetValue(AppServerSetValueType.CALLER_ID, null),
            new AppServerSetValue(AppServerSetValueType.NOW, null));
    }

    private static Stream<Arguments> serverSetValuesTheColumnTypeCannotHold() {
        return Stream.of(
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, "abc")),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 1.5)),
            Arguments.of("approved", new AppServerSetValue(AppServerSetValueType.CONSTANT, "maybe")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "not a date")),
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.NOW, null)),
            Arguments.of("approved", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)),
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.CONSTANT, List.of("a"))));
    }

    private static Stream<Arguments> serverSetValuesTheColumnTypeCanHold() {
        return Stream.of(
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 3)),
            Arguments.of("approved", new AppServerSetValue(AppServerSetValueType.CONSTANT, true)),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-12-21")),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.NOW, null)),
            Arguments.of("amount", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)),
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)));
    }

    private static void assertInvalid(ThrowingCallable callable) {
        assertThatThrownBy(callable)
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_DATA_TABLE_BINDING_INVALID.getErrorKey());
    }

    private static void assertInvalid(ThrowingCallable callable, String messagePart) {
        assertInvalid(callable);

        assertThatThrownBy(callable).hasMessageContaining(messagePart);
    }

    private static void assertLinkInvalid(LinkNeed linkNeed, String messagePart) {
        assertLinksInvalid(Map.of("customer", linkNeed), messagePart);
    }

    private static void assertLinksInvalid(Map<String, LinkNeed> links, String messagePart) {
        assertInvalid(
            () -> AppDataTableBindingRules.normalizeNeeds(Map.of("mine", linkingNeed(List.of(), links))), messagePart);
    }

    private static AppDataTableBindingDTO binding(
        Set<AppDataTableOperation> operations, @Nullable String ownerColumn, List<String> writableColumns,
        Map<String, AppServerSetValue> serverSetValues) {

        return new AppDataTableBindingDTO("requests", 5L, operations, ownerColumn, writableColumns, serverSetValues);
    }

    private static TableNeed fileNeed(
        @Nullable String ownerColumn, List<String> writableColumns, Map<String, AppServerSetValue> serverSetValues) {

        return new TableNeed(
            "requests", Map.of("title", ColumnType.STRING, "photo", ColumnType.FILE),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), ownerColumn, writableColumns,
            serverSetValues);
    }

    private static AppDataTableBindingDTO keyed(String key, AppDataTableBindingDTO binding) {
        return new AppDataTableBindingDTO(
            key, binding.dataTableId(), binding.operations(), binding.ownerColumn(), binding.writableColumns(),
            binding.serverSetValues());
    }

    private static TableNeed linkingNeed(List<String> writableColumns, Map<String, LinkNeed> links) {
        return linkingNeed(null, writableColumns, Map.of(), links);
    }

    private static TableNeed linkingNeed(
        @Nullable String ownerColumn, List<String> writableColumns, Map<String, AppServerSetValue> serverSetValues,
        Map<String, LinkNeed> links) {

        return new TableNeed(
            "requests", Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), ownerColumn, writableColumns,
            serverSetValues, links);
    }

    private static LinkNeed newLinkNeed(String columnName, ColumnType columnType) {
        return new LinkNeed("customers", Map.of("name", ColumnType.STRING, columnName, columnType), "name");
    }

    private static AppDataTableBindingDTO owning(String key, String ownerColumn) {
        return keyed(key, binding(Set.of(AppDataTableOperation.READ), ownerColumn, List.of(), Map.of()));
    }

    private static AppDataTableBindingDTO serverSetting(Map<String, AppServerSetValue> serverSetValues) {
        return binding(Set.of(AppDataTableOperation.CREATE), null, List.of(), serverSetValues);
    }

    private static TableNeed tableNeed(String tableName, @Nullable String ownerColumn, List<String> writableColumns) {
        return new TableNeed(
            tableName, Map.of("requester", ColumnType.STRING, "title", ColumnType.STRING),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), ownerColumn, writableColumns, Map.of());
    }

    private static AppDataTableBindingDTO writing(List<String> writableColumns) {
        return binding(Set.of(AppDataTableOperation.CREATE), null, writableColumns, Map.of());
    }
}
