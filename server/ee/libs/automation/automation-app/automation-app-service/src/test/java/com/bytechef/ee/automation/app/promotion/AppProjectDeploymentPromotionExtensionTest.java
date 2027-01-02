/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppProjectDeploymentPromotionExtensionTest {

    private static final AppTableVisitors BYTECHEF_VISITORS = new AppTableVisitors(false, false);
    private static final TableNeed ITEMS_NEED = new TableNeed(
        "items", Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());

    @Test
    void testConfirmedNeedsWithoutLinksKeepTheirHash() {
        ConfirmedNeeds confirmedNeeds = new ConfirmedNeeds(
            Map.of(), Map.of("items", List.of(new Confirmed<>(ITEMS_NEED, 1051L))),
            Map.of(
                "chat",
                List.of(
                    new Confirmed<>(
                        new ConnectionNeed("slack", 1, List.of("sendMessage"), List.of(), false, List.of()), 7L))),
            Map.of());

        assertThat(AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(confirmedNeeds))
            .isEqualTo("1a2bcdbe2edf20bef481eae2cc7d0030bad0876ff6c5f863ca2d77bdf11dddc5");
    }

    @Test
    void testFingerprintWithoutAgentsIsUnchanged() {
        assertThat(AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(newConfirmedNeeds(Map.of())))
            .isEqualTo("1a2bcdbe2edf20bef481eae2cc7d0030bad0876ff6c5f863ca2d77bdf11dddc5");
    }

    @Test
    void testFingerprintChangesWhenAnAgentIsConfirmed() {
        AgentNeed agentNeed = new AgentNeed(
            UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001"), "5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0004", null);

        String hashWithoutAgents = AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(
            newConfirmedNeeds(Map.of()));
        String hash = AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(
            newConfirmedNeeds(Map.of("helper", List.of(new Confirmed<>(agentNeed, 1L)))));

        assertThat(hash)
            .isNotEqualTo(hashWithoutAgents)
            .isNotEqualTo(
                AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(
                    newConfirmedNeeds(Map.of("helper", List.of(new Confirmed<>(agentNeed, 2L))))));
    }

    private static ConfirmedNeeds newConfirmedNeeds(Map<String, List<Confirmed<AgentNeed>>> agents) {
        ConnectionNeed connectionNeed = new ConnectionNeed(
            "slack", 1, List.of("sendMessage"), List.of(), false, List.of());

        return new ConfirmedNeeds(
            Map.of(), Map.of("items", List.of(new Confirmed<>(ITEMS_NEED, 1051L))),
            Map.of("chat", List.of(new Confirmed<>(connectionNeed, 7L))), Map.of(), agents);
    }

    @Test
    void testTheIdsOfLinkedTablesCountInTheHash() {
        String hashWithoutIds = hashItems(Map.of());

        assertThat(hashItems(Map.of("customer", 10L)))
            .isEqualTo(hashItems(Map.of("customer", 10L)))
            .isNotEqualTo(hashItems(Map.of("customer", 20L)))
            .isNotEqualTo(hashItems(Map.of("supplier", 10L)))
            .isNotEqualTo(hashWithoutIds);
    }

    @Test
    void testATableNeedSaysOnlyWhatItsLinkOpens() {
        String shown = "column customer also shows name, city of its entry in \"customers\"";
        String searchable = "everyone who can use the app can search and see every entry in \"customers\": name, city";

        assertThat(describeRequests(Set.of(AppDataTableOperation.READ), List.of()))
            .isEqualTo("table requests (" + shown + ")");
        assertThat(
            describeRequests(Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), List.of("customer")))
                .isEqualTo("table requests (" + shown + "; " + searchable + ")");
        assertThat(describeRequests(Set.of(AppDataTableOperation.UPDATE), List.of("CUSTOMER")))
            .isEqualTo("table requests (" + searchable + ")");
        assertThat(describeRequests(Set.of(AppDataTableOperation.CREATE), List.of("title")))
            .isEqualTo("table requests");
        assertThat(describeRequests(Set.of(AppDataTableOperation.DELETE), List.of("customer")))
            .isEqualTo("table requests");
    }

    @Test
    void testATableNeedNamesEachOfItsLinksInOrder() {
        LinkNeed supplierLink = new LinkNeed("suppliers", Map.of("title", ColumnType.STRING), "title");
        LinkNeed customerLink = new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name");

        TableNeed need = new TableNeed(
            "requests", Map.of("customer", ColumnType.LINK, "supplier", ColumnType.LINK),
            Set.of(AppDataTableOperation.READ), null, List.of(), Map.of(),
            Map.of("supplier", supplierLink, "customer", customerLink));

        assertThat(AppProjectDeploymentPromotionExtension.describeTableNeed("table requests", need, BYTECHEF_VISITORS))
            .isEqualTo(
                "table requests (column customer also shows name of its entry in \"customers\"; "
                    + "column supplier also shows title of its entry in \"suppliers\")");
    }

    @Test
    void testATableNeedWithoutLinksKeepsItsLabel() {
        assertThat(
            AppProjectDeploymentPromotionExtension.describeTableNeed("table items", ITEMS_NEED, BYTECHEF_VISITORS))
                .isEqualTo("table items");
    }

    @Test
    void testAStandaloneAppSaysWhatWhoeverItLetsInCanDoWithTheRows() {
        assertThat(describeForVisitors(Set.of(AppDataTableOperation.READ), null, Map.of(), true))
            .isEqualTo("table requests (whoever the app lets in can see these rows)");
        assertThat(describeForVisitors(Set.of(AppDataTableOperation.values()), null, Map.of(), true))
            .isEqualTo("table requests (whoever the app lets in can see, add, change and delete these rows)");
        assertThat(
            describeForVisitors(
                Set.of(AppDataTableOperation.DELETE, AppDataTableOperation.UPDATE), null, Map.of(), false))
                    .isEqualTo("table requests (whoever the app lets in can change and delete these rows)");
        assertThat(describeForVisitors(Set.of(AppDataTableOperation.CREATE), null, Map.of(), false))
            .isEqualTo("table requests (whoever the app lets in can add rows to this table)");
        assertThat(describeForVisitors(Set.of(), null, Map.of(), true)).isEqualTo("table requests");
    }

    @Test
    void testATableThatDependsOnThePersonNeedsSignInOnlyWhereItIsSwitchedOff() {
        String signIn = "this table needs sign-in, which is switched off for this app";

        Map<String, AppServerSetValue> callerId = Map.of(
            "created_by", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null));
        Map<String, AppServerSetValue> constant = Map.of(
            "status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "new"));

        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.CREATE);

        assertThat(describeForVisitors(operations, "owner_id", Map.of(), true))
            .isEqualTo("table requests (" + signIn + ")");
        assertThat(describeForVisitors(operations, "owner_id", Map.of(), false)).isEqualTo("table requests");
        assertThat(describeForVisitors(operations, null, callerId, true))
            .isEqualTo("table requests (whoever the app lets in can add rows to this table; " + signIn + ")");
        assertThat(describeForVisitors(operations, null, constant, true))
            .isEqualTo("table requests (whoever the app lets in can add rows to this table)");
    }

    @Test
    void testTheSearchOfALinkNamesWhoeverTheAppLetsInUnlessTheTableHasAnOwnerColumn() {
        LinkNeed link = new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name");

        AppTableVisitors visitors = new AppTableVisitors(true, false);

        assertThat(
            AppProjectDeploymentPromotionExtension.describeTableNeed(
                "table requests", linkedNeed(null, link), visitors))
                    .isEqualTo(
                        "table requests (whoever the app lets in can add rows to this table; "
                            + "whoever the app lets in can search and see every entry in \"customers\": name)");
        assertThat(
            AppProjectDeploymentPromotionExtension.describeTableNeed(
                "table requests", linkedNeed("owner_id", link), visitors))
                    .isEqualTo(
                        "table requests (everyone who can use the app can search and see every entry in "
                            + "\"customers\": name)");
    }

    private static String describeForVisitors(
        Set<AppDataTableOperation> operations, @Nullable String ownerColumn,
        Map<String, AppServerSetValue> serverSetValues, boolean signInOff) {

        return AppProjectDeploymentPromotionExtension.describeTableNeed(
            "table requests",
            new TableNeed(
                "requests", Map.of("title", ColumnType.STRING), operations, ownerColumn, List.of(), serverSetValues),
            new AppTableVisitors(true, signInOff));
    }

    private static TableNeed linkedNeed(@Nullable String ownerColumn, LinkNeed link) {
        return new TableNeed(
            "requests", Map.of("customer", ColumnType.LINK), Set.of(AppDataTableOperation.CREATE), ownerColumn,
            List.of("customer"), Map.of(), Map.of("customer", link));
    }

    private static String describeRequests(Set<AppDataTableOperation> operations, List<String> writableColumns) {
        LinkNeed link = new LinkNeed(
            "customers", Map.of("city", ColumnType.STRING, "name", ColumnType.STRING), "name");

        return AppProjectDeploymentPromotionExtension.describeTableNeed(
            "table requests",
            new TableNeed(
                "requests", Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK), operations, null,
                writableColumns, Map.of(), Map.of("customer", link)),
            BYTECHEF_VISITORS);
    }

    private static String hashItems(Map<String, Long> linkedDataTableIds) {
        return AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(
            new ConfirmedNeeds(
                Map.of(), Map.of("items", List.of(new Confirmed<>(ITEMS_NEED, 1051L, linkedDataTableIds))), Map.of(),
                Map.of()));
    }
}
