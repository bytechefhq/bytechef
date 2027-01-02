/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppLinkedTablesTest {

    private static final long CLIENTS_ID = 20L;
    private static final long CUSTOMERS_ID = 10L;
    private static final long ENVIRONMENT_ID = 2L;
    private static final LinkNeed CUSTOMER_LINK = new LinkNeed(
        "customers", Map.of("name", ColumnType.STRING, "city", ColumnType.STRING), "name");
    private static final ColumnSpec[] LINKED_COLUMNS = {
        new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("city", ColumnType.STRING),
        new ColumnSpec("visits", ColumnType.NUMBER)
    };
    private static final long REQUESTS_ID = 5L;
    private static final long WORKSPACE_ID = 1L;

    private AppLinkedTables appLinkedTables;
    private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
    private final DataTableService dataTableService = mock(DataTableService.class);

    @BeforeEach
    void beforeEach() {
        beanFactory.addBean("dataTableService", dataTableService);

        appLinkedTables = new AppLinkedTables(beanFactory.getBeanProvider(DataTableService.class));

        whenDataTable(CUSTOMERS_ID, "customers", WORKSPACE_ID, LINKED_COLUMNS);
        whenDataTable(CLIENTS_ID, "clients", WORKSPACE_ID, LINKED_COLUMNS);
    }

    @Test
    void testWithoutAStoredIdTheNameDecides() {
        for (boolean chosen : List.of(false, true)) {
            assertThat(resolve(CUSTOMERS_ID, Map.of(), chosen)).isEqualTo(Map.of("customer", CUSTOMERS_ID));

            assertRefused(CLIENTS_ID, Map.of(), chosen);
        }
    }

    @Test
    void testTheNameIsComparedWithoutCase() {
        whenDataTable(CUSTOMERS_ID, "Customers", WORKSPACE_ID, LINKED_COLUMNS);

        assertThat(resolve(CUSTOMERS_ID, Map.of(), false)).isEqualTo(Map.of("customer", CUSTOMERS_ID));
    }

    @Test
    void testTheStoredTableIsAcceptedUnderAnyName() {
        for (boolean chosen : List.of(false, true)) {
            assertThat(resolve(CLIENTS_ID, Map.of("customer", CLIENTS_ID), chosen))
                .isEqualTo(Map.of("customer", CLIENTS_ID));
        }
    }

    @Test
    void testAnotherTableThanTheStoredOneNeedsAPersonAndTheName() {
        assertRefused(CUSTOMERS_ID, Map.of("customer", CLIENTS_ID), false);
        assertRefused(CLIENTS_ID, Map.of("customer", CUSTOMERS_ID), false);
        assertRefused(CLIENTS_ID, Map.of("customer", CUSTOMERS_ID), true);

        assertThat(resolve(CUSTOMERS_ID, Map.of("customer", CLIENTS_ID), true))
            .isEqualTo(Map.of("customer", CUSTOMERS_ID));
    }

    @Test
    void testAWiderLinkNeedsTheStoredTableAndTheNameUnlessAPersonChose() {
        List<LinkNeed> confirmedLinks = List.of(
            new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name"),
            new LinkNeed("customers", CUSTOMER_LINK.columns(), "city"),
            new LinkNeed("people", CUSTOMER_LINK.columns(), "name"));

        for (LinkNeed confirmedLink : confirmedLinks) {
            assertThat(resolve(CUSTOMERS_ID, confirmedLink, Map.of("customer", CUSTOMERS_ID), false))
                .isEqualTo(Map.of("customer", CUSTOMERS_ID));
            assertThat(resolve(CUSTOMERS_ID, confirmedLink, Map.of("customer", CLIENTS_ID), true))
                .isEqualTo(Map.of("customer", CUSTOMERS_ID));

            assertBindingInvalid(
                () -> resolve(CUSTOMERS_ID, confirmedLink, Map.of("customer", CLIENTS_ID), false));

            for (boolean chosen : List.of(false, true)) {
                assertBindingInvalid(
                    () -> resolve(CLIENTS_ID, confirmedLink, Map.of("customer", CLIENTS_ID), chosen));
            }
        }
    }

    @Test
    void testAStoredTableStillNeedsTheWorkspaceTheColumnsAndTheLabel() {
        whenDataTable(CUSTOMERS_ID, "customers", 7L, LINKED_COLUMNS);

        assertRefusedInEveryCase();

        whenDataTable(CUSTOMERS_ID, "customers", null, LINKED_COLUMNS);

        assertRefusedInEveryCase();

        whenDataTable(CUSTOMERS_ID, "customers", WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING));

        assertRefusedInEveryCase();

        whenDataTable(
            CUSTOMERS_ID, "customers", WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING),
            new ColumnSpec("city", ColumnType.NUMBER));

        assertRefusedInEveryCase();

        when(dataTableService.fetchDataTableInfo(CUSTOMERS_ID, ENVIRONMENT_ID)).thenReturn(Optional.empty());

        assertRefusedInEveryCase();
    }

    @Test
    void testTheLabelMustBeATextColumn() {
        List<LinkNeed> links = List.of(
            new LinkNeed("customers", Map.of("visits", ColumnType.NUMBER), "visits"),
            new LinkNeed("customers", Map.of("name", ColumnType.STRING), "title"),
            new LinkNeed("customers", Map.of("name", ColumnType.STRING), null));

        for (LinkNeed link : links) {
            assertBindingInvalid(
                () -> appLinkedTables.resolve(
                    WORKSPACE_ID, ENVIRONMENT_ID, requestsLinkedTo(CUSTOMERS_ID), newNeed(link), null, true));
        }
    }

    @Test
    void testAStoredNeedWithoutATypeIsRefused() {
        Map<String, ColumnType> columns = new LinkedHashMap<>();

        columns.put("name", ColumnType.STRING);
        columns.put("missing", null);

        TableNeed need = newNeed(new LinkNeed("customers", columns, "name"));

        assertBindingInvalid(
            () -> appLinkedTables.resolve(
                WORKSPACE_ID, ENVIRONMENT_ID, requestsLinkedTo(CUSTOMERS_ID), need, null, true));
    }

    @Test
    void testAColumnThatIsNoLongerALinkIsRefused() {
        List<DataTableInfo> dataTableInfos = List.of(
            newDataTableInfo(REQUESTS_ID, "requests", WORKSPACE_ID, new ColumnSpec("customer", ColumnType.STRING)),
            newDataTableInfo(REQUESTS_ID, "requests", WORKSPACE_ID, new ColumnSpec("title", ColumnType.STRING)));

        for (DataTableInfo dataTableInfo : dataTableInfos) {
            for (boolean chosen : List.of(false, true)) {
                assertBindingInvalid(
                    () -> appLinkedTables.resolve(
                        WORKSPACE_ID, ENVIRONMENT_ID, dataTableInfo, newNeed(CUSTOMER_LINK),
                        new Confirmed<>(newNeed(CUSTOMER_LINK), REQUESTS_ID, Map.of("customer", CUSTOMERS_ID)),
                        chosen));
            }
        }
    }

    @Test
    void testANeedWithoutLinksLooksNothingUp() {
        assertThat(
            appLinkedTables.resolve(
                WORKSPACE_ID, ENVIRONMENT_ID, requestsLinkedTo(CUSTOMERS_ID), newNeed(Map.of()),
                new Confirmed<>(newNeed(CUSTOMER_LINK), REQUESTS_ID, Map.of("customer", CLIENTS_ID)), false)).isEmpty();
        assertThat(findMovedLinkColumn(newNeed(Map.of()), Map.of("customer", CLIENTS_ID))).isNull();

        verifyNoInteractions(dataTableService);
    }

    @Test
    void testAMovedLinkIsFoundByItsIdOnly() {
        TableNeed need = newNeed(CUSTOMER_LINK);

        whenRequests(requestsLinkedTo(CLIENTS_ID));

        assertThat(findMovedLinkColumn(need, Map.of("customer", CLIENTS_ID))).isNull();
        assertThat(findMovedLinkColumn(need, Map.of("customer", CUSTOMERS_ID))).isEqualTo("customer");
        assertThat(findMovedLinkColumn(need, Map.of())).isEqualTo("customer");

        when(dataTableService.fetchDataTableInfo(CLIENTS_ID, ENVIRONMENT_ID)).thenReturn(Optional.empty());

        assertThat(findMovedLinkColumn(need, Map.of("customer", CLIENTS_ID))).isNull();

        whenRequests(
            newDataTableInfo(REQUESTS_ID, "requests", WORKSPACE_ID, new ColumnSpec("customer", ColumnType.NUMBER)));

        assertThat(findMovedLinkColumn(need, Map.of("customer", CLIENTS_ID))).isEqualTo("customer");
    }

    @Test
    void testEveryMovedLinkIsNamed() {
        TableNeed need = newNeed(Map.of("supplier", CUSTOMER_LINK, "customer", CUSTOMER_LINK, "branch", CUSTOMER_LINK));

        whenRequests(requestsLinkedTo(CLIENTS_ID));

        assertThat(
            appLinkedTables.getMovedLinkColumns(
                WORKSPACE_ID, ENVIRONMENT_ID, need,
                new Confirmed<>(
                    need, REQUESTS_ID,
                    Map.of("branch", CLIENTS_ID, "customer", CLIENTS_ID, "supplier", CLIENTS_ID))))
                        .containsExactly("branch", "supplier");
    }

    @Test
    void testAnUnexpectedErrorOfALookupIsPassedOn() {
        IllegalStateException illegalStateException = new IllegalStateException("No connection");

        when(dataTableService.fetchDataTableInfo(anyLong(), anyLong())).thenThrow(illegalStateException);

        assertThatThrownBy(() -> findMovedLinkColumn(newNeed(CUSTOMER_LINK), Map.of("customer", CUSTOMERS_ID)))
            .isSameAs(illegalStateException);
    }

    @Test
    void testALookupThatFailsFindsNoMovedLink() {
        TableNeed need = newNeed(CUSTOMER_LINK);
        Map<String, Long> linkedDataTableIds = Map.of("customer", CUSTOMERS_ID);

        when(dataTableService.fetchDataTableInfo(REQUESTS_ID, ENVIRONMENT_ID)).thenReturn(Optional.empty());

        assertThat(findMovedLinkColumn(need, linkedDataTableIds)).isNull();

        whenRequests(
            newDataTableInfo(REQUESTS_ID, "requests", 7L, new ColumnSpec("customer", ColumnType.NUMBER)));

        assertThat(findMovedLinkColumn(need, linkedDataTableIds)).isNull();

        when(dataTableService.fetchDataTableInfo(anyLong(), anyLong())).thenThrow(new UnsupportedOperationException());

        assertThat(findMovedLinkColumn(need, linkedDataTableIds)).isNull();

        AppLinkedTables withoutDataTables = new AppLinkedTables(
            new StaticListableBeanFactory().getBeanProvider(DataTableService.class));

        assertThat(
            withoutDataTables.findMovedLinkColumn(
                WORKSPACE_ID, ENVIRONMENT_ID, need, new Confirmed<>(need, REQUESTS_ID, linkedDataTableIds))).isNull();
        assertBindingInvalid(
            () -> withoutDataTables.resolve(
                WORKSPACE_ID, ENVIRONMENT_ID, requestsLinkedTo(CUSTOMERS_ID), need, null, true));
    }

    private static void assertBindingInvalid(Runnable runnable) {
        assertThatThrownBy(runnable::run)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_DATA_TABLE_BINDING_INVALID.getErrorKey()))
            .hasMessageContaining("'customer'");
    }

    private void assertRefused(long targetDataTableId, Map<String, Long> storedDataTableIds, boolean chosen) {
        assertBindingInvalid(() -> resolve(targetDataTableId, storedDataTableIds, chosen));
    }

    private void assertRefusedInEveryCase() {
        for (boolean chosen : List.of(false, true)) {
            assertRefused(CUSTOMERS_ID, Map.of(), chosen);
            assertRefused(CUSTOMERS_ID, Map.of("customer", CUSTOMERS_ID), chosen);
            assertRefused(CUSTOMERS_ID, Map.of("customer", CLIENTS_ID), chosen);
        }
    }

    private @Nullable String findMovedLinkColumn(TableNeed need, Map<String, Long> linkedDataTableIds) {
        return appLinkedTables.findMovedLinkColumn(
            WORKSPACE_ID, ENVIRONMENT_ID, need, new Confirmed<>(need, REQUESTS_ID, linkedDataTableIds));
    }

    private static DataTableInfo newDataTableInfo(
        long dataTableId, String name, @Nullable Long workspaceId, ColumnSpec... columnSpecs) {

        return new DataTableInfo(dataTableId, name, workspaceId, null, List.of(columnSpecs), Instant.EPOCH);
    }

    private static TableNeed newNeed(LinkNeed linkNeed) {
        return newNeed(Map.of("customer", linkNeed));
    }

    private static TableNeed newNeed(Map<String, LinkNeed> links) {
        return new TableNeed(
            "requests", Map.of("customer", ColumnType.LINK), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of(), links);
    }

    private static DataTableInfo requestsLinkedTo(long targetDataTableId) {
        return newDataTableInfo(
            REQUESTS_ID, "requests", WORKSPACE_ID,
            new ColumnSpec("Customer", ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, null)));
    }

    private Map<String, Long> resolve(long targetDataTableId, Map<String, Long> storedDataTableIds, boolean chosen) {
        return resolve(targetDataTableId, CUSTOMER_LINK, storedDataTableIds, chosen);
    }

    private Map<String, Long> resolve(
        long targetDataTableId, LinkNeed confirmedLink, Map<String, Long> storedDataTableIds, boolean chosen) {

        return appLinkedTables.resolve(
            WORKSPACE_ID, ENVIRONMENT_ID, requestsLinkedTo(targetDataTableId), newNeed(CUSTOMER_LINK),
            new Confirmed<>(newNeed(confirmedLink), REQUESTS_ID, storedDataTableIds), chosen);
    }

    private void whenDataTable(
        long dataTableId, String name, @Nullable Long workspaceId, ColumnSpec... columnSpecs) {

        when(dataTableService.fetchDataTableInfo(dataTableId, ENVIRONMENT_ID))
            .thenReturn(Optional.of(newDataTableInfo(dataTableId, name, workspaceId, columnSpecs)));
    }

    private void whenRequests(DataTableInfo dataTableInfo) {
        when(dataTableService.fetchDataTableInfo(REQUESTS_ID, ENVIRONMENT_ID)).thenReturn(Optional.of(dataTableInfo));
    }
}
