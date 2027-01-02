/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppPlanChangesTest {

    private static final Map<ColumnType, String> COLUMN_TYPE_LABELS = Map.of(
        ColumnType.BOOLEAN, "Boolean", ColumnType.DATE, "Date", ColumnType.DATE_TIME, "Date and time", ColumnType.FILE,
        "File", ColumnType.INTEGER, "Integer", ColumnType.LINK, "Link", ColumnType.NUMBER, "Number", ColumnType.STRING,
        "Text");
    private static final Set<AppDataTableOperation> CREATE = Set.of(AppDataTableOperation.CREATE);
    private static final Set<AppDataTableOperation> READ = Set.of(AppDataTableOperation.READ);
    private static final Set<AppDataTableOperation> READ_AND_DELETE = Set.of(
        AppDataTableOperation.READ, AppDataTableOperation.DELETE);
    private static final Set<AppDataTableOperation> UPDATE = Set.of(AppDataTableOperation.UPDATE);
    private static final String ANY_VALUE = "any value";
    private static final String NO_VALUE = "no value";

    @Test
    void testNewPlanChangesNothing() {
        ByteChefAppCurrentPlan currentPlan = ByteChefAppCurrentPlan.empty();
        Entry entry = newEntry("requests", 5L, READ, null, List.of(), 1);

        assertThat(getChanges(currentPlan, List.of(entry))).isEmpty();
    }

    @Test
    void testSameValuesWrittenInAnotherWayAreNoChange() {
        assertThat(
            getChanges(
                newEntry("requests", 5L, CREATE, "requester", List.of("item"), 1),
                newEntry("requests", 5L, CREATE, "Requester", List.of("Item"), 1.0))).isEmpty();
    }

    @Test
    void testAnotherOwnerColumnIsListed() {
        assertThat(
            getChanges(
                newEntry("requests", 5L, READ, "requester", List.of(), 1),
                newEntry("requests", 5L, READ, "approver", List.of(), 1))).containsExactly(
                    "Data table 'requests': the owner of a row is read from 'approver' instead of 'requester'");
    }

    @Test
    void testRenamedKeyStillShowsWhatOpensUp() {
        assertThat(
            getChanges(
                newEntry("requests", 5L, READ, "requester", List.of(), 1),
                newEntry("all-requests", 5L, CREATE, null, List.of("item"), 2))).containsExactly(
                    "The app no longer uses the data table 'name of requests' as 'requests'",
                    "Data table 'all-requests': people are no longer limited to their own rows (owner column "
                        + "'requester')",
                    "Data table 'all-requests': the app can now also add rows",
                    "Data table 'all-requests': the app can now also write 'item'",
                    "Data table 'all-requests': the server sets another value in 'priority'");
    }

    @Test
    void testRightsOfTwoEntriesAreNotMixed() {
        Entry mine = newEntry("mine", 5L, READ_AND_DELETE, "requester", List.of(), 1);
        Entry overview = newEntry("overview", 5L, READ, null, List.of(), 1);
        Entry all = newEntry("all", 5L, READ_AND_DELETE, null, List.of(), 1);

        assertThat(getChanges(newCurrentPlan(List.of(mine, overview)), List.of(mine, overview, all)))
            .containsExactly(
                "Data table 'all': people are no longer limited to their own rows (owner column 'requester')");
        assertThat(
            getChanges(
                newCurrentPlan(List.of(mine, overview)),
                List.of(mine, overview, newEntry("again", 5L, READ, "requester", List.of(), 1)))).isEmpty();
    }

    @Test
    void testAccessToTheRowsOfAllPeopleIsNamed() {
        Set<AppDataTableOperation> readAndCreate = Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE);
        Entry mine = newEntry("mine", 5L, READ, "requester", List.of(), 1);
        Entry submit = newEntry("submit", 5L, CREATE, null, List.of(), 1);
        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(List.of(mine, submit));

        assertThat(
            getChanges(currentPlan, List.of(mine, submit, newEntry("all", 5L, readAndCreate, null, List.of(), 1))))
                .containsExactly("Data table 'all': the app can now also read the rows of all people");
        assertThat(
            getChanges(currentPlan, List.of(mine, newEntry("submit", 5L, readAndCreate, null, List.of(), 1))))
                .containsExactly("Data table 'submit': the app can now also read the rows of all people");
    }

    @Test
    void testColumnOfTheRowsOfAllPeopleIsNamed() {
        Map<String, ColumnType> item = Map.of("item", ColumnType.STRING);
        Map<String, ColumnType> itemAndSalary = Map.of("item", ColumnType.STRING, "salary", ColumnType.NUMBER);
        Entry mine = new Entry(
            "mine", 5L, new TableNeed("requests", itemAndSalary, READ, "requester", List.of(), Map.of()));
        Entry overview = new Entry("overview", 5L, new TableNeed("requests", item, READ, null, List.of(), Map.of()));
        Entry all = new Entry("all", 5L, new TableNeed("requests", itemAndSalary, READ, null, List.of(), Map.of()));

        assertThat(getChanges(newCurrentPlan(List.of(overview, mine)), List.of(overview, mine, all))).containsExactly(
            "Data table 'all': the app can now also read 'salary' of all people");
        assertThat(getChanges(newCurrentPlan(List.of(mine, overview)), List.of(mine, overview, all))).containsExactly(
            "Data table 'all': people are no longer limited to their own rows (owner column 'requester')");
    }

    @Test
    void testNewColumnsSayWhoseRowsTheyReach() {
        assertThat(getColumnChanges(READ, null)).containsExactly(
            "Data table 'requests': the app can now also read 'salary' of all people",
            "Data table 'requests': the app can now also write 'salary'");
        assertThat(getColumnChanges(READ, "requester")).containsExactly(
            "Data table 'requests': the app can now also read 'salary', each person only in their own rows",
            "Data table 'requests': the app can now also write 'salary'");
        assertThat(getColumnChanges(UPDATE, null)).containsExactly(
            "Data table 'requests': the app can now also write 'salary' in the rows of all people");
        assertThat(getColumnChanges(UPDATE, "requester")).containsExactly(
            "Data table 'requests': the app can now also write 'salary', each person only in their own rows");
        assertThat(getColumnChanges(CREATE, null)).containsExactly(
            "Data table 'requests': the app can now also write 'salary'");
        assertThat(getColumnChanges(CREATE, "requester")).containsExactly(
            "Data table 'requests': the app can now also write 'salary'");
    }

    @Test
    void testNewOperationsSayWhoseRowsTheyReach() {
        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.values());
        Entry entry = newEntry("requests", 5L, CREATE, null, List.of(), 1);

        assertThat(getChanges(entry, newEntry("requests", 5L, operations, null, List.of(), 1)))
            .containsExactlyInAnyOrder(
                "Data table 'requests': the app can now also read the rows of all people",
                "Data table 'requests': the app can now also change the rows of all people",
                "Data table 'requests': the app can now also delete the rows of all people");
        assertThat(getChanges(entry, newEntry("requests", 5L, operations, "requester", List.of(), 1)))
            .containsExactlyInAnyOrder(
                "Data table 'requests': the app can now also read rows, each person only their own",
                "Data table 'requests': the app can now also change rows, each person only their own",
                "Data table 'requests': the app can now also delete rows, each person only their own");
    }

    @Test
    void testFirstWritableColumnOfAnUpdateNamesTheRowsItReaches() {
        Entry entry = newEntry("requests", 5L, UPDATE, null, List.of(), 1);

        assertThat(getChanges(entry, newEntry("requests", 5L, UPDATE, null, List.of("item"), 1))).containsExactly(
            "Data table 'requests': the app can now also change the rows of all people",
            "Data table 'requests': the app can now also write 'item' in the rows of all people");
    }

    @Test
    void testUpdateOfAWritableFileColumnNamesOnlyTheRows() {
        Map<String, ColumnType> columns = Map.of("item", ColumnType.STRING, "photo", ColumnType.FILE);
        Set<AppDataTableOperation> createAndUpdate = Set.of(
            AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE);

        TableNeed currentTableNeed = new TableNeed("requests", columns, CREATE, null, List.of("photo"), Map.of());
        TableNeed tableNeed = new TableNeed("requests", columns, createAndUpdate, null, List.of("photo"), Map.of());

        assertThat(getChanges(new Entry("requests", 5L, currentTableNeed), new Entry("requests", 5L, tableNeed)))
            .containsExactly("Data table 'requests': the app can now also change the rows of all people");
    }

    @Test
    void testRestrictionsAreComparedWithoutCreateAndUpdate() {
        assertThat(
            getChanges(
                newEntry("requests", 5L, READ, null, List.of(), 1),
                newEntry("requests", 5L, READ, null, List.of("item"), null))).containsExactly(
                    "Data table 'requests': the app can now also write 'item'",
                    "Data table 'requests': the server no longer sets 'priority'");
    }

    @Test
    void testNewlyReadColumnAndChangedTypeAreListed() {
        TableNeed currentTableNeed = new TableNeed(
            "requests", Map.of("item", ColumnType.STRING, "price", ColumnType.STRING), READ, null, List.of(), Map.of());
        TableNeed tableNeed = new TableNeed(
            "requests",
            Map.of("item", ColumnType.STRING, "price", ColumnType.NUMBER, "salary", ColumnType.NUMBER), READ, null,
            List.of(), Map.of());

        assertThat(getChanges(new Entry("requests", 5L, currentTableNeed), new Entry("requests", 5L, tableNeed)))
            .containsExactly(
                "Data table 'requests': the column 'price' is now of type Number instead of Text",
                "Data table 'requests': the app can now also read 'salary' of all people");
    }

    @ParameterizedTest
    @EnumSource
    void testChangedTypeIsNamedAsPeopleKnowIt(ColumnType columnType) {
        ColumnType otherColumnType = columnType == ColumnType.STRING ? ColumnType.NUMBER : ColumnType.STRING;

        TableNeed currentTableNeed = new TableNeed(
            "requests", Map.of("value", columnType), CREATE, null, List.of(), Map.of());
        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("value", otherColumnType), CREATE, null, List.of(), Map.of());

        assertThat(getChanges(new Entry("requests", 5L, currentTableNeed), new Entry("requests", 5L, tableNeed)))
            .containsExactly(
                "Data table 'requests': the column 'value' is now of type %s instead of %s".formatted(
                    COLUMN_TYPE_LABELS.get(otherColumnType), COLUMN_TYPE_LABELS.get(columnType)));
    }

    @Test
    void testColumnsTheAppLosesAreListed() {
        for (ColumnType columnType : ColumnType.values()) {
            TableNeed currentTableNeed = new TableNeed(
                "requests", Map.of("item", ColumnType.STRING, "photo", columnType), READ, null, List.of(), Map.of());
            TableNeed tableNeed = new TableNeed(
                "requests", Map.of("Item", ColumnType.STRING), READ, null, List.of(), Map.of());

            assertThat(getChanges(new Entry("requests", 5L, currentTableNeed), new Entry("requests", 5L, tableNeed)))
                .as(columnType.name())
                .containsExactly("Data table 'requests': the app can no longer read 'photo'");
        }
    }

    @Test
    void testWriteAccessTheAppLosesIsListed() {
        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.values());
        Entry entry = newEntry("requests", 5L, operations, null, List.of("item", "approver"), 1);

        assertThat(getChanges(entry, newEntry("requests", 5L, operations, null, List.of("Item"), 1)))
            .containsExactly("Data table 'requests': the app can no longer write 'approver'");
        assertThat(getChanges(entry, newEntry("requests", 5L, READ, null, List.of(), 1))).containsExactly(
            "Data table 'requests': the app can no longer add rows",
            "Data table 'requests': the app can no longer change rows",
            "Data table 'requests': the app can no longer delete rows",
            "Data table 'requests': the app can no longer write 'approver'",
            "Data table 'requests': the app can no longer write 'item'");
        assertThat(getChanges(entry, newEntry("requests", 5L, CREATE, null, List.of("item", "approver"), 1)))
            .containsExactly(
                "Data table 'requests': the app can no longer read rows",
                "Data table 'requests': the app can no longer change rows",
                "Data table 'requests': the app can no longer delete rows");
    }

    @Test
    void testColumnNobodyCouldReadIsNoLoss() {
        TableNeed currentTableNeed = new TableNeed(
            "requests", Map.of("item", ColumnType.STRING, "note", ColumnType.STRING), CREATE, null, List.of("item"),
            Map.of());
        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("item", ColumnType.STRING), CREATE, null, List.of("item"), Map.of());

        assertThat(getChanges(new Entry("requests", 5L, currentTableNeed), new Entry("requests", 5L, tableNeed)))
            .isEmpty();
    }

    @Test
    void testEntryUnderANewKeyLosesNothing() {
        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.values());
        Entry entry = newEntry("requests", 5L, operations, null, List.of("item"), 1);

        assertThat(
            getChanges(
                newCurrentPlan(List.of(entry)), List.of(entry, newEntry("list", 5L, READ, null, List.of(), 1))))
                    .isEmpty();
    }

    @Test
    void testKeyThatPointsToAnotherTableShowsTheLostOwnerLimit() {
        Entry entry = newEntry("requests", 5L, READ, "requester", List.of(), 1);

        assertThat(getChanges(entry, newEntry("requests", 6L, READ, null, List.of(), 1))).containsExactly(
            "The app no longer uses the data table 'name of requests' as 'requests'",
            "Data table 'requests': people are no longer limited to their own rows (owner column 'requester')");
        assertThat(getChanges(entry, newEntry("requests", 6L, READ, "requester", List.of(), 1))).containsExactly(
            "The app no longer uses the data table 'name of requests' as 'requests'");
        assertThat(getChanges(entry, newEntry("requests", null, READ, null, List.of(), 1))).containsExactly(
            "The app no longer uses the data table 'name of requests' as 'requests'",
            "Data table 'requests': people are no longer limited to their own rows (owner column 'requester')");
    }

    @Test
    void testKeyOnTheTableOfAHiddenNeedIsComparedWithThatNeed() {
        Entry hiddenEntry = newEntry("requests", 5L, READ, "requester", List.of(), 1);

        ByteChefAppCurrentPlan currentPlan = new ByteChefAppCurrentPlan(
            newPlan(List.of(), List.of()), new AppNeeds(Map.of(), toTableNeeds(List.of(hiddenEntry)), Map.of(),
                Map.of()),
            toTableNeeds(List.of(hiddenEntry)), Map.of(), Map.of(), Set.of(), Set.of(), Map.of());

        assertThat(getChanges(currentPlan, List.of(newEntry("all", 5L, READ_AND_DELETE, null, List.of(), 1))))
            .containsExactly(
                "Data table 'all': people are no longer limited to their own rows (owner column 'requester')",
                "Data table 'all': the app can now also delete the rows of all people");
    }

    @Test
    void testWorkflowBuiltForAPlannedKeyIsNoChange() {
        PlannedWorkflow plannedWorkflow = new PlannedWorkflow("approve", "Approves", null, null);

        assertThat(getChanges(plannedWorkflow, new PlannedWorkflow("approve", "Approves", "uuid", null))).isEmpty();
        assertThat(getChanges(plannedWorkflow, new PlannedWorkflow("reject", "Rejects", null, null)))
            .containsExactly("The planned workflow 'approve' is no longer built");
    }

    @Test
    void testAnotherDeploymentOfTheSameWorkflowIsListed() {
        PlannedWorkflow workflow = new PlannedWorkflow("notify", null, "uuid", 7L);

        assertThat(getChanges(workflow, new PlannedWorkflow("notify", null, "UUID", 7L))).isEmpty();
        assertThat(getChanges(workflow, new PlannedWorkflow("notify", null, "uuid", 8L))).containsExactly(
            "The app calls the workflow 'name of notify' as 'notify' through another deployment");
    }

    @Test
    void testRemovedAgentIsNamed() {
        PlannedAgent agent = new PlannedAgent("helper", "uuid", null);

        assertThat(getAgentChanges(List.of(agent), List.of())).containsExactly(
            "The app no longer uses the agent 'name of helper' as 'helper'");
        assertThat(getAgentChanges(List.of(agent), List.of(new PlannedAgent("helper", "other-uuid", null))))
            .containsExactly(
                "The app no longer uses the agent 'name of helper' as 'helper'",
                "The app can now also use the agent 'name of helper' as 'helper', with everything the agent can do");
        assertThat(getAgentChanges(List.of(agent), List.of(new PlannedAgent("sales", "uuid", null))))
            .containsExactly(
                "The app no longer uses the agent 'name of helper' as 'helper'",
                "The app can now also use the agent 'name of sales' as 'sales', with everything the agent can do");
    }

    @Test
    void testAnotherDeploymentOfTheSameAgentIsListed() {
        PlannedAgent agent = new PlannedAgent("helper", "uuid", 7L);

        assertThat(getAgentChanges(List.of(agent), List.of(new PlannedAgent("helper", "UUID", 7L)))).isEmpty();
        assertThat(getAgentChanges(List.of(agent), List.of(new PlannedAgent("helper", "uuid", 8L)))).containsExactly(
            "The app uses the agent 'name of helper' as 'helper' through another deployment");
    }

    @Test
    void testNewAgentIsNamedUnlessTheAppIsNew() {
        List<PlannedAgent> agents = List.of(new PlannedAgent("helper", "uuid", null));

        assertThat(getAgentChanges(List.of(), agents)).containsExactly(
            "The app can now also use the agent 'name of helper' as 'helper', with everything the agent can do");
        assertThat(getAgentChanges(ByteChefAppCurrentPlan.empty(), agents)).isEmpty();
    }

    @Test
    void testEverythingACallerGainsOnTheSameKeyIsListed() {
        List<Entry> entries = getEntries(
            "requests", Arrays.asList(null, "requester", "assignee"), getOperationSets(), List.of(false, true),
            Restriction.values());

        List<String> failures = new ArrayList<>();

        for (Entry currentEntry : entries) {
            Set<Capability> currentCapabilities = getCapabilities(currentEntry);
            ByteChefAppCurrentPlan currentPlan = newCurrentPlan(List.of(currentEntry));

            for (Entry entry : entries) {
                List<String> changes = getChanges(currentPlan, List.of(entry));

                Set<Capability> gainedCapabilities = new HashSet<>(getCapabilities(entry));

                gainedCapabilities.removeAll(currentCapabilities);

                if (!isExplained(changes, gainedCapabilities, currentEntry) ||
                    !isAccessToOtherPeopleNamed(changes, currentCapabilities, getCapabilities(entry)) ||
                    (currentEntry.equals(entry) && !changes.isEmpty())) {

                    failures.add(currentEntry + " -> " + entry + ": " + changes);
                }
            }
        }

        assertThat(entries).hasSize(3 * 15 * 2 * 6);
        assertThat(failures).isEmpty();
    }

    @Test
    void testEverythingACallerGainsThroughANewKeyIsListed() {
        List<String> ownerColumns = Arrays.asList(null, "requester");
        List<Set<AppDataTableOperation>> operationSets = List.of(
            READ, READ_AND_DELETE, CREATE, Set.of(AppDataTableOperation.READ, AppDataTableOperation.UPDATE));
        Restriction[] restrictions = {
            Restriction.NOTHING_WRITTEN, Restriction.ITEM_WRITABLE, Restriction.STATUS_SET
        };

        List<Entry> firstEntries = getEntries(
            "first", ownerColumns, operationSets, List.of(false, true), restrictions);
        List<Entry> secondEntries = getEntries(
            "second", ownerColumns, operationSets, List.of(false, true), restrictions);
        List<Entry> newEntries = getEntries("third", ownerColumns, operationSets, List.of(true), restrictions);

        List<String> failures = new ArrayList<>();

        for (Entry firstEntry : firstEntries) {
            for (Entry secondEntry : secondEntries) {
                Set<Capability> currentCapabilities = new HashSet<>(getCapabilities(firstEntry));

                currentCapabilities.addAll(getCapabilities(secondEntry));

                ByteChefAppCurrentPlan currentPlan = newCurrentPlan(List.of(firstEntry, secondEntry));

                for (Entry newEntry : newEntries) {
                    List<String> changes = getChanges(currentPlan, List.of(firstEntry, secondEntry, newEntry));

                    Set<Capability> gainedCapabilities = new HashSet<>(getCapabilities(newEntry));

                    gainedCapabilities.removeAll(currentCapabilities);

                    boolean explained = isExplained(changes, gainedCapabilities, firstEntry) ||
                        isExplained(changes, gainedCapabilities, secondEntry);

                    if (!explained ||
                        !isAccessToOtherPeopleNamed(changes, currentCapabilities, getCapabilities(newEntry))) {

                        failures.add(firstEntry + ", " + secondEntry + " -> " + newEntry + ": " + changes);
                    }
                }
            }
        }

        assertThat(failures).isEmpty();
    }

    private static Set<Capability> getCapabilities(Entry entry) {
        TableNeed tableNeed = entry.tableNeed();
        Set<AppDataTableOperation> operations = tableNeed.operations();
        Set<Capability> capabilities = new HashSet<>();

        for (Row row : Row.values()) {
            if (!row.isReachable(tableNeed.ownerColumn())) {
                continue;
            }

            if (operations.contains(AppDataTableOperation.READ)) {
                Map<String, ColumnType> columns = tableNeed.columns();

                for (String column : columns.keySet()) {
                    capabilities.add(new Capability(AppDataTableOperation.READ, row, Map.of(column, ANY_VALUE)));
                }
            }

            if (operations.contains(AppDataTableOperation.DELETE)) {
                capabilities.add(new Capability(AppDataTableOperation.DELETE, row, Map.of()));
            }

            if (operations.contains(AppDataTableOperation.UPDATE)) {
                for (String column : tableNeed.writableColumns()) {
                    capabilities.add(new Capability(AppDataTableOperation.UPDATE, row, Map.of(column, ANY_VALUE)));
                }
            }
        }

        if (operations.contains(AppDataTableOperation.CREATE)) {
            for (String item : getCreatedValues(tableNeed, "item")) {
                for (String status : getCreatedValues(tableNeed, "status")) {
                    capabilities.add(
                        new Capability(AppDataTableOperation.CREATE, null, Map.of("item", item, "status", status)));
                }
            }
        }

        return capabilities;
    }

    private static List<String> getChanges(ByteChefAppCurrentPlan currentPlan, List<Entry> entries) {
        return ByteChefAppPlanChanges.getChanges(
            currentPlan, newPlan(entries, List.of()), toTableNeeds(entries), Map.of(),
            table -> "name of " + table.key(),
            workflow -> "name of " + workflow.key(), agent -> "name of " + agent.key());
    }

    private static List<String> getAgentChanges(List<PlannedAgent> currentAgents, List<PlannedAgent> agents) {
        ByteChefAppCurrentPlan currentPlan = new ByteChefAppCurrentPlan(
            new ByteChefAppPlanDTO("Requests", null, null, null, null, null, currentAgents), AppNeeds.empty(),
            Map.of(), Map.of(), Map.of(), Set.of(), Set.of(), Map.of());

        return getAgentChanges(currentPlan, agents);
    }

    private static List<String> getAgentChanges(ByteChefAppCurrentPlan currentPlan, List<PlannedAgent> agents) {
        return ByteChefAppPlanChanges.getChanges(
            currentPlan, new ByteChefAppPlanDTO("Requests", null, null, null, null, null, agents), Map.of(), Map.of(),
            PlannedTable::key, PlannedWorkflow::key, agent -> "name of " + agent.key());
    }

    private static List<String> getChanges(Entry currentEntry, Entry entry) {
        return getChanges(newCurrentPlan(List.of(currentEntry)), List.of(entry));
    }

    private static List<String> getChanges(PlannedWorkflow currentWorkflow, PlannedWorkflow workflow) {
        ByteChefAppCurrentPlan currentPlan = new ByteChefAppCurrentPlan(
            newPlan(List.of(), List.of(currentWorkflow)), AppNeeds.empty(), Map.of(), Map.of(), Map.of(), Set.of(),
            Set.of(),
            Map.of());

        return ByteChefAppPlanChanges.getChanges(
            currentPlan, newPlan(List.of(), List.of(workflow)), Map.of(), Map.of(), PlannedTable::key,
            plannedWorkflow -> "name of " + plannedWorkflow.key(), PlannedAgent::key);
    }

    private static List<String> getCreatedValues(TableNeed tableNeed, String column) {
        Map<String, AppServerSetValue> serverSetValues = tableNeed.serverSetValues();
        AppServerSetValue serverSetValue = serverSetValues.get(column);

        if (serverSetValue != null) {
            return List.of(String.valueOf(serverSetValue.value()));
        }

        List<String> writableColumns = tableNeed.writableColumns();

        return writableColumns.contains(column)
            ? List.of(NO_VALUE, "Waiting", "Approved", ANY_VALUE) : List.of(NO_VALUE);
    }

    private static List<Entry> getEntries(
        String key, List<@Nullable String> ownerColumns, List<Set<AppDataTableOperation>> operationSets,
        List<Boolean> noteNeeds, Restriction[] restrictions) {

        List<Entry> entries = new ArrayList<>();

        for (String ownerColumn : ownerColumns) {
            for (Set<AppDataTableOperation> operations : operationSets) {
                for (boolean noteNeeded : noteNeeds) {
                    Map<String, ColumnType> columns = new LinkedHashMap<>();

                    for (String column : List.of("item", "status", "requester", "assignee")) {
                        columns.put(column, ColumnType.STRING);
                    }

                    if (noteNeeded) {
                        columns.put("note", ColumnType.STRING);
                    }

                    for (Restriction restriction : restrictions) {
                        entries.add(
                            new Entry(
                                key, 5L,
                                new TableNeed(
                                    "requests", columns, operations, ownerColumn, restriction.writableColumns,
                                    restriction.serverSetValues)));
                    }
                }
            }
        }

        return entries;
    }

    private static List<Set<AppDataTableOperation>> getOperationSets() {
        AppDataTableOperation[] operations = AppDataTableOperation.values();
        List<Set<AppDataTableOperation>> operationSets = new ArrayList<>();

        for (int mask = 1; mask < 1 << operations.length; mask++) {
            Set<AppDataTableOperation> operationSet = EnumSet.noneOf(AppDataTableOperation.class);

            for (AppDataTableOperation operation : operations) {
                if ((mask & 1 << operation.ordinal()) != 0) {
                    operationSet.add(operation);
                }
            }

            operationSets.add(operationSet);
        }

        return operationSets;
    }

    private static boolean isExplained(
        List<String> changes, Set<Capability> gainedCapabilities, Entry currentEntry) {

        TableNeed currentTableNeed = currentEntry.tableNeed();
        Set<AppDataTableOperation> currentOperations = currentTableNeed.operations();

        for (Capability capability : gainedCapabilities) {
            AppDataTableOperation operation = capability.operation();
            Row row = capability.row();

            if (!currentOperations.contains(operation)) {
                String text = switch (operation) {
                    case READ -> "can now also read ";
                    case CREATE -> "can now also add rows";
                    case UPDATE -> "can now also change ";
                    case DELETE -> "can now also delete ";
                };

                if (!isMentioned(changes, text)) {
                    return false;
                }
            } else if (row != null && !row.isReachable(currentTableNeed.ownerColumn())) {
                if (!isMentioned(changes, "people are no longer limited to their own rows") &&
                    !isMentioned(changes, "the owner of a row is read from")) {

                    return false;
                }
            } else if (!isEveryColumnMentioned(changes, capability, currentTableNeed)) {
                return false;
            }
        }

        return true;
    }

    private static List<String> getColumnChanges(
        Set<AppDataTableOperation> operations, @Nullable String ownerColumn) {

        Map<String, ColumnType> columns = Map.of("item", ColumnType.STRING);
        Map<String, ColumnType> changedColumns = Map.of("item", ColumnType.STRING, "salary", ColumnType.NUMBER);

        return getChanges(
            new Entry(
                "requests", 5L,
                new TableNeed("requests", columns, operations, ownerColumn, List.of("item"), Map.of())),
            new Entry(
                "requests", 5L,
                new TableNeed(
                    "requests", changedColumns, operations, ownerColumn, List.of("item", "salary"), Map.of())));
    }

    private static Set<Capability> getCapabilitiesOnRowsOfOtherPeople(Set<Capability> capabilities) {
        Set<Capability> capabilitiesOnRowsOfOtherPeople = new HashSet<>();

        for (Capability capability : capabilities) {
            if (capability.row() == Row.OF_NOBODY) {
                capabilitiesOnRowsOfOtherPeople.add(capability);
            }
        }

        return capabilitiesOnRowsOfOtherPeople;
    }

    private static boolean isAccessToOtherPeopleNamed(
        List<String> changes, Set<Capability> currentCapabilities, Set<Capability> capabilities) {

        Set<Capability> currentCapabilitiesOnRows = getCapabilitiesOnRowsOfOtherPeople(currentCapabilities);
        Set<AppDataTableOperation> currentOperations = EnumSet.noneOf(AppDataTableOperation.class);

        for (Capability capability : currentCapabilitiesOnRows) {
            currentOperations.add(capability.operation());
        }

        Set<Capability> gainedCapabilities = getCapabilitiesOnRowsOfOtherPeople(capabilities);

        gainedCapabilities.removeAll(currentCapabilitiesOnRows);

        for (Capability capability : gainedCapabilities) {
            AppDataTableOperation operation = capability.operation();
            Map<String, String> columns = capability.columns();

            String text = switch (operation) {
                case READ -> "can now also read the rows of all people";
                case UPDATE -> "can now also change the rows of all people";
                case DELETE -> "can now also delete the rows of all people";
                case CREATE -> throw new IllegalStateException("Adding a row reaches no existing row");
            };

            boolean named = isMentioned(changes, text) ||
                isMentioned(changes, "people are no longer limited to their own rows");

            if (currentOperations.contains(operation)) {
                for (String column : columns.keySet()) {
                    named = named || isMentioned(
                        changes, operation == AppDataTableOperation.READ
                            ? "can now also read '%s' of all people".formatted(column)
                            : "can now also write '%s' in the rows of all people".formatted(column));
                }
            }

            if (!named) {
                return false;
            }
        }

        return true;
    }

    private static boolean isEveryColumnMentioned(
        List<String> changes, Capability capability, TableNeed currentTableNeed) {

        Map<String, String> columns = capability.columns();

        for (Map.Entry<String, String> entry : columns.entrySet()) {
            String column = entry.getKey();
            Map<String, ColumnType> currentColumns = currentTableNeed.columns();
            List<String> currentWritableColumns = currentTableNeed.writableColumns();

            boolean allowed = switch (capability.operation()) {
                case READ -> currentColumns.containsKey(column);
                case UPDATE -> currentWritableColumns.contains(column);
                case CREATE -> {
                    List<String> currentValues = getCreatedValues(currentTableNeed, column);

                    yield currentValues.contains(entry.getValue());
                }
                case DELETE -> true;
            };

            if (!allowed && !isMentioned(changes, "'" + column + "'")) {
                return false;
            }
        }

        return true;
    }

    private static boolean isMentioned(List<String> changes, String text) {
        for (String change : changes) {
            if (change.contains(text)) {
                return true;
            }
        }

        return false;
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(List<Entry> entries) {
        return new ByteChefAppCurrentPlan(
            newPlan(entries, List.of()), new AppNeeds(Map.of(), toTableNeeds(entries), Map.of(), Map.of()), Map.of(),
            Map.of(), Map.of(), Set.of(), Set.of(), Map.of());
    }

    private static Entry newEntry(
        String key, @Nullable Long dataTableId, Set<AppDataTableOperation> operations, @Nullable String ownerColumn,
        List<String> writableColumns, @Nullable Object priority) {

        Map<String, ColumnType> columns = Map.of(
            "item", ColumnType.STRING, "requester", ColumnType.STRING, "approver", ColumnType.STRING, "priority",
            ColumnType.NUMBER);

        Map<String, AppServerSetValue> serverSetValues = priority == null
            ? Map.of() : Map.of("priority", new AppServerSetValue(AppServerSetValueType.CONSTANT, priority));

        String tableName = Objects.equals(dataTableId, 5L) ? "requests" : "others";

        return new Entry(
            key, dataTableId,
            new TableNeed(tableName, columns, operations, ownerColumn, writableColumns, serverSetValues));
    }

    private static ByteChefAppPlanDTO newPlan(List<Entry> entries, List<PlannedWorkflow> workflows) {
        List<PlannedTable> tables = entries.stream()
            .map(Entry::toPlannedTable)
            .toList();

        return new ByteChefAppPlanDTO("Requests", null, null, null, tables, workflows);
    }

    private static Map<String, TableNeed> toTableNeeds(List<Entry> entries) {
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();

        for (Entry entry : entries) {
            tableNeeds.put(entry.key(), entry.tableNeed());
        }

        return tableNeeds;
    }

    private enum Restriction {

        NOTHING_WRITTEN(List.of(), Map.of()),
        ITEM_WRITABLE(List.of("item"), Map.of()),
        STATUS_WRITABLE(List.of("status"), Map.of()),
        STATUS_SET(List.of(), newStatus("Waiting")),
        STATUS_SET_TO_ANOTHER_VALUE(List.of(), newStatus("Approved")),
        ITEM_WRITABLE_AND_STATUS_SET(List.of("item"), newStatus("Waiting"));

        private final Map<String, AppServerSetValue> serverSetValues;
        private final List<String> writableColumns;

        Restriction(List<String> writableColumns, Map<String, AppServerSetValue> serverSetValues) {
            this.serverSetValues = serverSetValues;
            this.writableColumns = writableColumns;
        }

        private static Map<String, AppServerSetValue> newStatus(String value) {
            return Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, value));
        }
    }

    private enum Row {

        OF_NOBODY(Set.of()),
        OF_THE_ASSIGNEE(Set.of("assignee")),
        OF_THE_REQUESTER(Set.of("requester")),
        OF_THE_REQUESTER_AND_ASSIGNEE(Set.of("assignee", "requester"));

        private final Set<String> columnsWithTheCaller;

        Row(Set<String> columnsWithTheCaller) {
            this.columnsWithTheCaller = columnsWithTheCaller;
        }

        private boolean isReachable(@Nullable String ownerColumn) {
            return ownerColumn == null || columnsWithTheCaller.contains(ownerColumn);
        }
    }

    private record Capability(AppDataTableOperation operation, @Nullable Row row, Map<String, String> columns) {
    }

    private record Entry(String key, @Nullable Long dataTableId, TableNeed tableNeed) {

        private PlannedTable toPlannedTable() {
            Map<String, ColumnType> columns = tableNeed.columns();

            List<PlannedColumn> newColumns = dataTableId == null
                ? List.of(new PlannedColumn("item", ColumnType.STRING)) : List.of();

            return new PlannedTable(
                key, dataTableId, dataTableId == null ? "others" : null, newColumns, List.copyOf(columns.keySet()),
                tableNeed.operations(), tableNeed.ownerColumn(), tableNeed.writableColumns(),
                tableNeed.serverSetValues());
        }
    }
}
