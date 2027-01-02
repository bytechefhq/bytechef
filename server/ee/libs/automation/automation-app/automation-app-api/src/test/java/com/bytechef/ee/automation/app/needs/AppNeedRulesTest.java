/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.needs.AppNeedRules.MissingNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppNeedRulesTest {

    private static final String AGENT_UUID = "5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0004";
    private static final Map<String, ColumnType> COLUMNS = Map.of(
        "item", ColumnType.STRING, "quantity", ColumnType.INTEGER, "requester", ColumnType.STRING, "status",
        ColumnType.STRING);
    private static final LinkNeed CUSTOMER_LINK = new LinkNeed(
        "customers", Map.of("name", ColumnType.STRING, "city", ColumnType.STRING), "name");
    private static final UUID OTHER_PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0003");
    private static final UUID PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001");
    private static final Map<String, AppServerSetValue> SERVER_SET_VALUES = Map.of(
        "status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"));
    private static final TableNeed TABLE_NEED = new TableNeed(
        "stock", COLUMNS, Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null,
        List.of("item", "quantity"), SERVER_SET_VALUES);
    private static final String WORKFLOW_UUID = "5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0002";

    @Test
    void testWorkflowIsWithinTheSameWorkflowOnly() {
        WorkflowNeed confirmedNeed = new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, Map.of("type", "object"), null);

        assertThat(AppNeedRules.isWithin(new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null), confirmedNeed))
            .isTrue();
        assertThat(
            AppNeedRules.isWithin(new WorkflowNeed(UUID.randomUUID(), WORKFLOW_UUID, null, null), confirmedNeed))
                .isFalse();
        assertThat(
            AppNeedRules.isWithin(
                new WorkflowNeed(PROJECT_UUID, String.valueOf(UUID.randomUUID()), null, null), confirmedNeed))
                    .isFalse();
    }

    @Test
    void testTableName() {
        TableNeed otherTableNeed = new TableNeed(
            "orders", TABLE_NEED.columns(), TABLE_NEED.operations(), null, TABLE_NEED.writableColumns(),
            TABLE_NEED.serverSetValues());

        assertThat(AppNeedRules.isWithin(TABLE_NEED, TABLE_NEED)).isTrue();
        assertThat(AppNeedRules.isWithin(otherTableNeed, TABLE_NEED)).isFalse();
    }

    @Test
    void testTableColumns() {
        TableNeed fewerColumnsNeed = withColumns(
            Map.of("item", ColumnType.STRING, "quantity", ColumnType.INTEGER, "status", ColumnType.STRING));
        TableNeed otherTypeNeed = withColumns(
            Map.of(
                "item", ColumnType.STRING, "quantity", ColumnType.NUMBER, "requester", ColumnType.STRING, "status",
                ColumnType.STRING));

        assertThat(AppNeedRules.isWithin(fewerColumnsNeed, TABLE_NEED)).isTrue();
        assertThat(AppNeedRules.isWithin(TABLE_NEED, fewerColumnsNeed)).isFalse();
        assertThat(AppNeedRules.isWithin(otherTypeNeed, TABLE_NEED)).isFalse();
    }

    @Test
    void testTableOperations() {
        TableNeed readNeed = new TableNeed(
            "stock", COLUMNS, Set.of(AppDataTableOperation.READ), null, TABLE_NEED.writableColumns(),
            SERVER_SET_VALUES);

        assertThat(AppNeedRules.isWithin(readNeed, TABLE_NEED)).isTrue();
        assertThat(AppNeedRules.isWithin(TABLE_NEED, readNeed)).isFalse();
    }

    @Test
    void testTableWritableColumns() {
        TableNeed fewerWritableColumnsNeed = new TableNeed(
            "stock", COLUMNS, TABLE_NEED.operations(), null, List.of("item"), SERVER_SET_VALUES);

        assertThat(AppNeedRules.isWithin(fewerWritableColumnsNeed, TABLE_NEED)).isTrue();
        assertThat(AppNeedRules.isWithin(TABLE_NEED, fewerWritableColumnsNeed)).isFalse();
    }

    @Test
    void testTableOwnerColumn() {
        TableNeed ownedNeed = withOwnerColumn("requester");

        assertThat(AppNeedRules.isWithin(ownedNeed, ownedNeed)).isTrue();
        assertThat(AppNeedRules.isWithin(ownedNeed, TABLE_NEED)).isTrue();
        assertThat(AppNeedRules.isWithin(TABLE_NEED, ownedNeed)).isFalse();
        assertThat(AppNeedRules.isWithin(withOwnerColumn("status"), ownedNeed)).isFalse();
    }

    @Test
    void testTableServerSetValues() {
        assertThat(
            AppNeedRules.isWithin(
                withServerSetValues(
                    Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Approved"))),
                TABLE_NEED))
                    .isFalse();
        assertThat(
            AppNeedRules.isWithin(
                withServerSetValues(Map.of("status", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null))),
                TABLE_NEED))
                    .isFalse();
        assertThat(AppNeedRules.isWithin(withServerSetValues(Map.of()), TABLE_NEED)).isFalse();
        assertThat(AppNeedRules.isWithin(TABLE_NEED, withServerSetValues(Map.of()))).isFalse();
    }

    @Test
    void testServerSetNumbersAreComparedByValue() {
        TableNeed integerNeed = withServerSetValues(
            Map.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 10)));
        TableNeed decimalNeed = withServerSetValues(
            Map.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, new BigDecimal("10.0"))));
        TableNeed textNeed = withServerSetValues(
            Map.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, "10")));

        assertThat(AppNeedRules.isWithin(integerNeed, decimalNeed)).isTrue();
        assertThat(AppNeedRules.hash(integerNeed)).isEqualTo(AppNeedRules.hash(decimalNeed));
        assertThat(AppNeedRules.isWithin(textNeed, integerNeed)).isFalse();
        assertThat(AppNeedRules.hash(textNeed)).isNotEqualTo(AppNeedRules.hash(integerNeed));
    }

    @Test
    void testConnectionComponentAndVersion() {
        ConnectionNeed confirmedNeed = newConnectionNeed("slack", 1, true);

        assertThat(AppNeedRules.isWithin(confirmedNeed, confirmedNeed)).isTrue();
        assertThat(AppNeedRules.isWithin(newConnectionNeed("github", 1, true), confirmedNeed)).isFalse();
        assertThat(AppNeedRules.isWithin(newConnectionNeed("slack", 2, true), confirmedNeed)).isFalse();
    }

    @Test
    void testConnectionActionsAndTools() {
        ConnectionNeed wideNeed = new ConnectionNeed(
            "slack", 1, List.of("sendMessage", "listChannels"), List.of("search", "post"), false, List.of());
        ConnectionNeed fewerActionsNeed = new ConnectionNeed(
            "slack", 1, List.of("sendMessage"), List.of("search", "post"), false, List.of());
        ConnectionNeed fewerToolsNeed = new ConnectionNeed(
            "slack", 1, List.of("sendMessage", "listChannels"), List.of("search"), false, List.of());

        assertThat(AppNeedRules.isWithin(fewerActionsNeed, wideNeed)).isTrue();
        assertThat(AppNeedRules.isWithin(wideNeed, fewerActionsNeed)).isFalse();
        assertThat(AppNeedRules.isWithin(fewerToolsNeed, wideNeed)).isTrue();
        assertThat(AppNeedRules.isWithin(wideNeed, fewerToolsNeed)).isFalse();
    }

    @Test
    void testConnectionProxy() {
        ConnectionNeed wideNeed = new ConnectionNeed("slack", 1, List.of(), List.of(), true, List.of("GET", "POST"));
        ConnectionNeed fewerMethodsNeed = new ConnectionNeed("slack", 1, List.of(), List.of(), true, List.of("GET"));
        ConnectionNeed noProxyNeed = new ConnectionNeed("slack", 1, List.of(), List.of(), false, List.of());
        ConnectionNeed proxyWithoutMethodsNeed =
            new ConnectionNeed("slack", 1, List.of(), List.of(), true, List.of());

        assertThat(AppNeedRules.isWithin(fewerMethodsNeed, wideNeed)).isTrue();
        assertThat(AppNeedRules.isWithin(wideNeed, fewerMethodsNeed)).isFalse();
        assertThat(AppNeedRules.isWithin(noProxyNeed, wideNeed)).isTrue();
        assertThat(AppNeedRules.isWithin(proxyWithoutMethodsNeed, noProxyNeed)).isFalse();
    }

    @Test
    void testApiCollection() {
        ApiCollectionNeed wideNeed = new ApiCollectionNeed("billing", List.of("GET /invoices", "POST /invoices"));
        ApiCollectionNeed fewerEndpointsNeed = new ApiCollectionNeed("billing", List.of("GET /invoices"));

        assertThat(AppNeedRules.isWithin(fewerEndpointsNeed, wideNeed)).isTrue();
        assertThat(AppNeedRules.isWithin(wideNeed, fewerEndpointsNeed)).isFalse();
        assertThat(AppNeedRules.isWithin(new ApiCollectionNeed("orders", List.of("GET /invoices")), wideNeed))
            .isFalse();
    }

    @Test
    void testMatchTakesTheEqualNeedFirst() {
        Confirmed<TableNeed> widerNeed = new Confirmed<>(TABLE_NEED, 1L);
        Confirmed<TableNeed> equalNeed = new Confirmed<>(withOwnerColumn("requester"), 2L);

        assertThat(
            AppNeedRules.match(withOwnerColumn("requester"), List.of(widerNeed, equalNeed)))
                .contains(equalNeed);
    }

    @Test
    void testMatchOfFittingNeedsWithDifferentFillingsIsMissing() {
        TableNeed need = withOwnerColumn("requester");
        Confirmed<TableNeed> firstNeed = new Confirmed<>(TABLE_NEED, 1L);
        Confirmed<TableNeed> laterNeed = new Confirmed<>(widerTableNeed(), 2L);

        assertThat(AppNeedRules.match(need, List.of(firstNeed, laterNeed))).isEmpty();
        assertThat(AppNeedRules.match(need, List.of(laterNeed, firstNeed))).isEmpty();
    }

    @Test
    void testMatchOfFittingNeedsWithTheSameFillingTakesThatFilling() {
        TableNeed need = withOwnerColumn("requester");
        Confirmed<TableNeed> firstNeed = new Confirmed<>(TABLE_NEED, 1L);
        Confirmed<TableNeed> laterNeed = new Confirmed<>(widerTableNeed(), 1L);

        assertThat(AppNeedRules.match(need, List.of(firstNeed, laterNeed)))
            .map(Confirmed::fillingId)
            .contains(1L);
        assertThat(AppNeedRules.match(need, List.of(laterNeed, firstNeed)))
            .map(Confirmed::fillingId)
            .contains(1L);
    }

    @Test
    void testMatchTakesTheEqualNeedOverFittingNeedsWithOtherFillings() {
        TableNeed need = withOwnerColumn("requester");
        Confirmed<TableNeed> equalNeed = new Confirmed<>(need, 3L);
        Confirmed<TableNeed> firstNeed = new Confirmed<>(TABLE_NEED, 1L);
        Confirmed<TableNeed> laterNeed = new Confirmed<>(widerTableNeed(), 2L);

        assertThat(AppNeedRules.match(need, List.of(firstNeed, laterNeed, equalNeed))).containsSame(equalNeed);
        assertThat(AppNeedRules.match(need, List.of(equalNeed, laterNeed, firstNeed))).containsSame(equalNeed);
    }

    @Test
    void testMissing() {
        WorkflowNeed workflowNeed = new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null);
        ConnectionNeed connectionNeed = newConnectionNeed("slack", 1, false);
        ApiCollectionNeed apiCollectionNeed = new ApiCollectionNeed("billing", List.of("GET /invoices"));

        AppNeeds needs = new AppNeeds(
            Map.of("reject", workflowNeed, "approve", workflowNeed), Map.of("stock", TABLE_NEED),
            Map.of("chat", connectionNeed), Map.of("billing", apiCollectionNeed));

        assertThat(
            getMissingLabels(needs, new ConfirmedNeeds(Map.of(), Map.of(), Map.of(), Map.of()), PROJECT_UUID))
                .containsExactly(
                    "workflow approve", "workflow reject", "table stock", "connection chat", "API collection billing");

        ConfirmedNeeds confirmedNeeds = new ConfirmedNeeds(
            Map.of(
                "approve", List.of(new Confirmed<>(workflowNeed, null)), "reject",
                List.of(new Confirmed<>(workflowNeed, null))),
            Map.of("stock", List.of(new Confirmed<>(TABLE_NEED, 1L))),
            Map.of("chat", List.of(new Confirmed<>(connectionNeed, 2L))),
            Map.of("billing", List.of(new Confirmed<>(apiCollectionNeed, 3L))));

        assertThat(getMissingLabels(needs, confirmedNeeds, PROJECT_UUID)).isEmpty();
    }

    @Test
    void testMissingNeedsCarryTheVersionsOwnNeed() {
        UUID otherProjectUuid = UUID.randomUUID();

        WorkflowNeed confirmedWorkflowNeed = new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null);
        WorkflowNeed movedWorkflowNeed = new WorkflowNeed(otherProjectUuid, WORKFLOW_UUID, null, null);
        ConnectionNeed connectionNeed = newConnectionNeed("slack", 1, false);

        AppNeeds needs = new AppNeeds(
            Map.of("approve", movedWorkflowNeed), Map.of("stock", TABLE_NEED), Map.of("chat", connectionNeed),
            Map.of());

        ConfirmedNeeds confirmedNeeds = new ConfirmedNeeds(
            Map.of("approve", List.of(new Confirmed<>(confirmedWorkflowNeed, null))), Map.of(), Map.of(), Map.of());

        List<MissingNeed> missingNeeds = AppNeedRules.missingNeeds(
            needs, confirmedNeeds, PROJECT_UUID, (need, confirmed) -> null);

        assertThat(missingNeeds).extracting(MissingNeed::label)
            .containsExactly("workflow approve", "table stock", "connection chat");
        assertThat(missingNeeds).extracting(MissingNeed::kind)
            .containsExactly(AppNeedRules.WORKFLOW, AppNeedRules.TABLE, AppNeedRules.CONNECTION);
        assertThat(missingNeeds.get(0)
            .need()).isEqualTo(movedWorkflowNeed);
        assertThat(missingNeeds.get(0)
            .needHash()).isEqualTo(AppNeedRules.hash(movedWorkflowNeed));
        assertThat(missingNeeds.get(1)
            .needHash()).isEqualTo(AppNeedRules.hash(TABLE_NEED));
        assertThat(missingNeeds.get(2)
            .need()).isEqualTo(connectionNeed);
    }

    @Test
    void testAnotherTableUnderTheSameKeyIsMissing() {
        TableNeed otherTableNeed = new TableNeed(
            "orders", COLUMNS, TABLE_NEED.operations(), null, TABLE_NEED.writableColumns(), SERVER_SET_VALUES);

        assertThat(
            getMissingLabels(
                newTableNeeds(TABLE_NEED),
                new ConfirmedNeeds(
                    Map.of(), Map.of("stock", List.of(new Confirmed<>(otherTableNeed, 1L))), Map.of(), Map.of()),
                PROJECT_UUID))
                    .containsExactly("table stock");
    }

    @Test
    void testConfirmedTableWithoutAFillingIsMissing() {
        assertThat(
            getMissingLabels(
                newTableNeeds(TABLE_NEED),
                new ConfirmedNeeds(
                    Map.of(), Map.of("stock", List.of(new Confirmed<>(TABLE_NEED, null))), Map.of(), Map.of()),
                PROJECT_UUID))
                    .containsExactly("table stock");
    }

    @Test
    void testMatchIgnoresATableWithoutAFilling() {
        Confirmed<TableNeed> filledNeed = new Confirmed<>(TABLE_NEED, 1L);

        assertThat(AppNeedRules.match(TABLE_NEED, List.of(new Confirmed<>(TABLE_NEED, null), filledNeed)))
            .contains(filledNeed);
    }

    @Test
    void testWorkflowOfTheAppsProjectNeedsARowWithoutAFilling() {
        WorkflowNeed need = new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null);

        assertWorkflowConfirmed(need, null, true);
        assertWorkflowConfirmed(need, 5L, false);
    }

    @Test
    void testWorkflowOfAnotherProjectNeedsARowWithAFilling() {
        WorkflowNeed need = new WorkflowNeed(OTHER_PROJECT_UUID, WORKFLOW_UUID, null, null);

        assertWorkflowConfirmed(need, 5L, true);
        assertWorkflowConfirmed(need, null, false);
    }

    @Test
    void testOrderDoesNotChangeTheHash() {
        Map<String, ColumnType> reversedColumns = new LinkedHashMap<>();

        reversedColumns.put("status", ColumnType.STRING);
        reversedColumns.put("requester", ColumnType.STRING);
        reversedColumns.put("quantity", ColumnType.INTEGER);
        reversedColumns.put("item", ColumnType.STRING);

        TableNeed reversedNeed = new TableNeed(
            "stock", reversedColumns,
            new LinkedHashSet<>(List.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ)), null,
            List.of("quantity", "item"), SERVER_SET_VALUES);

        assertThat(AppNeedRules.hash(reversedNeed)).isEqualTo(AppNeedRules.hash(TABLE_NEED));
        assertThat(AppNeedRules.hash(newTableNeeds(reversedNeed)))
            .isEqualTo(AppNeedRules.hash(newTableNeeds(TABLE_NEED)));
        assertThat(
            AppNeedRules.hash(new ConnectionNeed("slack", 1, List.of("a", "b"), List.of("c", "d"), true,
                List.of("GET", "POST"))))
                    .isEqualTo(
                        AppNeedRules.hash(new ConnectionNeed("slack", 1, List.of("b", "a"), List.of("d", "c"), true,
                            List.of("POST", "GET"))));
        assertThat(AppNeedRules.hash(new ApiCollectionNeed("billing", List.of("a", "b"))))
            .isEqualTo(AppNeedRules.hash(new ApiCollectionNeed("billing", List.of("b", "a"))));
    }

    @Test
    void testSchemasDoNotChangeTheHash() {
        WorkflowNeed need = new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null);
        WorkflowNeed changedNeed = new WorkflowNeed(
            PROJECT_UUID, WORKFLOW_UUID, Map.of("type", "object"), Map.of("type", "string"));

        assertThat(AppNeedRules.hash(changedNeed)).isEqualTo(AppNeedRules.hash(need));
        assertThat(AppNeedRules.hash(new WorkflowNeed(UUID.randomUUID(), WORKFLOW_UUID, null, null)))
            .isNotEqualTo(AppNeedRules.hash(need));
    }

    @Test
    void testHashWithSchemasCoversTheSchemas() {
        Map<String, Object> schema = new LinkedHashMap<>();

        schema.put("type", "object");
        schema.put("properties", Map.of("title", Map.of("type", "string")));

        Map<String, Object> reorderedSchema = new LinkedHashMap<>();

        reorderedSchema.put("properties", Map.of("title", Map.of("type", "string")));
        reorderedSchema.put("type", "object");

        Map<String, Object> changedSchema = Map.of(
            "type", "object", "properties", Map.of("title", Map.of("type", "number")));

        String hash = AppNeedRules.hashWithSchemas(newWorkflowNeeds(schema, schema));

        assertThat(AppNeedRules.hashWithSchemas(newWorkflowNeeds(reorderedSchema, reorderedSchema))).isEqualTo(hash);
        assertThat(
            List.of(
                hash, AppNeedRules.hashWithSchemas(newWorkflowNeeds(changedSchema, schema)),
                AppNeedRules.hashWithSchemas(newWorkflowNeeds(schema, changedSchema)),
                AppNeedRules.hashWithSchemas(newWorkflowNeeds(schema, null)),
                AppNeedRules.hashWithSchemas(newWorkflowNeeds(null, schema)),
                AppNeedRules.hashWithSchemas(newWorkflowNeeds(null, null)),
                AppNeedRules.hashWithSchemas(AppNeeds.empty()))).doesNotHaveDuplicates();
    }

    @Test
    void testHashSurvivesStoring() {
        AppNeeds needs = new AppNeeds(
            Map.of("approve", new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, Map.of("type", "object"), null)),
            Map.of(
                "stock",
                withServerSetValues(
                    Map.of(
                        "quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 10.50), "status",
                        new AppServerSetValue(AppServerSetValueType.CONSTANT, "Čeka")))),
            Map.of("chat", newConnectionNeed("slack", 1, true)),
            Map.of("billing", new ApiCollectionNeed("billing", List.of("GET /invoices"))));

        AppNeeds storedNeeds = JsonUtils.read(JsonUtils.write(needs), AppNeeds.class);

        assertThat(AppNeedRules.hash(storedNeeds)).isEqualTo(AppNeedRules.hash(needs));
        assertThat(AppNeedRules.hash(AppNeeds.empty())).isNotEqualTo(AppNeedRules.hash(needs));
    }

    @Test
    void testHashIsTheSameInEveryRelease() {
        TableNeed need = new TableNeed(
            "stock", COLUMNS, TABLE_NEED.operations(), "requester", List.of("item"),
            Map.of(
                "quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, new BigDecimal("1.2E+3")), "status",
                new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting")));

        assertThat(AppNeedRules.hash(newTableNeeds(need)))
            .isEqualTo("3464c6c16b627a41cb10f8d8ad9a90d111d9180501b9d6e75e4fb5117887b249");
    }

    @Test
    void testHashOfNeedsWithoutAgentsIsUnchanged() {
        TableNeed need = new TableNeed(
            "stock", COLUMNS, TABLE_NEED.operations(), "requester", List.of("item"),
            Map.of(
                "quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, new BigDecimal("1.2E+3")), "status",
                new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting")));
        Map<String, TableNeed> tables = Map.of("stock", need);

        AppNeeds needsWithEmptyAgents = new AppNeeds(Map.of(), tables, Map.of(), Map.of(), Map.of());
        AppNeeds needsWithNullAgents = new AppNeeds(Map.of(), tables, Map.of(), Map.of(), null);

        for (AppNeeds needs : List.of(newTableNeeds(need), needsWithEmptyAgents, needsWithNullAgents)) {
            assertThat(AppNeedRules.hash(needs))
                .isEqualTo("3464c6c16b627a41cb10f8d8ad9a90d111d9180501b9d6e75e4fb5117887b249");
        }

        assertThat(AppNeedRules.hashWithSchemas(needsWithEmptyAgents))
            .isEqualTo(AppNeedRules.hashWithSchemas(newTableNeeds(need)));
    }

    @Test
    void testLabelOfAnAgentIsNotInTheHash() {
        AgentNeed need = new AgentNeed(PROJECT_UUID, AGENT_UUID, "A");
        AgentNeed renamedNeed = new AgentNeed(PROJECT_UUID, AGENT_UUID, "B");
        AgentNeed needWithoutLabel = new AgentNeed(PROJECT_UUID, AGENT_UUID, null);

        for (AgentNeed otherNeed : List.of(renamedNeed, needWithoutLabel)) {
            assertThat(AppNeedRules.hash(otherNeed)).isEqualTo(AppNeedRules.hash(need));
            assertThat(AppNeedRules.hash(newAgentNeeds("helper", otherNeed)))
                .isEqualTo(AppNeedRules.hash(newAgentNeeds("helper", need)));
            assertThat(AppNeedRules.hashWithSchemas(newAgentNeeds("helper", otherNeed)))
                .isEqualTo(AppNeedRules.hashWithSchemas(newAgentNeeds("helper", need)));
        }
    }

    @Test
    void testHashChangesWithTheAgent() {
        AgentNeed need = new AgentNeed(PROJECT_UUID, AGENT_UUID, "Order helper");
        AppNeeds needsWithTheAgentAsWorkflow = new AppNeeds(
            Map.of("helper", new WorkflowNeed(PROJECT_UUID, AGENT_UUID, null, null)), Map.of(), Map.of(), Map.of());

        assertThat(
            List.of(
                AppNeedRules.hash(AppNeeds.empty()), AppNeedRules.hash(newAgentNeeds("helper", need)),
                AppNeedRules.hash(newAgentNeeds("support", need)),
                AppNeedRules.hash(newAgentNeeds("helper", new AgentNeed(OTHER_PROJECT_UUID, AGENT_UUID, null))),
                AppNeedRules.hash(newAgentNeeds("helper", new AgentNeed(PROJECT_UUID, WORKFLOW_UUID, null))),
                AppNeedRules.hash(needsWithTheAgentAsWorkflow))).doesNotHaveDuplicates();
        assertThat(AppNeedRules.hashWithSchemas(newAgentNeeds("helper", need)))
            .isNotEqualTo(AppNeedRules.hashWithSchemas(AppNeeds.empty()));
    }

    @ParameterizedTest
    @CsvSource({
        "true,,true", "true,12,false", "false,12,true", "false,,false"
    })
    void testMatchAgent(boolean sameProject, @Nullable Long fillingId, boolean confirmed) {
        AgentNeed need = new AgentNeed(sameProject ? PROJECT_UUID : OTHER_PROJECT_UUID, AGENT_UUID, "Order helper");
        AgentNeed otherAgentNeed = new AgentNeed(need.projectUuid(), WORKFLOW_UUID, "Order helper");
        AgentNeed otherProjectNeed = new AgentNeed(UUID.randomUUID(), AGENT_UUID, "Order helper");

        List<Confirmed<AgentNeed>> confirmedNeeds = List.of(
            new Confirmed<>(new AgentNeed(need.projectUuid(), AGENT_UUID, "Helper"), fillingId));

        assertThat(AppNeedRules.match(need, confirmedNeeds, PROJECT_UUID)
            .isPresent()).isEqualTo(confirmed);
        assertThat(AppNeedRules.match(otherAgentNeed, confirmedNeeds, PROJECT_UUID)).isEmpty();
        assertThat(AppNeedRules.match(otherProjectNeed, confirmedNeeds, PROJECT_UUID)).isEmpty();
        assertThat(AppNeedRules.isWithin(need, otherAgentNeed)).isFalse();
        assertThat(AppNeedRules.isWithin(need, otherProjectNeed)).isFalse();
    }

    @Test
    void testMissingAgents() {
        AppNeeds needs = new AppNeeds(
            Map.of("orders", new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null)), Map.of("stock", TABLE_NEED),
            Map.of(), Map.of(), Map.of("helper", new AgentNeed(PROJECT_UUID, AGENT_UUID, "Order helper")));

        ConfirmedNeeds noConfirmedNeeds = new ConfirmedNeeds(Map.of(), Map.of(), Map.of(), Map.of());
        ConfirmedNeeds confirmedNeeds = new ConfirmedNeeds(
            Map.of(), Map.of("stock", List.of(new Confirmed<>(TABLE_NEED, 1L))), Map.of(), Map.of(), Map.of());

        assertThat(getMissingLabels(needs, noConfirmedNeeds, PROJECT_UUID))
            .containsExactly("workflow orders", "agent helper", "table stock");
        assertThat(getMissingLabels(needs, confirmedNeeds, PROJECT_UUID))
            .containsExactly("workflow orders", "agent helper");
        assertThat(AppNeedRules.missingNeeds(needs, confirmedNeeds, PROJECT_UUID, (need, confirmed) -> null))
            .extracting(MissingNeed::kind)
            .containsExactly(AppNeedRules.WORKFLOW, AppNeedRules.AGENT);
    }

    @Test
    void testHashOfANeedWithoutLinksIsTheSameInEveryRelease() {
        assertThat(AppNeedRules.hash(TABLE_NEED))
            .isEqualTo("28034e346e366eb0cd7839860f2cc844677130178cce41d0546e71c7bb80244a");
    }

    @Test
    void testHashOfANeedWithLinks() {
        Map<String, ColumnType> reversedColumns = new LinkedHashMap<>();

        reversedColumns.put("name", ColumnType.STRING);
        reversedColumns.put("city", ColumnType.STRING);

        Map<String, ColumnType> columns = new LinkedHashMap<>();

        columns.put("city", ColumnType.STRING);
        columns.put("name", ColumnType.STRING);

        String hash = AppNeedRules.hash(withCustomerLink(new LinkNeed("customers", columns, "name")));

        assertThat(AppNeedRules.hash(withCustomerLink(new LinkNeed("customers", reversedColumns, "name"))))
            .isEqualTo(hash);
        assertThat(
            List.of(
                hash, AppNeedRules.hash(withLinks(Map.of())),
                AppNeedRules.hash(withLinks(Map.of("supplier", CUSTOMER_LINK))),
                AppNeedRules.hash(withCustomerLink(new LinkNeed("clients", columns, "name"))),
                AppNeedRules.hash(withCustomerLink(new LinkNeed("customers", columns, "city"))),
                AppNeedRules.hash(withCustomerLink(new LinkNeed("customers", columns, null))),
                AppNeedRules.hash(
                    withCustomerLink(new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name"))),
                AppNeedRules.hash(
                    withCustomerLink(
                        new LinkNeed(
                            "customers", Map.of("name", ColumnType.STRING, "city", ColumnType.NUMBER), "name")))))
                                .doesNotHaveDuplicates();
    }

    @Test
    void testHashDoesNotDependOnTheOrderOfTheLinks() {
        LinkNeed supplierLink = new LinkNeed("suppliers", Map.of("name", ColumnType.STRING), "name");

        Map<String, LinkNeed> links = new LinkedHashMap<>();

        links.put("customer", CUSTOMER_LINK);
        links.put("supplier", supplierLink);

        Map<String, LinkNeed> reversedLinks = new LinkedHashMap<>();

        reversedLinks.put("supplier", supplierLink);
        reversedLinks.put("customer", CUSTOMER_LINK);

        assertThat(AppNeedRules.hash(withLinks(reversedLinks))).isEqualTo(AppNeedRules.hash(withLinks(links)));
    }

    @Test
    void testStoredNeedWithoutLinksHasNone() {
        String json = """
            {"tableName": "stock", "columns": {"item": "STRING"}, "operations": ["READ"], "ownerColumn": null,
             "writableColumns": [], "serverSetValues": {}}
            """;

        TableNeed need = JsonUtils.read(json, TableNeed.class);

        assertThat(need.links()).isEmpty();
        assertThat(need).isEqualTo(
            new TableNeed(
                "stock", Map.of("item", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(),
                Map.of()));

        TableNeed nullLinksNeed = JsonUtils.read(
            json.replace("\"serverSetValues\": {}", "\"serverSetValues\": {}, \"links\": null"), TableNeed.class);

        assertThat(nullLinksNeed).isEqualTo(need);
        assertThat(AppNeedRules.hash(nullLinksNeed)).isEqualTo(AppNeedRules.hash(need));
    }

    @Test
    void testANeedWithoutLinksIsWrittenWithoutThem() {
        assertThat(JsonUtils.write(TABLE_NEED)).doesNotContain("links");
        assertThat(JsonUtils.write(withLinks(Map.of()))).doesNotContain("links");
        assertThat(JsonUtils.write(withCustomerLink(CUSTOMER_LINK))).contains("\"links\":{\"customer\":");
    }

    @Test
    void testStoredLinksWithNullAndUnknownValuesCanBeRead() {
        TableNeed need = JsonUtils.read(
            """
                {"tableName": "stock", "columns": {"customer": "LINK"}, "operations": ["READ"], "ownerColumn": null,
                 "writableColumns": [], "serverSetValues": {}, "links": {
                   "customer": {"tableName": "customers", "columns": {"name": "STRING", "city": null},
                     "labelColumn": null, "other": 1},
                   "supplier": null,
                   "owner": {"tableName": null, "columns": null}}}
                """,
            TableNeed.class);

        Map<String, LinkNeed> links = need.links();

        LinkNeed customerLink = links.get("customer");

        assertThat(links).containsOnlyKeys("customer", "supplier", "owner");
        assertThat(links.get("supplier")).isNull();
        assertThat(customerLink.columns()).containsOnlyKeys("name", "city")
            .containsEntry("name", ColumnType.STRING)
            .containsEntry("city", null);
        assertThat(links.get("owner")).isEqualTo(new LinkNeed(null, Map.of(), null));
        assertThat(AppNeedRules.hash(need)).hasSize(64);
        assertThat(AppNeedRules.isWithin(need, withLinks(Map.of()))).isFalse();
        assertThat(AppNeedRules.isWithin(need, need)).isFalse();
        assertThat(AppNeedRules.isWithin(withCustomerLink(CUSTOMER_LINK), need)).isFalse();

        TableNeed needWithoutLinks = JsonUtils.read(
            """
                {"tableName": "stock", "columns": {}, "operations": [], "ownerColumn": null, "writableColumns": [],
                 "serverSetValues": {}, "links": null}
                """,
            TableNeed.class);

        assertThat(needWithoutLinks.links()).isEmpty();
    }

    @Test
    void testLinksSurviveStoring() {
        AppNeeds needs = newTableNeeds(withCustomerLink(CUSTOMER_LINK));

        AppNeeds storedNeeds = JsonUtils.read(JsonUtils.write(needs), AppNeeds.class);

        assertThat(storedNeeds).isEqualTo(needs);
        assertThat(AppNeedRules.hash(storedNeeds)).isEqualTo(AppNeedRules.hash(needs));
    }

    @Test
    void testTableLinks() {
        TableNeed confirmedNeed = withCustomerLink(CUSTOMER_LINK);

        assertThat(AppNeedRules.isWithin(confirmedNeed, confirmedNeed)).isTrue();
        assertThat(
            AppNeedRules.isWithin(
                withCustomerLink(new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")), confirmedNeed))
                    .isTrue();
        assertThat(AppNeedRules.isWithin(TABLE_NEED, confirmedNeed)).isTrue();

        assertLinkNotWithin(
            new LinkNeed(
                "customers",
                Map.of("name", ColumnType.STRING, "city", ColumnType.STRING, "phone", ColumnType.STRING), "name"));
        assertLinkNotWithin(
            new LinkNeed("customers", Map.of("name", ColumnType.STRING, "city", ColumnType.NUMBER), "name"));
        assertLinkNotWithin(new LinkNeed("clients", CUSTOMER_LINK.columns(), "name"));
        assertLinkNotWithin(new LinkNeed("Customers", CUSTOMER_LINK.columns(), "name"));
        assertLinkNotWithin(new LinkNeed(null, CUSTOMER_LINK.columns(), "name"));
        assertLinkNotWithin(new LinkNeed("customers", CUSTOMER_LINK.columns(), "city"));
        assertLinkNotWithin(new LinkNeed("customers", CUSTOMER_LINK.columns(), "Name"));
        assertLinkNotWithin(new LinkNeed("customers", CUSTOMER_LINK.columns(), null));
        assertLinkNotWithin(new LinkNeed("customers", Map.of("Name", ColumnType.STRING), "name"));
    }

    @Test
    void testALinkThatWasNotConfirmedIsNotWithin() {
        TableNeed confirmedNeed = withCustomerLink(CUSTOMER_LINK);

        assertThat(AppNeedRules.isWithin(confirmedNeed, withLinks(Map.of()))).isFalse();
        assertThat(AppNeedRules.isWithin(withLinks(Map.of("Customer", CUSTOMER_LINK)), confirmedNeed)).isFalse();
        assertThat(
            AppNeedRules.isWithin(
                withLinks(Map.of("customer", CUSTOMER_LINK, "supplier", CUSTOMER_LINK)), confirmedNeed)).isFalse();
        assertThat(
            AppNeedRules.isWithin(
                withCustomerLink(CUSTOMER_LINK),
                withCustomerLink(new LinkNeed("customers", CUSTOMER_LINK.columns(), null)))).isFalse();
    }

    @Test
    void testMatchRefusesANeedThatShowsMoreOfALinkedTable() {
        Confirmed<TableNeed> confirmedNeed = new Confirmed<>(
            withCustomerLink(new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")), 1L);

        assertThat(AppNeedRules.match(withCustomerLink(CUSTOMER_LINK), List.of(confirmedNeed))).isEmpty();
        assertThat(AppNeedRules.match(confirmedNeed.need(), List.of(confirmedNeed))).contains(confirmedNeed);
    }

    @Test
    void testMatchRefusesWiderRowsWhoseLinksPointToDifferentTables() {
        LinkNeed nameLink = new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name");
        LinkNeed phoneLink = new LinkNeed(
            "customers", Map.of("name", ColumnType.STRING, "phone", ColumnType.STRING), "name");

        TableNeed need = withCustomerLink(nameLink);
        Confirmed<TableNeed> cityRow = new Confirmed<>(
            withCustomerLink(CUSTOMER_LINK), 1L, Map.of("customer", 10L));
        Confirmed<TableNeed> phoneRow = new Confirmed<>(withCustomerLink(phoneLink), 1L, Map.of("customer", 20L));
        Confirmed<TableNeed> samePhoneRow = new Confirmed<>(
            withCustomerLink(phoneLink), 1L, Map.of("customer", 10L));
        Confirmed<TableNeed> rowWithoutId = new Confirmed<>(withCustomerLink(phoneLink), 1L);

        assertThat(AppNeedRules.match(need, List.of(cityRow, phoneRow))).isEmpty();
        assertThat(AppNeedRules.match(need, List.of(cityRow, rowWithoutId))).isEmpty();
        assertThat(AppNeedRules.match(need, List.of(cityRow, samePhoneRow))).contains(cityRow);
    }

    @Test
    void testMatchIgnoresTheTablesOfLinksTheNeedDoesNotHave() {
        LinkNeed supplierLink = new LinkNeed("suppliers", Map.of("name", ColumnType.STRING), "name");

        Map<String, LinkNeed> links = Map.of("customer", CUSTOMER_LINK, "supplier", supplierLink);

        Confirmed<TableNeed> firstRow = new Confirmed<>(
            withLinks(links), 1L, Map.of("customer", 10L, "supplier", 30L));
        Confirmed<TableNeed> secondRow = new Confirmed<>(
            withCustomerLink(CUSTOMER_LINK), 1L, Map.of("customer", 10L));
        TableNeed need = withCustomerLink(new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name"));

        assertThat(AppNeedRules.match(need, List.of(firstRow, secondRow))).contains(firstRow);
    }

    @Test
    void testMatchPrefersTheEqualNeedAlsoWhenAWiderRowPointsToAnotherTable() {
        TableNeed need = withCustomerLink(new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name"));

        Confirmed<TableNeed> widerRow = new Confirmed<>(
            withCustomerLink(CUSTOMER_LINK), 1L, Map.of("customer", 10L));
        Confirmed<TableNeed> equalRow = new Confirmed<>(need, 1L, Map.of("customer", 20L));

        assertThat(AppNeedRules.match(need, List.of(widerRow, equalRow))).contains(equalRow);
    }

    @Test
    void testANeedWithAMovedLinkIsMissingWithItsLinkColumn() {
        TableNeed need = withCustomerLink(CUSTOMER_LINK);
        Confirmed<TableNeed> row = new Confirmed<>(need, 1L, Map.of("customer", 10L));
        ConfirmedNeeds confirmedNeeds = new ConfirmedNeeds(
            Map.of(), Map.of("stock", List.of(row)), Map.of(), Map.of());

        List<MissingNeed> missingNeeds = AppNeedRules.missingNeeds(
            newTableNeeds(need), confirmedNeeds, PROJECT_UUID,
            (tableNeed, confirmed) -> tableNeed.equals(need) && confirmed.equals(row) ? "customer" : null);

        assertThat(missingNeeds).containsExactly(
            new MissingNeed(AppNeedRules.TABLE, "stock", AppNeedRules.hash(need), need, "table stock", "customer"));
        assertThat(getMissingLabels(newTableNeeds(need), confirmedNeeds, PROJECT_UUID)).isEmpty();
        assertThat(
            AppNeedRules.missingNeeds(
                newTableNeeds(need), new ConfirmedNeeds(Map.of(), Map.of(), Map.of(), Map.of()), PROJECT_UUID,
                (tableNeed, confirmed) -> "customer"))
                    .extracting(MissingNeed::linkColumn)
                    .containsOnlyNulls();
    }

    private static void assertLinkNotWithin(LinkNeed linkNeed) {
        assertThat(AppNeedRules.isWithin(withCustomerLink(linkNeed), withCustomerLink(CUSTOMER_LINK))).isFalse();
    }

    private static void assertWorkflowConfirmed(WorkflowNeed need, @Nullable Long fillingId, boolean confirmed) {
        List<Confirmed<WorkflowNeed>> confirmedNeeds = List.of(new Confirmed<>(need, fillingId));

        List<String> missingNeeds = getMissingLabels(
            new AppNeeds(Map.of("approve", need), Map.of(), Map.of(), Map.of()),
            new ConfirmedNeeds(Map.of("approve", confirmedNeeds), Map.of(), Map.of(), Map.of()), PROJECT_UUID);

        if (confirmed) {
            assertThat(missingNeeds).isEmpty();
            assertThat(AppNeedRules.match(need, confirmedNeeds, PROJECT_UUID)).contains(confirmedNeeds.getFirst());
        } else {
            assertThat(missingNeeds).containsExactly("workflow approve");
            assertThat(AppNeedRules.match(need, confirmedNeeds, PROJECT_UUID)).isEmpty();
        }
    }

    @Test
    void testOnlyTheTablesOfLinksWithinTheConfirmedOnesCount() {
        Map<String, LinkNeed> confirmedLinks = new LinkedHashMap<>();

        confirmedLinks.put("customer", CUSTOMER_LINK);
        confirmedLinks.put("supplier", null);

        Confirmed<TableNeed> confirmedNeed = new Confirmed<>(
            withLinks(confirmedLinks), 1L, Map.of("customer", 10L, "supplier", 30L));

        LinkNeed narrowerLink = new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name");
        LinkNeed widerLink = new LinkNeed(
            "customers",
            Map.of("name", ColumnType.STRING, "city", ColumnType.STRING, "phone", ColumnType.STRING), "name");
        LinkNeed otherTableLink = new LinkNeed("suppliers", CUSTOMER_LINK.columns(), "name");
        LinkNeed otherLabelLink = new LinkNeed("customers", CUSTOMER_LINK.columns(), "city");

        for (LinkNeed link : List.of(CUSTOMER_LINK, narrowerLink)) {
            assertThat(
                AppNeedRules.getLinkedDataTableIds(
                    withLinks(Map.of("customer", link, "supplier", CUSTOMER_LINK)), confirmedNeed))
                        .isEqualTo(Map.of("customer", 10L));
        }

        for (LinkNeed link : List.of(widerLink, otherTableLink, otherLabelLink)) {
            assertThat(AppNeedRules.getLinkedDataTableIds(withCustomerLink(link), confirmedNeed)).isEmpty();
        }

        assertThat(
            AppNeedRules.getLinkedDataTableIds(
                withCustomerLink(CUSTOMER_LINK), new Confirmed<>(withCustomerLink(CUSTOMER_LINK), 1L))).isEmpty();
    }

    private static List<String> getMissingLabels(AppNeeds needs, ConfirmedNeeds confirmedNeeds, UUID appProjectUuid) {
        return AppNeedRules.missingNeeds(needs, confirmedNeeds, appProjectUuid, (need, confirmed) -> null)
            .stream()
            .map(MissingNeed::label)
            .toList();
    }

    private static AppNeeds newAgentNeeds(String key, AgentNeed agentNeed) {
        return new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(key, agentNeed));
    }

    private static ConnectionNeed newConnectionNeed(
        String componentName, int connectionVersion, boolean proxyEnabled) {

        return new ConnectionNeed(
            componentName, connectionVersion, List.of("sendMessage"), List.of("search"), proxyEnabled,
            proxyEnabled ? List.of("GET") : List.of());
    }

    private static AppNeeds newTableNeeds(TableNeed tableNeed) {
        return new AppNeeds(Map.of(), Map.of("stock", tableNeed), Map.of(), Map.of());
    }

    private static AppNeeds newWorkflowNeeds(
        @Nullable Map<String, Object> inputSchema, @Nullable Map<String, Object> outputSchema) {

        return new AppNeeds(
            Map.of("approve", new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, inputSchema, outputSchema)), Map.of(),
            Map.of(), Map.of());
    }

    private static TableNeed withColumns(Map<String, ColumnType> columns) {
        return new TableNeed(
            "stock", columns, TABLE_NEED.operations(), null, TABLE_NEED.writableColumns(), SERVER_SET_VALUES);
    }

    private static TableNeed widerTableNeed() {
        return new TableNeed(
            "stock", COLUMNS, TABLE_NEED.operations(), null, List.of("item", "quantity", "requester"),
            SERVER_SET_VALUES);
    }

    private static TableNeed withCustomerLink(LinkNeed linkNeed) {
        return withLinks(Map.of("customer", linkNeed));
    }

    private static TableNeed withLinks(Map<String, LinkNeed> links) {
        Map<String, ColumnType> columns = new LinkedHashMap<>(COLUMNS);

        columns.put("customer", ColumnType.LINK);
        columns.put("supplier", ColumnType.LINK);

        return new TableNeed(
            "stock", columns, TABLE_NEED.operations(), null, TABLE_NEED.writableColumns(), SERVER_SET_VALUES, links);
    }

    private static TableNeed withOwnerColumn(@Nullable String ownerColumn) {
        return new TableNeed(
            "stock", COLUMNS, TABLE_NEED.operations(), ownerColumn, TABLE_NEED.writableColumns(), SERVER_SET_VALUES);
    }

    private static TableNeed withServerSetValues(Map<String, AppServerSetValue> serverSetValues) {
        return new TableNeed(
            "stock", COLUMNS, TABLE_NEED.operations(), null, TABLE_NEED.writableColumns(), serverSetValues);
    }
}
