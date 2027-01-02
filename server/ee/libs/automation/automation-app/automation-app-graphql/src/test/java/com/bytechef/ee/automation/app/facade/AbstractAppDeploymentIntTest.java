/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 */
@Import(PostgreSQLContainerConfiguration.class)
abstract class AbstractAppDeploymentIntTest extends AbstractAppProjectIntTest {

    static final String CHAT = "chat";
    static final String HELPER = "helper";
    static final String ITEMS = "items";
    static final String ORDERS = "orders";

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired
    AppConfirmedNeedsFacade appConfirmedNeedsFacade;

    @Autowired
    AppInstanceFacade appInstanceFacade;

    @Autowired
    AppPreviewFacade appPreviewFacade;

    @Autowired
    ConnectionService connectionService;

    @MockitoBean
    DataTableService dataTableService;

    @Autowired
    ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    WorkspaceConnectionService workspaceConnectionService;

    @BeforeEach
    void beforeEachDeploymentTest() {
        projectWorkflowFacade.addWorkflow(
            projectId, JsonUtils.write(Map.of("label", "Deployable", "tasks", List.of(), "triggers", List.of())));
    }

    static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(appErrorType.getErrorKey()));
    }

    static void assertDataTableNotFound(ThrowingCallable throwingCallable, long dataTableId) {
        ConfigurationException notFoundException = AppDataTableBindingRules.newNotFoundException(dataTableId);

        assertErrorType(throwingCallable, AppErrorType.APP_DATA_TABLE_NOT_FOUND);
        assertThatThrownBy(throwingCallable).hasMessage(notFoundException.getMessage());
    }

    static void assertLinkedTableNotFound(ThrowingCallable throwingCallable) {
        assertErrorType(throwingCallable, AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertThatThrownBy(throwingCallable).hasMessage(
            "The link column 'customer' of data table 'requests' links to a table that was not found in the "
                + "workspace and environment of the app");
    }

    static AppNeeds agentNeeds(UUID projectUuid, String workflowUuid) {
        return new AppNeeds(
            Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(HELPER, new AgentNeed(projectUuid, workflowUuid, "Order helper")));
    }

    static AppNeedChoices agentChoice(long projectDeploymentId) {
        return new AppNeedChoices(
            Map.of(), Map.of(), Map.of(), Map.of(), Map.of(HELPER, projectDeploymentId));
    }

    static AppNeeds chatNeeds(String... actionNames) {
        return new AppNeeds(
            Map.of(), Map.of(),
            Map.of(CHAT, new ConnectionNeed("slack", 1, List.of(actionNames), List.of(), false, List.of())),
            Map.of());
    }

    static AppNeedChoices chatChoice(long connectionId) {
        return new AppNeedChoices(Map.of(), Map.of(CHAT, connectionId), Map.of(), Map.of());
    }

    void changeVersion(long projectDeploymentId, int projectVersion) {
        projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, projectVersion);
    }

    long confirmAndSwitchOn(long appInstanceId, int projectVersion, long connectionId) {
        appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, chatChoice(connectionId));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        return appInstanceId;
    }

    long createConnection(Environment environment) {
        Connection connection = connectionService.create(
            null, "slack", 1, environment.ordinal(), "slack-" + COUNTER.incrementAndGet(), Map.of(),
            PlatformType.AUTOMATION);

        workspaceConnectionService.create(connection.getId(), workspaceId);

        return connection.getId();
    }

    long createConnectionOfAnotherWorkspace(Environment environment) {
        Connection connection = connectionService.create(
            null, "slack", 1, environment.ordinal(), "slack-" + COUNTER.incrementAndGet(), Map.of(),
            PlatformType.AUTOMATION);

        workspaceConnectionService.create(connection.getId(), createWorkspace());

        return connection.getId();
    }

    long deploy(int projectVersion, Environment environment) {
        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectId, projectVersion, environment, "Deployment " + COUNTER.incrementAndGet(), null);

        return deployedProject.projectDeploymentId();
    }

    long deployOtherProject(long otherProjectId, Environment environment, boolean enabled) {
        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            otherProjectId, 1, environment, "Other " + COUNTER.incrementAndGet(), null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        if (enabled) {
            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

            for (String workflowId : projectWorkflowService.getProjectWorkflowIds(otherProjectId, 1)) {
                projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, true);
            }
        }

        return projectDeploymentId;
    }

    AppInstance getAppInstance(long appId, long projectDeploymentId) {
        return appInstanceService.fetchAppInstance(appId, projectDeploymentId)
            .orElseThrow();
    }

    void denyDataTableScope(long dataTableId, String scope) {
        when(permissionService.hasResourceScope(eq(dataTableId), eq("DataTable"), eq(scope))).thenReturn(false);
    }

    long publishStandaloneTableNeeds(Map<String, TableNeed> tableNeeds) {
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(appId, new AppNeeds(Map.of(), tableNeeds, Map.of(), Map.of()));

        publishProject();

        return appId;
    }

    void grantAppDeployOnly() {
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), eq("APP_MANAGE"), any()))
            .thenReturn(false);
        when(permissionService.hasResourceScope(any(), anyString(), eq("APP_MANAGE"))).thenReturn(false);
    }

    void grantEverything() {
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), anyString(), any())).thenReturn(true);
        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
    }

    static AppNeeds itemsNeeds() {
        return itemsNeeds(AppDataTableOperation.READ);
    }

    static AppNeeds itemsNeeds(AppDataTableOperation... operations) {
        return new AppNeeds(
            Map.of(),
            Map.of(
                ITEMS,
                new TableNeed(ITEMS, Map.of("name", ColumnType.STRING), Set.of(operations), null, List.of(), Map.of())),
            Map.of(), Map.of());
    }

    static AppNeedChoices itemsChoice(long dataTableId) {
        return new AppNeedChoices(Map.of(ITEMS, dataTableId), Map.of(), Map.of(), Map.of());
    }

    static AppNeeds ordersNeeds() {
        return new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(ORDERS, new ApiCollectionNeed(ORDERS, List.of())));
    }

    static AppNeedChoices ordersChoice(long apiCollectionId) {
        return new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of(ORDERS, apiCollectionId));
    }

    static TableNeed writingItemsNeed(AppDataTableOperation operation) {
        return new TableNeed(
            ITEMS, Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.READ, operation), null,
            List.of("name"), Map.of());
    }

    void stubDataTable(long dataTableId, long dataTableWorkspaceId, ColumnType nameColumnType) {
        when(dataTableService.fetchDataTableInfo(eq(dataTableId), anyLong()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        dataTableId, "Items", dataTableWorkspaceId, null,
                        List.of(new ColumnSpec("name", nameColumnType, null)), Instant.now())));
    }

    static List<Object> toLiveOwnerColumns(ConfirmedNeedDTO confirmedNeed) {
        List<Object> ownerColumns = new ArrayList<>();

        for (Map<String, ?> liveNeed : confirmedNeed.liveNeeds()) {
            ownerColumns.add(liveNeed.get("ownerColumn"));
        }

        return ownerColumns;
    }

    static ColumnSpec linkColumn(String name, long targetDataTableId) {
        return new ColumnSpec(name, ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, null));
    }

    static TableNeed linkedRequestsNeed(String linkedTableName, String... linkedColumnNames) {
        Map<String, ColumnType> linkedColumns = new HashMap<>();

        for (String linkedColumnName : linkedColumnNames) {
            linkedColumns.put(linkedColumnName, ColumnType.STRING);
        }

        return new TableNeed(
            "requests", Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK),
            Set.of(AppDataTableOperation.READ), null, List.of(), Map.of(),
            Map.of("customer", new LinkNeed(linkedTableName, linkedColumns, "name")));
    }

    int publishTableNeeds(long appId, Map<String, TableNeed> tableNeeds) {
        appDraftFacade.updateNeeds(
            appId, new AppNeeds(Map.of(), tableNeeds, Map.of(), Map.of()), NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        return publishProject();
    }

    void stubTable(long dataTableId, String name, ColumnSpec... columnSpecs) {
        when(dataTableService.fetchDataTableInfo(eq(dataTableId), anyLong()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(dataTableId, name, workspaceId, null, List.of(columnSpecs), Instant.now())));
    }

    void stubLinkedTable(long dataTableId, String name, String... columnNames) {
        ColumnSpec[] columnSpecs = Arrays.stream(columnNames)
            .map(columnName -> new ColumnSpec(columnName, ColumnType.STRING))
            .toArray(ColumnSpec[]::new);

        stubTable(dataTableId, name, columnSpecs);
    }

    void stubRequestsLinkedTo(long dataTableId, long targetDataTableId) {
        stubTable(
            dataTableId, "requests", new ColumnSpec("title", ColumnType.STRING),
            linkColumn("customer", targetDataTableId));
    }

    long createByteChefAppNeedingItems() {
        long appId = createByteChefApp("Tables");

        appDraftFacade.updateNeeds(appId, itemsNeeds(), NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        return appId;
    }

    long publishStandaloneApp(String... actionNames) {
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, chatNeeds(actionNames));

        publishProject();

        return appId;
    }
}
