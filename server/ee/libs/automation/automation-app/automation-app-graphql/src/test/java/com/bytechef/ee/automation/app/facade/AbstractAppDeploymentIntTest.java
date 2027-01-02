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
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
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
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    AppInstance getAppInstance(long appId, long projectDeploymentId) {
        return appInstanceService.fetchAppInstance(appId, projectDeploymentId)
            .orElseThrow();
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

    void stubDataTable(long dataTableId, long dataTableWorkspaceId, ColumnType nameColumnType) {
        when(dataTableService.fetchDataTableInfo(eq(dataTableId), anyLong()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        dataTableId, "Items", dataTableWorkspaceId, null,
                        List.of(new ColumnSpec("name", nameColumnType, null)), Instant.now())));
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
