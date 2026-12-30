/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLinkTarget;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlanLink;
import com.bytechef.ee.automation.app.facade.ByteChefAppPlanLinks.ResolvedLink;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppPlanLinksTest {

    private static final long CLIENTS = 7L;
    private static final long COUNTS = 9L;
    private static final long CUSTOMERS = 6L;
    private static final long ORDERS = 5L;
    private static final long SECRETS = 8L;
    private static final long WORKSPACE_ID = 1L;

    private static final PlannedLink NAME_AND_CITY = new PlannedLink(CUSTOMERS, List.of("name", "city"), null);
    private static final Set<AppDataTableOperation> READ = Set.of(AppDataTableOperation.READ);
    private static final Set<AppDataTableOperation> READ_AND_CREATE = Set.of(
        AppDataTableOperation.READ, AppDataTableOperation.CREATE);

    private final Map<Long, DataTableInfo> dataTableInfos = new HashMap<>();
    private final DataTableService dataTableService = mock(DataTableService.class);

    private ByteChefAppPlanLinks byteChefAppPlanLinks;
    private ByteChefAppPlanReviewer byteChefAppPlanReviewer;

    @BeforeEach
    void beforeEach() {
        ObjectProvider<DataTableService> dataTableServiceProvider = mock();
        PermissionService permissionService = mock(PermissionService.class);

        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);
        when(dataTableService.fetchDataTableInfo(anyLong(), anyLong())).thenAnswer(
            invocation -> Optional.ofNullable(dataTableInfos.get(invocation.<Long>getArgument(0))));
        when(dataTableService.fetchDataTable(anyLong(), anyString())).thenReturn(Optional.empty());
        when(permissionService.hasWorkspaceScope(eq(WORKSPACE_ID), anyString())).thenReturn(true);

        byteChefAppPlanLinks = new ByteChefAppPlanLinks(dataTableServiceProvider);
        byteChefAppPlanReviewer = new ByteChefAppPlanReviewer(
            mock(AppCallableWorkflowResolver.class), mock(AppNeedFillings.class), mock(AppProjectAccess.class),
            mock(AppService.class), mock(ByteChefAppPlanAgents.class), mock(CallableWorkflowChecker.class),
            dataTableServiceProvider, mock(),
            permissionService, mock(), mock(ProjectDeploymentService.class), mock(ProjectOwnershipService.class),
            mock(ProjectService.class), mock(ProjectWorkflowService.class), mock(WorkflowService.class));

        putDataTable(
            CUSTOMERS, "customers", WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING),
            new ColumnSpec("city", ColumnType.STRING), new ColumnSpec("visits", ColumnType.NUMBER),
            newLinkColumnSpec("account", CLIENTS, null));
        putDataTable(
            CLIENTS, "clients", WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING),
            new ColumnSpec("city", ColumnType.STRING));
        putDataTable(SECRETS, "secrets", 2L, new ColumnSpec("password", ColumnType.STRING));
        putDataTable(COUNTS, "counts", WORKSPACE_ID, new ColumnSpec("total", ColumnType.NUMBER));
        putOrders(CUSTOMERS, "city");
    }

    @Test
    void testListedLinkColumnNeedsTheColumnsTheAppMayShow() {
        String problem = "Data table 'orders': the column 'customer' links to the table 'customers'. List in links " +
            "which of its columns the app may show. It has the columns name, city, visits";

        String targetProblem = "Data table 'orders': the link 'customer' needs the id of the table it links to. Give " +
            "it dataTableId 6, the id of 'customers'";

        assertThat(getProblems(newOrders(Map.of()))).containsExactly(targetProblem, problem);
        assertThat(getProblems(newOrders(Map.of("customer", new PlannedLink(CUSTOMERS, null, null)))))
            .containsExactly(problem);

        Map<String, PlannedLink> links = new LinkedHashMap<>();

        links.put("customer", null);

        assertThat(getProblems(newOrders(links))).containsExactly(targetProblem, problem);
    }

    @Test
    void testLinkOfAnExistingTableNeedsItsTarget() {
        assertThat(getProblems(newOrders(new PlannedLink(null, List.of("name", "phone"), null)))).containsExactly(
            "Data table 'orders': the link 'customer' needs the id of the table it links to. Give it dataTableId 6, " +
                "the id of 'customers'",
            "Data table 'orders': the column 'customer' links to the table 'customers', which has no column 'phone' " +
                "in Development. It has the columns name, city, visits");
        assertThat(getProblems(newOrders(new PlannedLink(null, List.of("name", "city"), null)))).hasSize(1);
    }

    @Test
    void testAnotherTargetIsAProblemWithTheSameTextForEveryTable() {
        for (long dataTableId : List.of(CLIENTS, SECRETS, 99L)) {
            assertThat(getProblems(newOrders(new PlannedLink(dataTableId, List.of("name", "city"), null))))
                .containsExactly(
                    "Data table 'orders': the column 'customer' links to another table than the plan says. It links to "
                        +
                        "'customers' now, so give the link dataTableId 6 and columns of that table");
        }
    }

    @Test
    void testLinkThatMovedToATableOfAnotherWorkspaceIsNotNamed() {
        putOrders(SECRETS, "password");

        assertThat(getProblems(newOrders(NAME_AND_CITY))).containsExactly(
            "Data table 'orders': the column 'customer' links to a table that was not found in the workspace. Leave " +
                "the column out");
    }

    @Test
    void testTargetOfANewLinkColumnIsNamedOnlyInLinkTo() {
        PlannedTable orders = newNewOrders(new PlannedLinkTarget(null, CUSTOMERS));

        assertThat(getProblems(withTarget(orders, CUSTOMERS))).isEmpty();
        assertThat(getProblems(withTarget(orders, CLIENTS))).containsExactly(
            "Data table 'orders': linkTo already names the table of the column 'customer'. Leave dataTableId out of its "
                +
                "link");
        assertThat(
            getProblems(
                withTarget(newNewOrders(new PlannedLinkTarget("customers", null)), CUSTOMERS),
                newNewTable("customers", "city", null))).containsExactly(
                    "Data table 'orders': linkTo already names the table of the column 'customer'. Leave dataTableId " +
                        "out of its link");
    }

    @Test
    void testUnchangedPlanWithAMovedLinkIsAProblem() {
        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(
            newOrdersNeed("customers", List.of(), "name", "name", "city"), CUSTOMERS);

        assertThat(review(currentPlan, currentPlan.plan()).problems()).isEmpty();

        putOrders(CLIENTS, "name");

        assertThat(review(currentPlan, currentPlan.plan()).problems()).containsExactly(
            "Data table 'orders': the column 'customer' links to another table than the plan says. It links to " +
                "'clients' now, so give the link dataTableId 7 and columns of that table");
    }

    @Test
    void testUnlistedLinkColumnNeedsNothing() {
        PlannedTable table = new PlannedTable(
            "orders", ORDERS, null, null, List.of("item"), READ, null, null, null);

        ByteChefAppPlanReviewDTO review = review(table);

        assertThat(review.problems()).isEmpty();
        assertThat(review.links()).isEmpty();
    }

    @Test
    void testLabelIsTheOneOfTheDataTableElseTheFirstListedText() {
        assertThat(review(newOrders(NAME_AND_CITY)).links()).containsExactly(
            new PlanLink("orders", "customer", "customers", List.of("name", "city"), "city", false, false));
        assertThat(review(newOrders(new PlannedLink(CUSTOMERS, List.of("visits", "Name"), null))).links())
            .containsExactly(
                new PlanLink("orders", "customer", "customers", List.of("visits", "name"), "name", false, false));
        assertThat(review(newOrders(new PlannedLink(CUSTOMERS, List.of("name", "city"), "NAME"))).links())
            .containsExactly(
                new PlanLink("orders", "customer", "customers", List.of("name", "city"), "name", false, false));
    }

    @Test
    void testLabelMustBeAListedTextColumn() {
        String unlistedLabel =
            "Data table 'orders': labelColumn of the link 'customer' must be a text column that is " +
                "listed in its columns, and 'city' is not. Text columns of 'customers' are name, city";

        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, List.of("visits"), null)))).containsExactly(
            "Data table 'orders': the link 'customer' needs a text column as its label. Add one of name, city to its " +
                "columns");
        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, List.of("name"), "city"))))
            .containsExactly(unlistedLabel);
        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, List.of("name", "visits"), "visits"))))
            .containsExactly(
                unlistedLabel.replace("'city' is not", "'visits' is not"));
    }

    @Test
    void testLinkToATableWithoutTextCannotBeUsed() {
        putOrders(COUNTS, null);

        assertThat(getProblems(newOrders(new PlannedLink(COUNTS, List.of("total"), null)))).containsExactly(
            "Data table 'orders': the column 'customer' links to the table 'counts', which has no text column for the "
                +
                "label. Leave the column out, or give that table a text column");
    }

    @Test
    void testLinkToATableWithOnlyFileColumnsCannotBeUsed() {
        putDataTable(CUSTOMERS, "customers", WORKSPACE_ID, new ColumnSpec("photo", ColumnType.FILE));

        String problem =
            "Data table 'orders': the column 'customer' links to the table 'customers', which has no text " +
                "column for the label. Leave the column out, or give that table a text column";

        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, null, null)))).containsExactly(problem);
        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, List.of("phone"), null)))).containsExactly(problem);
    }

    @Test
    void testLinkedColumnsMustExistAndBeNoLinks() {
        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, List.of("name", "phone"), null)))).containsExactly(
            "Data table 'orders': the column 'customer' links to the table 'customers', which has no column 'phone' " +
                "in Development. It has the columns name, city, visits");
        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, List.of("name", "account"), null))))
            .containsExactly(
                "Data table 'orders': the column 'customer' links to the table 'customers', whose column 'account' is a "
                    +
                    "link too. An app cannot show it, so leave it out of links");
        assertThat(getProblems(newOrders(new PlannedLink(CUSTOMERS, Arrays.asList("name", null), null))))
            .containsExactly(
                "Data table 'orders': a column in the link 'customer' has no name");
    }

    @Test
    void testEntriesInLinksMustBeListedLinkColumns() {
        assertThat(getProblems(newOrders(Map.of("customer", NAME_AND_CITY, "item", NAME_AND_CITY)))).containsExactly(
            "Data table 'orders': 'item' in links is not a link column that the plan lists. List the link column, or " +
                "leave the entry out of links");
        assertThat(getProblems(newOrders(Map.of("customer", NAME_AND_CITY, "Customer", NAME_AND_CITY))))
            .containsExactly("Data table 'orders': links has more than one entry for the column 'customer'");
        assertThat(review(newOrders(Map.of("CUSTOMER", NAME_AND_CITY))).problems()).isEmpty();
    }

    @Test
    void testTableOfAnotherWorkspaceIsNotNamed() {
        putOrders(SECRETS, "password");

        List<String> problems = getProblems(newOrders(new PlannedLink(SECRETS, List.of("password"), null)));

        assertThat(problems).containsExactly(
            "Data table 'orders': the column 'customer' links to a table that was not found in the workspace. Leave " +
                "the column out");
    }

    @Test
    void testLinkToItsOwnTableCannotBeUsed() {
        putOrders(ORDERS, null);

        assertThat(getProblems(newOrders(new PlannedLink(ORDERS, List.of("item"), null)))).containsExactly(
            "Data table 'orders': the column 'customer' links to its own table, which an app cannot show. Leave the " +
                "column out");
    }

    @Test
    void testLinkToATableWithOwnRowsIsAProblemInEveryOrder() {
        PlannedTable customers = new PlannedTable(
            "mine", CUSTOMERS, null, null, List.of("name", "city"), READ, "name", null, null);
        String problem = "Data table 'orders': the column 'customer' links to the table 'customers', of which 'mine' " +
            "shows each person only their own rows. The link would show the rows of all people, so leave the column out";

        assertThat(getProblems(newOrders(NAME_AND_CITY), customers)).containsExactly(problem);
        assertThat(getProblems(customers, newOrders(NAME_AND_CITY))).containsExactly(problem);
    }

    @Test
    void testDeletingRowsOfATableWhoseLinksWouldBeClearedIsAProblem() {
        PlannedTable customers = new PlannedTable(
            "customers", CUSTOMERS, null, null, List.of("name"),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.DELETE), null, null, null);

        DataTableLinkColumn clearingLinkColumn = newDataTableLinkColumn(LinkDeleteRule.CLEAR);
        DataTableLinkColumn blockingLinkColumn = newDataTableLinkColumn(LinkDeleteRule.BLOCK);

        when(dataTableService.getLinksTo(eq(CUSTOMERS), anyLong())).thenReturn(List.of(blockingLinkColumn));

        assertThat(getProblems(customers)).isEmpty();

        when(dataTableService.getLinksTo(eq(CUSTOMERS), anyLong()))
            .thenReturn(List.of(blockingLinkColumn, clearingLinkColumn));

        assertThat(getProblems(customers)).containsExactly(
            "Data table 'customers': an app cannot delete rows of the table 'customers', because the links to " +
                "them would be cleared. Leave DELETE out of operations");
    }

    @Test
    void testLinkColumnIsNoOwnerAndHasNoServerSetValue() {
        PlannedTable ownerTable = new PlannedTable(
            "orders", ORDERS, null, null, List.of("item", "customer"), READ, "customer", null, null,
            Map.of("customer", NAME_AND_CITY));
        PlannedTable serverSetTable = new PlannedTable(
            "orders", ORDERS, null, null, List.of("item", "customer"), READ_AND_CREATE, null, null,
            Map.of("customer", new AppServerSetValue(AppServerSetValueType.CONSTANT, 1)),
            Map.of("customer", NAME_AND_CITY));

        assertThat(getProblems(ownerTable)).singleElement()
            .asString()
            .contains("Owner column 'customer' of type LINK cannot hold a user id");
        assertThat(getProblems(serverSetTable)).singleElement()
            .asString()
            .contains("Column 'customer' of type LINK cannot hold the server-set value CONSTANT");
    }

    @Test
    void testWritableLinkIsNamedAsWritableOnlyWithAWriteOperation() {
        assertThat(review(newWritableOrders(READ)).links()).extracting(PlanLink::writable)
            .containsExactly(false);
        assertThat(review(newWritableOrders(READ_AND_CREATE)).links()).extracting(PlanLink::writable)
            .containsExactly(true);
        assertThat(review(newWritableOrders(Set.of(AppDataTableOperation.UPDATE))).links())
            .extracting(PlanLink::writable)
            .containsExactly(true);
    }

    @Test
    void testNewLinkColumnNeedsOneTarget() {
        String problem = "Data table 'orders': Column 'customer' of type LINK needs linkTo with either tableKey, the " +
            "key of a table of the plan, or dataTableId, the id of an existing table";

        assertThat(getProblems(newNewOrders(null))).containsExactly(problem);
        assertThat(getProblems(newNewOrders(new PlannedLinkTarget(null, null)))).containsExactly(problem);
        assertThat(getProblems(newNewOrders(new PlannedLinkTarget("orders", CUSTOMERS)))).containsExactly(problem);
    }

    @Test
    void testTargetOfANewLinkColumnMustBeAnotherKnownTable() {
        assertThat(getProblems(newNewOrders(new PlannedLinkTarget("clients", null)))).containsExactly(
            "Data table 'orders': Column 'customer' links to 'clients', which is not the key of a table of the plan. " +
                "Use the key of a planned table, or dataTableId for an existing one");
        assertThat(getProblems(newNewOrders(new PlannedLinkTarget("orders", null)))).containsExactly(
            "Data table 'orders': Column 'customer' links to its own table, which an app cannot show. Leave the " +
                "column out");
        assertThat(getProblems(newNewOrders(new PlannedLinkTarget(null, SECRETS)))).containsExactly(
            "Data table 'orders': the column 'customer' links to a table that was not found in the workspace. Leave " +
                "the column out");
        assertThat(getProblems(newNewOrders(new PlannedLinkTarget(null, 99L)))).containsExactly(
            "Data table 'orders': the column 'customer' links to a table that was not found in the workspace. Leave " +
                "the column out");
    }

    @Test
    void testOnlyALinkColumnHasATarget() {
        PlannedTable table = new PlannedTable(
            "orders", null, "new_orders",
            List.of(new PlannedColumn("item", ColumnType.STRING, new PlannedLinkTarget(null, CUSTOMERS))), null, READ,
            null, null, null);

        assertThat(getProblems(table)).containsExactly(
            "Data table 'orders': Column 'item' of type STRING cannot have linkTo. Give it the type LINK, or leave " +
                "linkTo out");
    }

    @Test
    void testNewTableLinksToAnExistingTable() {
        PlanLink planLink = new PlanLink(
            "orders", "customer", "customers", List.of("name", "city"), "name", false, true);

        assertThat(review(newNewOrders(new PlannedLinkTarget(null, CUSTOMERS))).links()).containsExactly(planLink);

        PlannedTable customers = new PlannedTable(
            "customers", CUSTOMERS, null, null, List.of("name"), READ, null, null, null);

        ByteChefAppPlanReviewDTO review = review(
            newNewOrders(new PlannedLinkTarget("customers", null)), customers);

        assertThat(review.problems()).isEmpty();
        assertThat(review.links()).containsExactly(planLink);
    }

    @Test
    void testNewTableLinksToANewTableInEveryOrder() {
        PlannedTable customers = newNewTable("customers", "city", null);
        PlannedTable orders = newNewOrders(new PlannedLinkTarget("customers", null));

        for (List<PlannedTable> tables : List.of(List.of(orders, customers), List.of(customers, orders))) {
            ByteChefAppPlanReviewDTO review = review(tables.toArray(PlannedTable[]::new));

            assertThat(review.problems()).isEmpty();
            assertThat(review.links()).containsExactly(
                new PlanLink(
                    "orders", "customer", "new_customers", List.of("name", "city"), "name", false, false));
        }
    }

    @Test
    void testNewLinkColumnNeedsTheColumnsTheAppMayShow() {
        PlannedTable orders = newNewTable("orders", "item", new PlannedLinkTarget("customers", null));

        assertThat(getProblems(orders, newNewTable("customers", "city", null))).containsExactly(
            "Data table 'orders': the column 'customer' links to the table 'new_customers'. List in links which of " +
                "its columns the app may show. It has the columns name, city");
    }

    @Test
    void testNewTablesThatLinkToEachOtherAreAProblem() {
        PlannedTable first = newLinkingTable("a", "b");
        PlannedTable second = newLinkingTable("b", "a");

        assertThat(getProblems(first, second)).containsExactly(
            "Data table 'a': the new tables 'a' and 'b' link to each other. Leave one of the links out");
        assertThat(getProblems(newLinkingTable("a", "b"), newLinkingTable("b", "c"), newLinkingTable("c", "a")))
            .containsExactly(
                "Data table 'a': the new tables 'a', 'b' and 'c' link to each other. Leave one of the links out");
    }

    @Test
    void testMalformedNameOfALinkedNewTableIsAProblem() {
        PlannedTable customers = new PlannedTable(
            "customers", null, "my customers", List.of(new PlannedColumn("name", ColumnType.STRING)), null, READ, null,
            null, null);
        PlannedTable orders = new PlannedTable(
            "orders", null, "new_orders",
            List.of(new PlannedColumn("customer", ColumnType.LINK, new PlannedLinkTarget("customers", null))), null,
            READ, null, null, null, Map.of("customer", new PlannedLink(null, List.of("name"), null)));

        assertThat(getProblems(orders, customers)).anySatisfy(
            problem -> assertThat(problem).startsWith("Data table 'customers': Invalid data table name"));
    }

    @Test
    void testUnchangedLinksChangeNothing() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");

        assertThat(getChanges(tableNeed, CUSTOMERS, currentTable -> currentTable)).isEmpty();
    }

    @Test
    void testNewLinkIsListed() {
        TableNeed tableNeed = new TableNeed(
            "orders", Map.of("item", ColumnType.STRING), READ, null, List.of(), Map.of());

        assertThat(
            getChanges(tableNeed, null,
                currentTable -> newOrders(new PlannedLink(CUSTOMERS, List.of("name", "city"), null))))
                    .containsExactly(
                        "Data table 'orders': the app can now also read 'customer' of all people",
                        "Data table 'orders': the app now follows the link 'customer' and can show 'name', 'city' of " +
                            "'customers'");
    }

    @Test
    void testAnotherLinkedColumnIsListed() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name");

        assertThat(
            getChanges(tableNeed, CUSTOMERS,
                currentTable -> newOrders(new PlannedLink(CUSTOMERS, List.of("name", "city"), "name"))))
                    .containsExactly("Data table 'orders': the app can now also show 'city' of 'customers'");
    }

    @Test
    void testChangedTypeOfALinkedColumnIsListed() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "visits");

        assertThat(
            getChanges(tableNeed, CUSTOMERS,
                currentTable -> newOrders(new PlannedLink(CUSTOMERS, List.of("name", "visits"), "name"))))
                    .containsExactly(
                        "Data table 'orders': the column 'visits' of 'customers' is now of type Number instead of Text");
    }

    @Test
    void testAnotherLabelIsListed() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");

        assertThat(
            getChanges(tableNeed, CUSTOMERS,
                currentTable -> newOrders(new PlannedLink(CUSTOMERS, List.of("name", "city"), "city"))))
                    .containsExactly(
                        "Data table 'orders': the link 'customer' now shows 'city' of 'customers' as its label instead of "
                            +
                            "'name'");
    }

    @Test
    void testLinkThatBecomesWritableOpensAllLinkedRows() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");
        String rowsText = "Data table 'orders': everyone who can use the app can now look through all rows of " +
            "'customers' (name, city)";

        assertThat(getChanges(tableNeed, CUSTOMERS, currentTable -> newWritableOrders(READ_AND_CREATE)))
            .containsExactly(
                "Data table 'orders': the app can now also add rows",
                "Data table 'orders': the app can now also write 'customer'", rowsText);

        TableNeed writableTableNeed = new TableNeed(
            "orders", tableNeed.columns(), READ_AND_CREATE, null, List.of("customer"), Map.of(),
            Map.of("customer", new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")));

        assertThat(getChanges(writableTableNeed, CUSTOMERS, currentTable -> newWritableOrders(READ_AND_CREATE)))
            .containsExactly("Data table 'orders': the app can now also show 'city' of 'customers'", rowsText);
    }

    @Test
    void testReadingRowsForTheFirstTimeListsTheLinks() {
        TableNeed tableNeed = new TableNeed(
            "orders", Map.of("item", ColumnType.STRING, "customer", ColumnType.LINK),
            Set.of(AppDataTableOperation.CREATE), null, List.of("item"), Map.of(),
            Map.of("customer", new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")));

        assertThat(
            getChanges(
                tableNeed, CUSTOMERS,
                currentTable -> new PlannedTable(
                    "orders", ORDERS, null, null, currentTable.columns(), READ_AND_CREATE, null, List.of("item"), null,
                    currentTable.links()))).contains(
                        "Data table 'orders': the app now follows the link 'customer' and can show 'name' of " +
                            "'customers'");
    }

    @Test
    void testLinkThatIsNeitherReadNorWritableOpensNothing() {
        Set<AppDataTableOperation> create = Set.of(AppDataTableOperation.CREATE);
        TableNeed tableNeed = newOrdersNeed(create, List.of("item"), "customers", "name");

        assertThat(getChanges(tableNeed, CUSTOMERS, currentTable -> currentTable)).isEmpty();

        TableNeed readTableNeed = newOrdersNeed(READ_AND_CREATE, List.of("item"), "customers", "name");

        assertThat(
            getChanges(
                readTableNeed, CUSTOMERS,
                currentTable -> new PlannedTable(
                    "orders", ORDERS, null, null, currentTable.columns(), create, null, List.of("item"), null,
                    Map.of("customer", new PlannedLink(CUSTOMERS, List.of("name", "city"), "name")))))
                        .containsExactly("Data table 'orders': the app can no longer read rows");
    }

    @Test
    void testNeedThatShowsLessKeepsTheAcceptedNameOfARenamedLinkedTable() {
        TableNeed tableNeed = newOrdersNeed("buyers", List.of(), "name", "name", "city");

        assertThat(getLinkedTableName(tableNeed, newOrders(new PlannedLink(CUSTOMERS, List.of("name"), "name"))))
            .isEqualTo("buyers");
    }

    @Test
    void testNeedThatShowsMoreTakesTheNameOfTodayOfARenamedLinkedTable() {
        TableNeed tableNeed = newOrdersNeed("buyers", List.of(), "name", "name");

        assertThat(
            getLinkedTableName(tableNeed, newOrders(new PlannedLink(CUSTOMERS, List.of("name", "city"), "name"))))
                .isEqualTo("customers");
    }

    @Test
    void testAcceptedNameThatAnotherPlannedTableHasIsReplaced() {
        TableNeed tableNeed = newOrdersNeed("buyers", List.of(), "name", "name", "city");

        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(tableNeed, CUSTOMERS);
        PlannedTable orders = newOrders(new PlannedLink(CUSTOMERS, List.of("name", "city"), "name"));
        PlannedTable newTable = new PlannedTable(
            "mine", null, "buyers", List.of(new PlannedColumn("owner", ColumnType.STRING)), null, READ, "owner", null,
            null);
        PlannedTable existingTable = new PlannedTable(
            "mine", 10L, null, null, List.of("owner"), READ, "owner", null, null);

        putDataTable(10L, "buyers", WORKSPACE_ID, new ColumnSpec("owner", ColumnType.STRING));

        for (PlannedTable mine : List.of(newTable, existingTable)) {
            for (List<PlannedTable> tables : List.of(List.of(orders, mine), List.of(mine, orders))) {
                ByteChefAppPlanReviewDTO review = review(
                    currentPlan, newPlan(tables.toArray(PlannedTable[]::new)));

                assertThat(review.problems()).isEmpty();
                assertThat(review.changes()).isEmpty();
            }
        }
    }

    @Test
    void testTableWithoutAKeyIsAProblem() {
        PlannedTable orders = newOrders(NAME_AND_CITY);

        PlannedTable table = new PlannedTable(
            null, ORDERS, null, null, orders.columns(), READ, null, null, null, orders.links());

        assertThat(getProblems(table)).hasSize(1);
    }

    @Test
    void testLinkToATableWithOwnRowsOfAHiddenNeedIsAProblem() {
        TableNeed tableNeed = new TableNeed(
            "customers", Map.of("name", ColumnType.STRING), READ, "name", List.of(), Map.of());

        ByteChefAppCurrentPlan currentPlan = ByteChefAppCurrentPlan.of(
            newApp("mine", tableNeed), UUID.randomUUID(),
            new ConfirmedNeeds(Map.of(), Map.of(), Map.of(), Map.of()), null);

        assertThat(review(currentPlan, newPlan(newOrders(NAME_AND_CITY))).problems()).containsExactly(
            "Data table 'orders': the column 'customer' links to the table 'customers', of which 'mine' shows each " +
                "person only their own rows. The link would show the rows of all people, so leave the column out");
    }

    @Test
    void testReviewSaysThatALinkMoved() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");

        putOrders(CLIENTS, "name");

        assertThat(getChanges(tableNeed, CUSTOMERS, currentTable -> withTarget(currentTable, CLIENTS))).containsExactly(
            "Data table 'orders': the column 'customer' now links to the table 'clients' instead of 'customers'. The " +
                "app can show 'city', 'name' of 'clients'");
    }

    @Test
    void testMovedWritableLinkOpensAllRowsOfTheOtherTable() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of("customer"), "name", "name", "city");

        putOrders(CLIENTS, "name");

        assertThat(getChanges(tableNeed, CUSTOMERS, currentTable -> withTarget(currentTable, CLIENTS))).containsExactly(
            "Data table 'orders': the column 'customer' now links to the table 'clients' instead of 'customers'. The " +
                "app can show 'city', 'name' of 'clients'",
            "Data table 'orders': everyone who can use the app can now look through all rows of 'clients' (city, name)");
    }

    @Test
    void testLinkThatMovedToATableOfTheSameNameIsListed() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");

        assertThat(getChanges(tableNeed, 77L, currentTable -> withTarget(currentTable, CUSTOMERS))).containsExactly(
            "Data table 'orders': the column 'customer' now links to another table, which is also named 'customers'. " +
                "The app can show 'city', 'name' of it");
    }

    @Test
    void testRenamedLinkedTableChangesNothing() {
        TableNeed tableNeed = newOrdersNeed("buyers", List.of(), "name", "name", "city");

        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(tableNeed, CUSTOMERS);

        ByteChefAppPlanReviewDTO review = review(currentPlan, currentPlan.plan());

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).isEmpty();
        assertThat(review.links()).extracting(PlanLink::tableName)
            .containsExactly("customers");
    }

    @Test
    void testMovedLinkOfAHiddenNeedIsListedForAnotherKey() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");

        putOrders(CLIENTS, "name");

        ByteChefAppCurrentPlan currentPlan = ByteChefAppCurrentPlan.of(
            newApp(tableNeed), UUID.randomUUID(), new ConfirmedNeeds(Map.of(), Map.of(), Map.of(), Map.of()), null);

        PlannedTable table = new PlannedTable(
            "again", ORDERS, null, null, List.of("item", "customer"), READ, null, null, null,
            Map.of("customer", new PlannedLink(CLIENTS, List.of("name", "city"), null)));

        assertThat(review(currentPlan, newPlan(table)).changes()).containsExactly(
            "Data table 'again': the column 'customer' now links to the table 'clients' instead of 'customers'. The " +
                "app can show 'name', 'city' of 'clients'");
    }

    @Test
    void testHashOfTheCurrentPlanChangesWithALink() {
        List<String> hashes = List.of(
            getSha256(newOrdersNeed("customers", List.of(), "name", "name")),
            getSha256(newOrdersNeed("customers", List.of(), "name", "name", "city")),
            getSha256(newOrdersNeed("customers", List.of(), "city", "name", "city")));

        assertThat(hashes).doesNotHaveDuplicates();
        assertThat(getSha256(newOrdersNeed("buyers", List.of(), "name", "name"))).isEqualTo(hashes.getFirst());
    }

    @Test
    void testCurrentPlanNamesTheConfirmedTargetElseTheStoredOne() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");
        ByteChefAppPlanDTO storedPlan = newPlan(newOrders(NAME_AND_CITY));

        assertThat(getTarget(newCurrentPlan(tableNeed, CLIENTS, storedPlan))).isEqualTo(CLIENTS);
        assertThat(getTarget(newCurrentPlan(tableNeed, null, storedPlan))).isEqualTo(CUSTOMERS);
        assertThat(getTarget(newCurrentPlan(tableNeed, null, null))).isNull();
    }

    @Test
    void testHashOfTheCurrentPlanDoesNotChangeWithTheTarget() {
        TableNeed tableNeed = newOrdersNeed("customers", List.of(), "name", "name", "city");

        assertThat(newCurrentPlan(tableNeed, null).sha256()).isEqualTo(newCurrentPlan(tableNeed, CLIENTS).sha256());
    }

    private List<String> getChanges(
        TableNeed tableNeed, @Nullable Long linkedDataTableId,
        UnaryOperator<PlannedTable> changeTable) {

        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(tableNeed, linkedDataTableId);

        List<PlannedTable> currentTables = currentPlan.plan()
            .tables();

        ByteChefAppPlanReviewDTO review = review(
            currentPlan, newPlan(changeTable.apply(currentTables.getFirst())));

        assertThat(review.problems()).isEmpty();

        return review.changes();
    }

    private String getLinkedTableName(TableNeed acceptedTableNeed, PlannedTable table) {
        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(acceptedTableNeed, CUSTOMERS);
        DataTableInfo dataTableInfo = dataTableInfos.get(ORDERS);
        List<String> problems = new ArrayList<>();

        Map<String, ResolvedLink> resolvedLinks = byteChefAppPlanLinks.resolve(
            WORKSPACE_ID, currentPlan, List.of(table), table, dataTableInfo, problems);

        assertThat(problems).isEmpty();

        TableNeed tableNeed = ByteChefAppPlanNeeds.toTableNeed(table, dataTableInfo, resolvedLinks, currentPlan);

        Map<String, LinkNeed> links = tableNeed.links();

        LinkNeed link = links.get("customer");

        return link.tableName();
    }

    private List<String> getProblems(PlannedTable... tables) {
        return review(tables).problems();
    }

    private static String getSha256(TableNeed tableNeed) {
        return newCurrentPlan(tableNeed, CUSTOMERS).sha256();
    }

    private static @Nullable Long getTarget(ByteChefAppCurrentPlan currentPlan) {
        PlannedTable table = currentPlan.fetchTable("orders")
            .orElseThrow();

        Map<String, PlannedLink> links = table.links();

        PlannedLink link = links.get("customer");

        return link.dataTableId();
    }

    private static App newApp(TableNeed tableNeed) {
        return newApp("orders", tableNeed);
    }

    private static App newApp(String key, TableNeed tableNeed) {
        App app = new App();

        app.setName("Orders");
        app.setNeeds(new AppNeeds(Map.of(), Map.of(key, tableNeed), Map.of(), Map.of()));
        app.acceptNeeds();

        return app;
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(TableNeed tableNeed, @Nullable Long linkedDataTableId) {
        return newCurrentPlan(tableNeed, linkedDataTableId, null);
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(
        TableNeed tableNeed, @Nullable Long linkedDataTableId, @Nullable ByteChefAppPlanDTO storedPlan) {

        Confirmed<TableNeed> confirmed = new Confirmed<>(
            tableNeed, ORDERS, linkedDataTableId == null ? Map.of() : Map.of("customer", linkedDataTableId));

        return ByteChefAppCurrentPlan.of(
            newApp(tableNeed), UUID.randomUUID(),
            new ConfirmedNeeds(Map.of(), Map.of("orders", List.of(confirmed)), Map.of(), Map.of()),
            storedPlan == null ? null : new AppBuilderPlan(1L, JsonUtils.write(storedPlan), false, List.of()));
    }

    private static DataTableLinkColumn newDataTableLinkColumn(LinkDeleteRule onDelete) {
        DataTableLinkColumn dataTableLinkColumn = mock(DataTableLinkColumn.class);

        when(dataTableLinkColumn.getOnDelete()).thenReturn(onDelete);

        return dataTableLinkColumn;
    }

    private static ColumnSpec newLinkColumnSpec(
        String columnName, long targetDataTableId, @Nullable String displayColumnName) {

        return new ColumnSpec(
            columnName, ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, displayColumnName));
    }

    private static PlannedTable newLinkingTable(String key, String targetKey) {
        return new PlannedTable(
            key, null, "new_" + key,
            List.of(
                new PlannedColumn("name", ColumnType.STRING),
                new PlannedColumn("other", ColumnType.LINK, new PlannedLinkTarget(targetKey, null))),
            null, READ, null, null, null, Map.of("other", new PlannedLink(null, List.of("name"), null)));
    }

    private static PlannedTable newNewOrders(@Nullable PlannedLinkTarget linkTarget) {
        return new PlannedTable(
            "orders", null, "new_orders",
            List.of(
                new PlannedColumn("item", ColumnType.STRING),
                new PlannedColumn("customer", ColumnType.LINK, linkTarget)),
            null, READ, null, null, null, Map.of("customer", new PlannedLink(null, List.of("name", "city"), "name")));
    }

    private static PlannedTable newNewTable(
        String key, String secondColumnName, @Nullable PlannedLinkTarget linkTarget) {

        List<PlannedColumn> columns = new ArrayList<>(
            List.of(
                new PlannedColumn("name", ColumnType.STRING), new PlannedColumn(secondColumnName, ColumnType.STRING)));

        if (linkTarget != null) {
            columns.add(new PlannedColumn("customer", ColumnType.LINK, linkTarget));
        }

        return new PlannedTable(key, null, "new_" + key, columns, null, READ, null, null, null);
    }

    private static PlannedTable newOrders(Map<String, PlannedLink> links) {
        return new PlannedTable(
            "orders", ORDERS, null, null, List.of("item", "customer"), READ, null, null, null, links);
    }

    private static PlannedTable newOrders(PlannedLink link) {
        return newOrders(Map.of("customer", link));
    }

    private static TableNeed newOrdersNeed(
        String linkedTableName, List<String> writableColumns, String labelColumn, String... linkedColumns) {

        Map<String, ColumnType> linkedColumnTypes = new LinkedHashMap<>();

        for (String linkedColumn : linkedColumns) {
            linkedColumnTypes.put(linkedColumn, ColumnType.STRING);
        }

        return new TableNeed(
            "orders", Map.of("item", ColumnType.STRING, "customer", ColumnType.LINK),
            writableColumns.isEmpty() ? READ : READ_AND_CREATE, null, writableColumns, Map.of(),
            Map.of("customer", new LinkNeed(linkedTableName, linkedColumnTypes, labelColumn)));
    }

    private static TableNeed newOrdersNeed(
        Set<AppDataTableOperation> operations, List<String> writableColumns, String linkedTableName,
        String linkedColumn) {

        return new TableNeed(
            "orders", Map.of("item", ColumnType.STRING, "customer", ColumnType.LINK), operations, null,
            writableColumns, Map.of(),
            Map.of("customer", new LinkNeed(linkedTableName, Map.of(linkedColumn, ColumnType.STRING), linkedColumn)));
    }

    private static ByteChefAppPlanDTO newPlan(PlannedTable... tables) {
        return new ByteChefAppPlanDTO("Orders", null, null, List.of(), List.of(tables), List.of());
    }

    private static PlannedTable newWritableOrders(Set<AppDataTableOperation> operations) {
        return new PlannedTable(
            "orders", ORDERS, null, null, List.of("item", "customer"), operations, null, List.of("customer"), null,
            Map.of("customer", new PlannedLink(CUSTOMERS, List.of("name", "city"), "name")));
    }

    private static PlannedTable withTarget(PlannedTable table, long dataTableId) {
        Map<String, PlannedLink> links = table.links();

        PlannedLink link = links.get("customer");

        return new PlannedTable(
            table.key(), table.dataTableId(), table.newTableName(), table.newColumns(), table.columns(),
            table.operations(), table.ownerColumn(), table.writableColumns(), table.serverSetValues(),
            Map.of("customer", new PlannedLink(dataTableId, link.columns(), link.labelColumn())));
    }

    private void putDataTable(long dataTableId, String name, long workspaceId, ColumnSpec... columnSpecs) {
        dataTableInfos.put(
            dataTableId,
            new DataTableInfo(dataTableId, name, workspaceId, null, List.of(columnSpecs), Instant.EPOCH));
    }

    private void putOrders(long targetDataTableId, @Nullable String displayColumnName) {
        putDataTable(
            ORDERS, "orders", WORKSPACE_ID, new ColumnSpec("item", ColumnType.STRING),
            newLinkColumnSpec("customer", targetDataTableId, displayColumnName));
    }

    private ByteChefAppPlanReviewDTO review(ByteChefAppCurrentPlan currentPlan, ByteChefAppPlanDTO plan) {
        return byteChefAppPlanReviewer.review(WORKSPACE_ID, null, currentPlan, plan);
    }

    private ByteChefAppPlanReviewDTO review(PlannedTable... tables) {
        return review(ByteChefAppCurrentPlan.empty(), newPlan(tables));
    }
}
