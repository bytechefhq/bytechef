/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.dto.MovedLinkDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.security.AppInstanceEnvironmentResolver;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 */
class AppConfirmedNeedsFacadeIntTest extends AbstractAppDeploymentIntTest {

    private static final long CLIENTS_ID = 120L;
    private static final long CUSTOMERS_ID = 110L;
    private static final long REQUESTS_ID = 71L;
    private static final long SUPPLIERS_ID = 130L;
    private static final Map<String, ColumnType> REQUEST_COLUMNS = Map.of(
        "requester", ColumnType.STRING, "title", ColumnType.STRING);

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @MockitoSpyBean
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @MockitoSpyBean
    private AppProjectAccess appProjectAccess;

    @Autowired
    private ProjectFacade projectFacade;

    @Test
    void testConfirmRefusesWhatCannotFillTheNeed() {
        long appId = publishStandaloneApp("sendMessage");
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();
        long stagingConnectionId = createConnection(Environment.STAGING);

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, chatChoice(stagingConnectionId)),
            AppErrorType.APP_CONNECTION_NOT_BINDABLE);
        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(
                appInstanceId, 1,
                new AppNeedChoices(
                    Map.of(), Map.of("unknown", createConnection(Environment.PRODUCTION)), Map.of(), Map.of())),
            AppErrorType.APP_NEEDS_INVALID);
        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, 7, chatChoice(stagingConnectionId)),
            AppErrorType.APP_VERSION_NOT_FOUND);
        assertErrorType(
            () -> appConfirmedNeedsFacade.withdraw(appInstanceId, "unknown", CHAT, "need-hash"),
            AppErrorType.APP_NEEDS_INVALID);

        long previewId = appPreviewFacade.getPreview(appId)
            .appInstance()
            .id();

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(previewId, 1, AppNeedChoices.empty()),
            AppErrorType.APP_PREVIEW_NOT_SUPPORTED);
        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).isEmpty();
    }

    @Test
    void testConfirmRefusesAConnectionOfAnotherWorkspace() {
        long appId = publishStandaloneApp("sendMessage");
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(
                appInstanceId, 1, chatChoice(createConnectionOfAnotherWorkspace(Environment.PRODUCTION))),
            AppErrorType.APP_CONNECTION_NOT_BINDABLE);
    }

    @Test
    void testConfirmRefusesADataTableOfAnotherWorkspaceOrWithAnotherColumnType() {
        long appId = createByteChefAppNeedingItems();

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        stubDataTable(51L, workspaceId, ColumnType.NUMBER);
        stubDataTable(52L, createWorkspace(), ColumnType.STRING);

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(51L)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(52L)),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(53L)),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);

        stubDataTable(54L, workspaceId, ColumnType.STRING);

        assertThat(appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(54L))
            .needs()).singleElement()
                .extracting(ConfirmedNeedDTO::fillingId)
                .isEqualTo(54L);
    }

    @Test
    void testConfirmRefusesOneTableForANeedThatWritesTheOwnerColumnOfAnother() {
        long appId = createByteChefApp("Owners");

        TableNeed ownedNeed = new TableNeed(
            "requests", REQUEST_COLUMNS, Set.of(AppDataTableOperation.READ), "requester", List.of(), Map.of());
        TableNeed writingNeed = new TableNeed(
            "tickets", REQUEST_COLUMNS, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"), Map.of());

        appDraftFacade.updateNeeds(
            appId, new AppNeeds(Map.of(), Map.of("mine", ownedNeed, "others", writingNeed), Map.of(), Map.of()),
            NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        stubRequestsDataTable(61L);
        stubRequestsDataTable(62L);

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(
                appInstanceId, projectVersion,
                new AppNeedChoices(Map.of("mine", 61L, "others", 61L), Map.of(), Map.of(), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).isEmpty();

        assertThat(appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion,
            new AppNeedChoices(Map.of("mine", 61L, "others", 62L), Map.of(), Map.of(), Map.of()))
            .needs()).extracting(ConfirmedNeedDTO::fillingId)
                .containsExactlyInAnyOrder(61L, 62L);
    }

    @Test
    void testConfirmAcceptsATableWithAnUnlistedLinkColumnAndATableTargetedByOne() {
        long appId = createByteChefAppNeedingItems();

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        stubTable(71L, "Items", new ColumnSpec("name", ColumnType.STRING), linkColumn("customer", 72L));
        stubDataTable(73L, workspaceId, ColumnType.STRING);

        when(dataTableService.getLinksTo(eq(73L), anyLong())).thenReturn(List.of(new DataTableLinkColumn()));

        for (long dataTableId : List.of(71L, 73L)) {
            assertThat(appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(dataTableId))
                .needs()).extracting(ConfirmedNeedDTO::fillingId)
                    .containsExactly(dataTableId);
            assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of());
        }
    }

    @Test
    void testAVersionWithinTheConfirmedNeedKeepsTheLinkedTableUnderAnotherName() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name", "city");

        int projectVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name", "city"));

        long projectDeploymentId = deploy(projectVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of("customer", CUSTOMERS_ID));

        stubLinkedTable(CUSTOMERS_ID, "clients", "name", "city");

        int narrowerVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, narrowerVersion)).isEmpty();

        changeVersion(projectDeploymentId, narrowerVersion);

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(
            Map.of("customer", CUSTOMERS_ID), Map.of("customer", CUSTOMERS_ID));
        assertThat(getUsedConfirmedNeed(appInstanceId).coveredByOtherRow()).isTrue();
    }

    @Test
    void testALinkPointedAtAnotherTableAsksAPersonAndNeedsTheNewName() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name", "city");
        stubLinkedTable(CLIENTS_ID, "clients", "name", "city");

        int projectVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name", "city"));

        long projectDeploymentId = deploy(projectVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        stubRequestsLinkedTo(REQUESTS_ID, CLIENTS_ID);

        int narrowerVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        for (int version : List.of(projectVersion, narrowerVersion)) {
            assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, version))
                .extracting(MissingNeedDTO::label, MissingNeedDTO::linkColumn)
                .containsExactly(tuple("table requests", "customer"));
        }

        assertNotConfirmed(() -> changeVersion(projectDeploymentId, narrowerVersion));
        assertNotConfirmed(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, narrowerVersion, AppNeedChoices.empty()));

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        assertNotConfirmed(() -> appInstanceFacade.enableAppInstance(appInstanceId, true));
        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, narrowerVersion, requestsChoice(REQUESTS_ID)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);

        int renamedVersion = publishRequestsNeed(appId, linkedRequestsNeed("clients", "name"));

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, renamedVersion))
            .extracting(MissingNeedDTO::linkColumn)
            .containsOnlyNulls()
            .hasSize(1);

        appConfirmedNeedsFacade.confirm(appInstanceId, renamedVersion, requestsChoice(REQUESTS_ID));
        changeVersion(projectDeploymentId, renamedVersion);
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactlyInAnyOrder(
            Map.of("customer", CUSTOMERS_ID), Map.of("customer", CLIENTS_ID));
    }

    @Test
    void testConfirmingTheSameNeedAgainStoresTheNewLinkedTable() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");

        int projectVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));

        replaceCustomersByAnotherTable();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of("customer", CLIENTS_ID));
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion)).isEmpty();
    }

    @Test
    void testChoosingTheSameTableAgainKeepsARenamedLinkedTable() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");

        int projectVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));

        stubLinkedTable(CUSTOMERS_ID, "clients", "name");

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of("customer", CUSTOMERS_ID));
    }

    @Test
    void testAWiderVersionOfAMovedLinkAsksAPersonAlsoForATableOfTheSameName() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name", "city");

        int projectVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        long projectDeploymentId = deploy(projectVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        replaceCustomersByAnotherTable();

        int widerVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name", "city"));

        assertNotConfirmed(() -> changeVersion(projectDeploymentId, widerVersion));
        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of("customer", CUSTOMERS_ID));

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, requestsChoice(REQUESTS_ID));
        changeVersion(projectDeploymentId, widerVersion);

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactlyInAnyOrder(
            Map.of("customer", CUSTOMERS_ID), Map.of("customer", CLIENTS_ID));
    }

    @Test
    void testAVersionWithFewerLinksLeavesTheOtherLinkedTablesOut() {
        long appId = createByteChefApp("Linked");

        TableNeed customerNeed = linkedRequestsNeed("customers", "name");
        TableNeed ownedNeed = new TableNeed(
            "suppliers", REQUEST_COLUMNS, Set.of(AppDataTableOperation.READ), "requester", List.of(), Map.of());

        stubTable(
            REQUESTS_ID, "requests", new ColumnSpec("title", ColumnType.STRING), linkColumn("customer", CUSTOMERS_ID),
            linkColumn("supplier", SUPPLIERS_ID));
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");
        stubLinkedTable(SUPPLIERS_ID, "suppliers", "requester", "title");

        int projectVersion = publishRequestsNeed(appId, customerAndSupplierNeed());

        long projectDeploymentId = deploy(projectVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        int narrowerVersion = publishTableNeeds(appId, Map.of("mine", ownedNeed, "requests", customerNeed));

        appConfirmedNeedsFacade.confirm(
            appInstanceId, narrowerVersion,
            new AppNeedChoices(Map.of("mine", SUPPLIERS_ID), Map.of(), Map.of(), Map.of()));
        changeVersion(projectDeploymentId, narrowerVersion);

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactlyInAnyOrder(
            Map.of("customer", CUSTOMERS_ID, "supplier", SUPPLIERS_ID), Map.of("customer", CUSTOMERS_ID), Map.of());
    }

    @Test
    void testEveryLinkColumnThatNoLongerPointsToTheConfirmedTableIsNamed() {
        long appId = createByteChefApp("Linked");
        ColumnSpec titleColumnSpec = new ColumnSpec("title", ColumnType.STRING);

        stubTable(
            REQUESTS_ID, "requests", titleColumnSpec, linkColumn("customer", CUSTOMERS_ID),
            linkColumn("supplier", SUPPLIERS_ID));
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");
        stubLinkedTable(CLIENTS_ID, "clients", "name");
        stubLinkedTable(SUPPLIERS_ID, "suppliers", "title");

        int projectVersion = publishRequestsNeed(appId, customerAndSupplierNeed());

        long projectDeploymentId = deploy(projectVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        assertMovedLinks(appInstanceId);

        stubTable(
            REQUESTS_ID, "requests", titleColumnSpec, linkColumn("customer", CUSTOMERS_ID),
            linkColumn("supplier", CLIENTS_ID));

        assertMovedLinks(appInstanceId, "supplier");

        stubTable(REQUESTS_ID, "requests", titleColumnSpec, linkColumn("customer", CLIENTS_ID));

        assertMovedLinks(appInstanceId, "customer", "supplier");

        stubTable(REQUESTS_ID, "requests", titleColumnSpec, linkColumn("customer", CUSTOMERS_ID));

        int narrowerVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        changeVersion(projectDeploymentId, narrowerVersion);

        assertThat(appDeploymentFacade.getMovedLinks(List.of(appInstanceId))).isEmpty();
    }

    @Test
    void testTheMovedLinksOfSeveralAppsAreReadAtOnce() {
        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");

        List<Long> linkedAppInstanceIds = new ArrayList<>();

        for (String name : List.of("First", "Second", "Third")) {
            long appId = createByteChefApp(name);

            int projectVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

            long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

            appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));

            linkedAppInstanceIds.add(appInstanceId);
        }

        LinkSpec linkSpec = new LinkSpec(CUSTOMERS_ID, LinkDeleteRule.BLOCK, null);

        when(dataTableService.getLinkColumns(anyCollection(), anyLong())).thenReturn(
            List.of(new DataTableLinkColumn(REQUESTS_ID, Environment.PRODUCTION.ordinal(), "customer", linkSpec)));
        clearInvocations(dataTableService);

        assertThat(appDeploymentFacade.getMovedLinks(linkedAppInstanceIds)).isEmpty();

        verify(dataTableService).getLinkColumns(Set.of(REQUESTS_ID), Environment.PRODUCTION.ordinal());
        verifyNoMoreInteractions(dataTableService);

        stubRequestsLinkedTo(REQUESTS_ID, CLIENTS_ID);

        when(dataTableService.getLinkColumns(anyCollection(), anyLong())).thenReturn(List.of());

        assertThat(appDeploymentFacade.getMovedLinks(linkedAppInstanceIds))
            .containsOnlyKeys(linkedAppInstanceIds)
            .containsEntry(linkedAppInstanceIds.getFirst(), List.of(new MovedLinkDTO("requests", "customer")));
    }

    @Test
    void testTheMovedLinksOfAppsWithoutLinksAskForNoDataTable() {
        stubTable(71L, "Items", new ColumnSpec("name", ColumnType.STRING));

        long appId = createByteChefAppNeedingItems();

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(71L));

        clearInvocations(dataTableService);

        assertThat(appDeploymentFacade.getMovedLinks(List.of(appInstanceId))).isEmpty();

        verifyNoInteractions(dataTableService);
    }

    @Test
    void testAVersionNeverTakesTheLinkedTableOfAnotherRow() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name", "city", "phone");

        int olderVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name", "city", "phone"));

        long projectDeploymentId = deploy(olderVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, olderVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        replaceCustomersByAnotherTable();

        int newerVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        appConfirmedNeedsFacade.confirm(appInstanceId, newerVersion, requestsChoice(REQUESTS_ID));

        int mixedVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name", "city"));

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, newerVersion)).isEmpty();
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, mixedVersion))
            .extracting(MissingNeedDTO::linkColumn)
            .containsExactly("customer");
        assertNotConfirmed(() -> changeVersion(projectDeploymentId, mixedVersion));
        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactlyInAnyOrder(
            Map.of("customer", CUSTOMERS_ID), Map.of("customer", CLIENTS_ID));

        changeVersion(projectDeploymentId, newerVersion);

        assertThat(getUsedConfirmedNeed(appInstanceId).coveredByOtherRow()).isFalse();
    }

    @Test
    void testRowsWithDifferentLinkedTablesFillNoNarrowerNeed() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name", "city");

        int olderVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name", "city"));

        long projectDeploymentId = deploy(olderVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, olderVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        replaceCustomersByAnotherTable();

        int newerVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name", "phone"));

        appConfirmedNeedsFacade.confirm(appInstanceId, newerVersion, requestsChoice(REQUESTS_ID));

        int narrowVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, narrowVersion))
            .extracting(MissingNeedDTO::label)
            .containsExactly("table requests");
        assertNotConfirmed(() -> changeVersion(projectDeploymentId, narrowVersion));

        appConfirmedNeedsFacade.confirm(appInstanceId, narrowVersion, requestsChoice(REQUESTS_ID));
        changeVersion(projectDeploymentId, narrowVersion);

        assertThat(getUsedConfirmedNeed(appInstanceId).coveredByOtherRow()).isFalse();
    }

    @Test
    void testARemovedLinkedColumnAndADroppedTableStopNoVersion() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name", "city");
        stubDataTable(73L, workspaceId, ColumnType.STRING);

        TableNeed requestsNeed = linkedRequestsNeed("customers", "name", "city");
        TableNeed itemsNeed = itemsNeeds().tables()
            .get(ITEMS);

        int projectVersion = publishRequestsNeed(appId, requestsNeed);

        long projectDeploymentId = deploy(projectVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        stubLinkedTable(CUSTOMERS_ID, "customers", "name");

        int sameNeedVersion = publishRequestsNeed(appId, requestsNeed);

        changeVersion(projectDeploymentId, sameNeedVersion);

        when(dataTableService.fetchDataTableInfo(eq(REQUESTS_ID), anyLong())).thenReturn(Optional.empty());
        when(dataTableService.fetchDataTableInfo(eq(CUSTOMERS_ID), anyLong())).thenReturn(Optional.empty());

        int widerVersion = publishTableNeeds(appId, Map.of("requests", requestsNeed, ITEMS, itemsNeed));

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, widerVersion))
            .extracting(MissingNeedDTO::label)
            .containsExactly("table items");

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, itemsChoice(73L));
        changeVersion(projectDeploymentId, widerVersion);

        when(dataTableService.fetchDataTableInfo(anyLong(), anyLong()))
            .thenThrow(new UnsupportedOperationException());

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, widerVersion)).isEmpty();

        changeVersion(projectDeploymentId, sameNeedVersion);
    }

    @Test
    void testDeletingFromATableWhoseLinksWouldBeClearedIsNotConfirmed() {
        long appId = createByteChefApp("Delete");

        stubDataTable(73L, workspaceId, ColumnType.STRING);

        appDraftFacade.updateNeeds(
            appId, itemsNeeds(AppDataTableOperation.READ, AppDataTableOperation.DELETE),
            NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        DataTableLinkColumn dataTableLinkColumn = new DataTableLinkColumn();

        dataTableLinkColumn.setOnDelete(LinkDeleteRule.CLEAR);

        when(dataTableService.getLinksTo(73L, Environment.PRODUCTION.ordinal()))
            .thenReturn(List.of(dataTableLinkColumn));

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(73L)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).isEmpty();

        dataTableLinkColumn.setOnDelete(LinkDeleteRule.BLOCK);

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(73L));

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion)).isEmpty();
    }

    @Test
    void testALinkToATableOfWhichTheAppShowsOnlyOwnRowsIsRefusedByItsId() {
        long appId = createByteChefApp("Owners");

        TableNeed ownedNeed = new TableNeed(
            "people", Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.READ), "name", List.of(),
            Map.of());

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");
        stubLinkedTable(CLIENTS_ID, "people", "name");

        int projectVersion = publishTableNeeds(
            appId, Map.of("mine", ownedNeed, "requests", linkedRequestsNeed("customers", "name")));

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(
                appInstanceId, projectVersion,
                new AppNeedChoices(
                    Map.of("mine", CUSTOMERS_ID, "requests", REQUESTS_ID), Map.of(), Map.of(), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).isEmpty();

        appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion,
            new AppNeedChoices(Map.of("mine", CLIENTS_ID, "requests", REQUESTS_ID), Map.of(), Map.of(), Map.of()));

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion)).isEmpty();
    }

    @Test
    void testAMovedLinkOfTheOnlineVersionHidesNoConflictOfItsTables() {
        long appId = createByteChefApp("Owners");

        TableNeed ownedNeed = new TableNeed(
            "tickets", REQUEST_COLUMNS, Set.of(AppDataTableOperation.READ), "requester", List.of(), Map.of());
        TableNeed writingNeed = new TableNeed(
            "notes", REQUEST_COLUMNS, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"), Map.of());

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");
        stubRequestsDataTable(61L);
        stubRequestsDataTable(62L);

        int projectVersion = publishTableNeeds(
            appId,
            Map.of(
                "mine", ownedNeed, "others", writingNeed, "requests", linkedRequestsNeed("customers", "name")));

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion,
            new AppNeedChoices(
                Map.of("mine", 61L, "others", 62L, "requests", REQUESTS_ID), Map.of(), Map.of(), Map.of()));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        stubRequestsLinkedTo(REQUESTS_ID, CLIENTS_ID);

        int nextVersion = publishTableNeeds(appId, Map.of("others", writingNeed));

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(
                appInstanceId, nextVersion, new AppNeedChoices(Map.of("others", 61L), Map.of(), Map.of(), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testConfirmRefusesATableWhoseOwnerColumnCannotHoldAUserId() {
        long appId = createByteChefApp("Owner type");

        TableNeed ownedNeed = new TableNeed(
            "requests", Map.of("requester", ColumnType.BOOLEAN), Set.of(AppDataTableOperation.READ), "requester",
            List.of(), Map.of());

        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                appId, new AppNeeds(Map.of(), Map.of("mine", ownedNeed), Map.of(), Map.of()),
                NeedsAcceptance.LEAVE_UNACCEPTED),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testConfirmRefusesAnApiCollectionThatIsNotBindable() {
        long appId = createStandaloneApp("Orders");

        appDraftFacade.updateNeeds(appId, ordersNeeds());

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, ordersChoice(61L)),
            AppErrorType.APP_API_COLLECTION_NOT_BINDABLE);
        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).isEmpty();
    }

    @Test
    void testAppManageOnlyInStagingIsRefusedForADevelopmentConfirm() {
        long appId = publishStandaloneApp("sendMessage");
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.DEVELOPMENT)).getId();
        long connectionId = createConnection(Environment.DEVELOPMENT);

        AppInstanceEnvironmentResolver appInstanceEnvironmentResolver = new AppInstanceEnvironmentResolver(
            appInstanceService);

        when(permissionService.hasResourceScope(eq(appInstanceId), eq("AppInstance"), eq("APP_MANAGE")))
            .thenAnswer(invocation -> isAppManageGrantedIn(
                appInstanceEnvironmentResolver, appInstanceId, Environment.STAGING));

        assertThatThrownBy(() -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, chatChoice(connectionId)))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScope(eq(appInstanceId), eq("AppInstance"), eq("APP_MANAGE")))
            .thenAnswer(invocation -> isAppManageGrantedIn(
                appInstanceEnvironmentResolver, appInstanceId, Environment.DEVELOPMENT));

        assertThat(appConfirmedNeedsFacade.confirm(appInstanceId, 1, chatChoice(connectionId))
            .needs()).singleElement()
                .extracting(ConfirmedNeedDTO::fillingId)
                .isEqualTo(connectionId);
    }

    @Test
    void testAnIncompleteConfirmAnswersWithAList() {
        long appId = publishStandaloneApp("sendMessage");
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();

        assertThatThrownBy(() -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, AppNeedChoices.empty()))
            .isInstanceOfSatisfying(
                ConflictException.class, exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey());
                    assertThat(exception.getMessage()).contains("connection chat");
                });
    }

    @Test
    void testMissingNeedsCarryTheNeedOfTheAskedVersionNotTheConfirmedOne() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, 1)).singleElement()
            .satisfies(missingNeed -> {
                assertThat(missingNeed.kind()).isEqualTo(AppNeedFillings.CONNECTION);
                assertThat(missingNeed.key()).isEqualTo(CHAT);
                assertThat(missingNeed.label()).isEqualTo("connection chat");
                assertThat(missingNeed.need()
                    .get("componentName")).isEqualTo("slack");
                assertThat(missingNeed.need()
                    .get("actionNames")).isEqualTo(List.of("sendMessage"));
            });

        confirmAndSwitchOn(appInstanceId, 1, createConnection(Environment.PRODUCTION));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, widerVersion)).singleElement()
            .satisfies(missingNeed -> {
                assertThat(missingNeed.need()
                    .get("actionNames")).isEqualTo(List.of("sendMessage", "deleteMessage"));
                assertThat(missingNeed.needHash()).isNotEqualTo(
                    appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
                        .needs()
                        .getFirst()
                        .needHash());
            });
    }

    @Test
    void testConfirmingAheadAndWithdrawingOneOfTwoRowsOfAKeyKeepsTheOnlineVersionWorking() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, widerVersion, chatChoice(createConnection(Environment.PRODUCTION)));

        assertThat(confirmedNeeds.needs()).hasSize(2);
        assertThat(confirmedNeeds.needs()).extracting(ConfirmedNeedDTO::usedByLiveVersion)
            .containsExactlyInAnyOrder(true, false);

        ConfirmedNeedDTO aheadNeed = confirmedNeeds.needs()
            .stream()
            .filter(confirmedNeed -> !confirmedNeed.usedByLiveVersion())
            .findFirst()
            .orElseThrow();

        changeVersion(projectDeploymentId, widerVersion);
        changeVersion(projectDeploymentId, 1);

        appConfirmedNeedsFacade.withdraw(appInstanceId, AppNeedFillings.CONNECTION, CHAT, aheadNeed.needHash());

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, 1)).isEmpty();
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, widerVersion))
            .extracting(MissingNeedDTO::label)
            .containsExactly("connection chat");
        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).singleElement()
                .satisfies(confirmedNeed -> assertThat(confirmedNeed.usedByLiveVersion()).isTrue());
    }

    @Test
    void testAConfirmedNeedSaysWhetherAnotherRowCoversTheLiveNeed() {
        long connectionId = createConnection(Environment.PRODUCTION);
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, connectionId);

        assertThat(getUsedConfirmedNeed(appInstanceId).coveredByOtherRow()).isFalse();

        appDraftFacade.updateNeeds(appId, chatNeeds("deleteMessage", "sendMessage"));

        int widerVersion = publishProject();

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(connectionId));

        ConfirmedNeedDTO usedConfirmedNeed = getUsedConfirmedNeed(appInstanceId);

        assertThat(usedConfirmedNeed.coveredByOtherRow()).isTrue();

        appConfirmedNeedsFacade.confirm(
            appInstanceId, widerVersion, chatChoice(createConnection(Environment.PRODUCTION)));

        assertThat(getUsedConfirmedNeed(appInstanceId).coveredByOtherRow()).isFalse();

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(connectionId));
        appConfirmedNeedsFacade.withdraw(
            appInstanceId, AppNeedFillings.CONNECTION, CHAT, usedConfirmedNeed.needHash());

        assertThat(getUsedConfirmedNeed(appInstanceId).coveredByOtherRow()).isFalse();
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, 1)).isEmpty();
    }

    @Test
    void testAConfirmedTableNamesTheNeedOfTheLiveVersionThatAddsAnOwnerColumn() {
        stubRequestsDataTable(REQUESTS_ID);

        long appId = createStandaloneApp("Portal");
        int openVersion = publishTableNeeds(appId, Map.of("requests", requestsNeed(null)));
        long projectDeploymentId = deploy(openVersion, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(
            appInstanceId, openVersion,
            new AppNeedChoices(Map.of("requests", REQUESTS_ID), Map.of(), Map.of(), Map.of()));

        assertThat(getLiveOwnerColumns(appInstanceId)).containsExactly(Collections.singletonList(null));

        changeVersion(projectDeploymentId, publishTableNeeds(appId, Map.of("requests", requestsNeed("requester"))));

        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).singleElement()
                .satisfies(confirmedNeed -> assertThat(confirmedNeed.need()
                    .get("ownerColumn")).isNull());
        assertThat(getLiveOwnerColumns(appInstanceId)).containsExactly(List.of("requester"));
    }

    @Test
    void testAConfirmedTableNamesNoNeedOfTheLiveVersionThatRemovesTheOwnerColumn() {
        stubRequestsDataTable(REQUESTS_ID);

        long appId = createStandaloneApp("Portal");
        int ownedVersion = publishTableNeeds(appId, Map.of("requests", requestsNeed("requester")));
        long projectDeploymentId = deploy(ownedVersion, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(
            appInstanceId, ownedVersion,
            new AppNeedChoices(Map.of("requests", REQUESTS_ID), Map.of(), Map.of(), Map.of()));

        assertThat(getLiveOwnerColumns(appInstanceId)).containsExactly(List.of("requester"));

        changeVersion(projectDeploymentId, publishTableNeeds(appId, Map.of("requests", requestsNeed(null))));

        assertThat(getLiveOwnerColumns(appInstanceId)).containsExactly(List.of());
    }

    @Test
    void testConfirmingAndWithdrawingAreAudited() {
        long appId = publishStandaloneApp("sendMessage");
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();

        clearInvocations(appAuditPublisher);

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, 1, chatChoice(createConnection(Environment.PRODUCTION)));

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_NEEDS_CONFIRMED, appId, Map.of("appInstanceId", appInstanceId, "projectVersion", 1));

        ConfirmedNeedDTO confirmedNeed = confirmedNeeds.needs()
            .getFirst();

        String needHash = confirmedNeed.needHash();

        appConfirmedNeedsFacade.withdraw(appInstanceId, AppNeedFillings.CONNECTION, CHAT, "other");
        appConfirmedNeedsFacade.withdraw(appInstanceId, AppNeedFillings.CONNECTION, CHAT, needHash);
        appConfirmedNeedsFacade.withdraw(appInstanceId, AppNeedFillings.CONNECTION, CHAT, needHash);

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_NEED_WITHDRAWN, appId,
            Map.of(
                "appInstanceId", appInstanceId, "kind", AppNeedFillings.CONNECTION, "key", CHAT, "needHash",
                needHash));
        verifyNoMoreInteractions(appAuditPublisher);
    }

    @Test
    void testChoosingAnotherConnectionForTheSameNeedChangesThatRow() {
        long appId = publishStandaloneApp("sendMessage");
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();
        long secondConnectionId = createConnection(Environment.PRODUCTION);

        appConfirmedNeedsFacade.confirm(appInstanceId, 1, chatChoice(createConnection(Environment.PRODUCTION)));

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, 1, chatChoice(secondConnectionId));

        assertThat(confirmedNeeds.needs()).singleElement()
            .extracting(ConfirmedNeedDTO::fillingId)
            .isEqualTo(secondConnectionId);
    }

    @Test
    void testFillingAWorkflowOfAProjectTheCallerCannotSeeIsRefusedAlsoForAnAcceptedNeed() {
        long otherProjectId = createProject("Other");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(otherProjectId, "Approve", CLOSED_SCHEMA);

        projectFacade.publishProject(otherProjectId, null, false);

        long otherProjectDeploymentId = projectDeploymentFacade
            .deployProject(otherProjectId, 1, Environment.PRODUCTION, "Other", null)
            .projectDeploymentId();

        doReturn(
            Optional.of(
                new CallableWorkflow(
                    "workflow-id", "trigger_1", "Approve", null, CLOSED_SCHEMA, null, Map.of())))
                        .when(appCallableWorkflowResolver)
                        .resolve(
                            anyLong(), any(Environment.class), anyLong(), any(String.class));

        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "approve",
                    new WorkflowNeed(getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString(), null, null)),
                Map.of(),
                Map.of(CHAT, new ConnectionNeed("slack", 1, List.of("sendMessage"), List.of(), false, List.of())),
                Map.of()));

        int projectVersion = publishProject();

        long firstAppInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();
        long secondAppInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();
        long connectionId = createConnection(Environment.PRODUCTION);
        AppNeedChoices choices = new AppNeedChoices(
            Map.of(), Map.of(CHAT, connectionId), Map.of("approve", otherProjectDeploymentId), Map.of());

        appConfirmedNeedsFacade.confirm(firstAppInstanceId, projectVersion, choices);

        doReturn(false).when(appProjectAccess)
            .isProjectAccessible(argThat((Project project) -> Objects.equals(project.getId(), otherProjectId)));

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(secondAppInstanceId, projectVersion, choices),
            AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
        assertThat(Objects.requireNonNull(appConfirmedNeedsFacade.getConfirmedNeeds(secondAppInstanceId))
            .needs()).isEmpty();
    }

    @Test
    void testAStandaloneAppIsSwitchedOnOnlyWithItsTableConfirmed() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createStandaloneApp("Portal");

        AppNeeds chatNeeds = chatNeeds("sendMessage");
        AppNeeds itemsNeeds = itemsNeeds(AppDataTableOperation.READ, AppDataTableOperation.DELETE);
        AppNeeds workflowNeeds = workflowNeeds(projectWorkflow);

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(workflowNeeds.workflows(), itemsNeeds.tables(), chatNeeds.connections(), Map.of()));

        int projectVersion = publishProject();

        AppVersion appVersion = getAppVersion(appId, projectVersion);

        assertThat(appVersion.getNeeds()
            .tables()).isEqualTo(itemsNeeds.tables());

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();
        long connectionId = createConnection(Environment.PRODUCTION);

        stubDataTable(REQUESTS_ID, workspaceId, ColumnType.STRING);

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, chatChoice(connectionId)),
            AppErrorType.APP_NEEDS_NOT_CONFIRMED);
        assertErrorType(
            () -> appInstanceFacade.enableAppInstance(appInstanceId, true), AppErrorType.APP_NEEDS_NOT_CONFIRMED);

        appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion,
            new AppNeedChoices(Map.of(ITEMS, REQUESTS_ID), Map.of(CHAT, connectionId), Map.of(), Map.of()));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        assertThat(appInstanceService.getAppInstance(appInstanceId)
            .isEnabled()).isTrue();
    }

    @Test
    void testConfirmRefusesATableOfAStandaloneAppTheCallerMayNotSee() {
        long appId = publishStandaloneTableNeeds(itemsNeeds().tables());
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();

        stubDataTable(REQUESTS_ID, workspaceId, ColumnType.NUMBER);
        denyDataTableScope(REQUESTS_ID, "DATA_TABLE_VIEW");

        when(dataTableService.fetchDataTableInfo(eq(CLIENTS_ID), anyLong())).thenReturn(Optional.empty());

        assertDataTableNotFound(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, itemsChoice(REQUESTS_ID)), REQUESTS_ID);
        assertDataTableNotFound(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, itemsChoice(CLIENTS_ID)), CLIENTS_ID);
        assertThat(appDataTableService.getConfirmedRows(appInstanceId)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = AppDataTableOperation.class, names = {
        "CREATE", "UPDATE", "DELETE"
    })
    void testConfirmRefusesATableAStandaloneAppWritesAndTheCallerMayNotEdit(AppDataTableOperation operation) {
        long appId = publishStandaloneTableNeeds(Map.of(ITEMS, writingItemsNeed(operation)));
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();

        stubDataTable(REQUESTS_ID, workspaceId, ColumnType.STRING);
        denyDataTableScope(REQUESTS_ID, "DATA_TABLE_EDIT");

        assertDataTableNotFound(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, itemsChoice(REQUESTS_ID)), REQUESTS_ID);

        grantEverything();

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, 1, itemsChoice(REQUESTS_ID));

        assertThat(confirmedNeeds.needs()).hasSize(1);
    }

    @Test
    void testAMovedLinkOfAStandaloneAppNeedsTheRightToSeeTheNewLinkedTable() {
        long appId = publishStandaloneTableNeeds(Map.of("requests", linkedRequestsNeed("customers", "name")));
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");
        denyDataTableScope(CUSTOMERS_ID, "DATA_TABLE_VIEW");

        assertLinkedTableNotFound(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, requestsChoice(REQUESTS_ID)));

        grantEverything();

        appConfirmedNeedsFacade.confirm(appInstanceId, 1, requestsChoice(REQUESTS_ID));

        replaceCustomersByAnotherTable();
        denyDataTableScope(CLIENTS_ID, "DATA_TABLE_VIEW");

        assertLinkedTableNotFound(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, 1, requestsChoice(REQUESTS_ID)));
        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of("customer", CUSTOMERS_ID));

        grantEverything();

        appConfirmedNeedsFacade.confirm(appInstanceId, 1, requestsChoice(REQUESTS_ID));

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of("customer", CLIENTS_ID));
    }

    @Test
    void testAConfirmedTableOfAStandaloneAppIsNotAskedAgainButEveryChoiceIsChecked() {
        long appId = publishStandaloneTableNeeds(
            Map.of("requests", linkedRequestsNeed("customers", "name", "city")));
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubRequestsLinkedTo(SUPPLIERS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name", "city");

        appConfirmedNeedsFacade.confirm(appInstanceId, 1, requestsChoice(REQUESTS_ID));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        for (long dataTableId : List.of(REQUESTS_ID, SUPPLIERS_ID, CUSTOMERS_ID)) {
            denyDataTableScope(dataTableId, "DATA_TABLE_VIEW");
        }

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(), Map.of("requests", linkedRequestsNeed("customers", "name")), Map.of(), Map.of()));

        int narrowerVersion = publishProject();

        changeVersion(projectDeploymentId, narrowerVersion);

        appConfirmedNeedsFacade.confirm(appInstanceId, narrowerVersion, AppNeedChoices.empty());

        assertDataTableNotFound(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, narrowerVersion, requestsChoice(SUPPLIERS_ID)),
            SUPPLIERS_ID);
        assertDataTableNotFound(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, narrowerVersion, requestsChoice(REQUESTS_ID)),
            REQUESTS_ID);
        assertThat(appDataTableService.getConfirmedRows(appInstanceId))
            .extracting(AppDataTable::getDataTableId)
            .containsOnly(REQUESTS_ID);
    }

    @Test
    void testTheDataTableRightsOfTheCallerDoNotMatterForAByteChefApp() {
        long appId = createByteChefApp("Linked");
        int projectVersion = publishRequestsNeed(appId, linkedRequestsNeed("customers", "name"));
        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        stubRequestsLinkedTo(REQUESTS_ID, CUSTOMERS_ID);
        stubLinkedTable(CUSTOMERS_ID, "customers", "name");

        for (long dataTableId : List.of(REQUESTS_ID, CUSTOMERS_ID)) {
            denyDataTableScope(dataTableId, "DATA_TABLE_VIEW");
            denyDataTableScope(dataTableId, "DATA_TABLE_EDIT");
        }

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, requestsChoice(REQUESTS_ID));

        assertThat(getLinkedDataTableIds(appInstanceId)).containsExactly(Map.of("customer", CUSTOMERS_ID));
    }

    @Test
    void testAnAgentOfTheOwnProjectIsConfirmedWithoutAChoice() {
        ProjectWorkflow projectWorkflow = addAgent(projectId, "Order helper");
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(
            appId, agentNeeds(getProjectUuid(projectId), projectWorkflow.getUuidAsString()));

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();
        AppNeedChoices choices = agentChoice(1L);

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion))
            .extracting(MissingNeedDTO::kind, MissingNeedDTO::key, MissingNeedDTO::label)
            .containsExactly(tuple("agent", HELPER, "agent helper"));
        assertThatThrownBy(() -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, choices))
            .hasMessage("Agent 'helper' belongs to the app's own project and takes no deployment");
        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, choices),
            AppErrorType.APP_NEEDS_INVALID);

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion, AppNeedChoices.empty());

        assertThat(confirmedNeeds.needs())
            .extracting(
                ConfirmedNeedDTO::kind, ConfirmedNeedDTO::key, ConfirmedNeedDTO::fillingId,
                ConfirmedNeedDTO::usedByLiveVersion)
            .containsExactly(tuple("agent", HELPER, null, true));
    }

    @Test
    void testAnOwnAgentThatTheVersionDoesNotHaveIsNotConfirmed() {
        ProjectWorkflow projectWorkflow = addAgent(projectId, "Order helper");
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(
            appId, agentNeeds(getProjectUuid(projectId), projectWorkflow.getUuidAsString()));

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        ProjectWorkflow versionProjectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(projectId, projectVersion, projectWorkflow.getUuidAsString())
            .orElseThrow();

        projectWorkflowService.delete(projectId, projectVersion, versionProjectWorkflow.getWorkflowId());

        assertThatThrownBy(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, AppNeedChoices.empty()))
                .hasMessage(
                    "Agent 'helper' (Order helper) cannot be used by an app: there is no such agent in version " +
                        projectVersion + " of the project");
        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, AppNeedChoices.empty()),
            AppErrorType.APP_AGENT_NOT_BINDABLE);
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion)).hasSize(1);
    }

    @Test
    void testAnAgentOfAnotherProjectNeedsADeploymentThatRunsIt() {
        OtherAgent otherAgent = publishOtherAgent();
        long otherProjectId = otherAgent.projectId();
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, otherAgent.needs());

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        assertThatThrownBy(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, AppNeedChoices.empty()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("agent helper");

        List<Long> refusedProjectDeploymentIds = List.of(
            deployOtherProject(otherProjectId, Environment.DEVELOPMENT, true),
            deployOtherProject(otherProjectId, Environment.PRODUCTION, false),
            deploy(projectVersion, Environment.PRODUCTION), 987654L);

        for (long projectDeploymentId : refusedProjectDeploymentIds) {
            assertAgentDeploymentRefused(appInstanceId, projectVersion, projectDeploymentId);
        }

        long projectDeploymentId = deployOtherProject(otherProjectId, Environment.PRODUCTION, true);

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion, agentChoice(projectDeploymentId));

        assertThat(confirmedNeeds.needs()).extracting(ConfirmedNeedDTO::fillingId)
            .containsExactly(projectDeploymentId);
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion)).isEmpty();
    }

    @Test
    void testAnAgentWithoutAgentViewIsRefusedLikeAMissingDeployment() {
        OtherAgent otherAgent = publishOtherAgent();
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, otherAgent.needs());

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();
        long projectDeploymentId = deployOtherProject(otherAgent.projectId(), Environment.PRODUCTION, true);

        when(permissionService.hasWorkspaceScopeForProject(anyLong(), eq("AGENT_VIEW"))).thenReturn(false);

        assertAgentDeploymentRefused(appInstanceId, projectVersion, projectDeploymentId);
        assertAgentDeploymentRefused(appInstanceId, projectVersion, 987654L);
    }

    @Test
    void testAChoiceForAnAgentTheAppDoesNotNeedIsRefused() {
        long appId = publishStandaloneApp("sendMessage");
        long appInstanceId = getAppInstance(appId, deploy(1, Environment.PRODUCTION)).getId();

        assertThatThrownBy(
            () -> appConfirmedNeedsFacade.confirm(
                appInstanceId, 1,
                new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("support", 1L))))
                    .hasMessage("The app does not need an agent 'support'");
    }

    @Test
    void testAWorkflowAndAnAgentWithTheSameKeyGetDifferentDeployments() {
        OtherAgent otherAgent = publishOtherAgent();
        long workflowProjectId = createProject("Workflows");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(workflowProjectId, "Approve", CLOSED_SCHEMA);

        projectFacade.publishProject(workflowProjectId, null, false);

        AppNeeds otherAgentNeeds = otherAgent.needs();
        Map<String, AgentNeed> agentNeeds = otherAgentNeeds.agents();
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    HELPER,
                    new WorkflowNeed(
                        getProjectUuid(workflowProjectId), projectWorkflow.getUuidAsString(), null, null)),
                Map.of(), Map.of(), Map.of(), agentNeeds));

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();
        long agentDeploymentId = deployOtherProject(otherAgent.projectId(), Environment.PRODUCTION, true);
        long workflowDeploymentId = deployOtherProject(workflowProjectId, Environment.PRODUCTION, true);

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion,
            new AppNeedChoices(
                Map.of(), Map.of(), Map.of(HELPER, workflowDeploymentId), Map.of(),
                Map.of(HELPER, agentDeploymentId)));

        assertThat(confirmedNeeds.needs())
            .extracting(ConfirmedNeedDTO::kind, ConfirmedNeedDTO::key, ConfirmedNeedDTO::fillingId)
            .containsExactlyInAnyOrder(
                tuple("workflow", HELPER, workflowDeploymentId), tuple("agent", HELPER, agentDeploymentId));
    }

    @Test
    void testConfirmedAgentStaysConfirmedAfterARename() {
        OtherAgent otherAgent = publishOtherAgent();
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, otherAgent.needs());

        int projectVersion = publishProject();

        long projectDeploymentId = deploy(projectVersion, Environment.PRODUCTION);

        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();
        long agentDeploymentId = deployOtherProject(otherAgent.projectId(), Environment.PRODUCTION, true);

        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, agentChoice(agentDeploymentId));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        renameAgent(otherAgent.projectId(), otherAgent.workflowUuid(), "Sales helper");

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());
        appDraftFacade.updateNeeds(appId, otherAgent.needs());

        int renamedVersion = publishProject();

        AppVersion appVersion = getAppVersion(appId, renamedVersion);

        AppNeeds renamedNeeds = appVersion.getNeeds();

        assertThat(renamedNeeds.agents()
            .get(HELPER)
            .label()).isEqualTo("Sales helper");
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, renamedVersion)).isEmpty();

        changeVersion(projectDeploymentId, renamedVersion);

        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).extracting(ConfirmedNeedDTO::fillingId)
                .containsExactly(agentDeploymentId);
    }

    @Test
    void testWithdrawingAnAgentRemovesOnlyThatRow() {
        OtherAgent firstAgent = publishOtherAgent();
        OtherAgent secondAgent = publishOtherAgent();
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, firstAgent.needs());

        int firstVersion = publishProject();

        appDraftFacade.updateNeeds(appId, secondAgent.needs());

        int secondVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(firstVersion, Environment.PRODUCTION)).getId();
        long firstDeploymentId = deployOtherProject(firstAgent.projectId(), Environment.PRODUCTION, true);
        long secondDeploymentId = deployOtherProject(secondAgent.projectId(), Environment.PRODUCTION, true);

        appConfirmedNeedsFacade.confirm(appInstanceId, firstVersion, agentChoice(firstDeploymentId));

        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.confirm(
            appInstanceId, secondVersion, agentChoice(secondDeploymentId));

        assertThat(confirmedNeeds.needs())
            .extracting(ConfirmedNeedDTO::fillingId, ConfirmedNeedDTO::usedByLiveVersion)
            .containsExactlyInAnyOrder(tuple(firstDeploymentId, true), tuple(secondDeploymentId, false));

        ConfirmedNeedDTO aheadNeed = confirmedNeeds.needs()
            .stream()
            .filter(confirmedNeed -> !confirmedNeed.usedByLiveVersion())
            .findFirst()
            .orElseThrow();

        String needHash = aheadNeed.needHash();

        grantAppDeployOnly();

        assertThatThrownBy(
            () -> appConfirmedNeedsFacade.withdraw(appInstanceId, AppNeedFillings.AGENT, HELPER, needHash))
                .isInstanceOf(AccessDeniedException.class);

        grantEverything();

        ConfirmedNeedsDTO remainingNeeds = appConfirmedNeedsFacade.withdraw(
            appInstanceId, AppNeedFillings.AGENT, HELPER, needHash);

        assertThat(remainingNeeds.needs()).extracting(ConfirmedNeedDTO::fillingId)
            .containsExactly(firstDeploymentId);
    }

    private void assertAgentDeploymentRefused(
        long appInstanceId, int projectVersion, long projectDeploymentId) {

        AppNeedChoices choices = agentChoice(projectDeploymentId);

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, choices),
            AppErrorType.APP_AGENT_NOT_BINDABLE);
        assertThatThrownBy(() -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, choices))
            .hasMessage(
                ("Deployment %s cannot run the agent 'helper' (Order helper) for the app: it must be a switched-on "
                    + "PRODUCTION deployment that runs this agent, of a project whose agents you can see").formatted(
                        projectDeploymentId));
    }

    private OtherAgent publishOtherAgent() {
        long otherProjectId = createProject("Agents");

        ProjectWorkflow projectWorkflow = addAgent(otherProjectId, "Order helper");

        projectFacade.publishProject(otherProjectId, null, false);

        return new OtherAgent(otherProjectId, getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString());
    }

    private void assertMovedLinks(long appInstanceId, String... linkColumns) {
        ConfirmedNeedDTO usedConfirmedNeed = getUsedConfirmedNeed(appInstanceId);

        assertThat(usedConfirmedNeed.movedLinkColumns()).containsExactly(linkColumns);

        Map<Long, List<MovedLinkDTO>> movedLinks = appDeploymentFacade.getMovedLinks(List.of(appInstanceId));

        assertThat(movedLinks.getOrDefault(appInstanceId, List.of()))
            .extracting(MovedLinkDTO::key, MovedLinkDTO::linkColumn)
            .containsExactlyElementsOf(
                Arrays.stream(linkColumns)
                    .map(linkColumn -> tuple("requests", linkColumn))
                    .toList());
    }

    private static TableNeed customerAndSupplierNeed() {
        TableNeed customerNeed = linkedRequestsNeed("customers", "name");

        Map<String, LinkNeed> customerLinks = customerNeed.links();

        return new TableNeed(
            "requests",
            Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK, "supplier", ColumnType.LINK),
            customerNeed.operations(), null, List.of(), Map.of(),
            Map.of(
                "customer", customerLinks.get("customer"), "supplier",
                new LinkNeed("suppliers", Map.of("title", ColumnType.STRING), "title")));
    }

    private ConfirmedNeedDTO getUsedConfirmedNeed(long appInstanceId) {
        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId);

        List<ConfirmedNeedDTO> usedConfirmedNeeds = confirmedNeeds.needs()
            .stream()
            .filter(ConfirmedNeedDTO::usedByLiveVersion)
            .toList();

        assertThat(usedConfirmedNeeds).hasSize(1);

        return usedConfirmedNeeds.getFirst();
    }

    private static void assertNotConfirmed(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConflictException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey()))
            .hasMessageContaining("table requests");
    }

    private List<Map<String, Long>> getLinkedDataTableIds(long appInstanceId) {
        List<AppDataTable> confirmedRows = appDataTableService.getConfirmedRows(appInstanceId);

        return confirmedRows.stream()
            .map(AppDataTable::getLinkedDataTableIds)
            .toList();
    }

    private int publishRequestsNeed(long appId, TableNeed tableNeed) {
        return publishTableNeeds(appId, Map.of("requests", tableNeed));
    }

    private void replaceCustomersByAnotherTable() {
        stubRequestsLinkedTo(REQUESTS_ID, CLIENTS_ID);
        stubLinkedTable(CUSTOMERS_ID, "old_customers", "name", "city", "phone");
        stubLinkedTable(CLIENTS_ID, "customers", "name", "city", "phone");
    }

    private static AppNeedChoices requestsChoice(long dataTableId) {
        return new AppNeedChoices(Map.of("requests", dataTableId), Map.of(), Map.of(), Map.of());
    }

    private List<List<Object>> getLiveOwnerColumns(long appInstanceId) {
        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId);

        return confirmedNeeds.needs()
            .stream()
            .map(AbstractAppDeploymentIntTest::toLiveOwnerColumns)
            .toList();
    }

    private static TableNeed requestsNeed(@Nullable String ownerColumn) {
        return new TableNeed(
            "requests", REQUEST_COLUMNS, Set.of(AppDataTableOperation.READ), ownerColumn, List.of(), Map.of());
    }

    private void stubRequestsDataTable(long dataTableId) {
        when(dataTableService.fetchDataTableInfo(eq(dataTableId), anyLong()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        dataTableId, "Requests " + dataTableId, workspaceId, null,
                        List.of(
                            new ColumnSpec("requester", ColumnType.STRING, null),
                            new ColumnSpec("title", ColumnType.STRING, null)),
                        Instant.now())));
    }

    private static boolean isAppManageGrantedIn(
        AppInstanceEnvironmentResolver appInstanceEnvironmentResolver, long appInstanceId,
        Environment grantedEnvironment) {

        return appInstanceEnvironmentResolver.fetchEnvironment(appInstanceId)
            .filter(environment -> environment == grantedEnvironment)
            .isPresent();
    }

    private record OtherAgent(long projectId, UUID projectUuid, String workflowUuid) {

        AppNeeds needs() {
            return agentNeeds(projectUuid, workflowUuid);
        }
    }
}
