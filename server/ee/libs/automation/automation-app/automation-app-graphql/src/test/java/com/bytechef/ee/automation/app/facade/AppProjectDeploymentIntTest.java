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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.reach.AppReach.ConnectionReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 */
class AppProjectDeploymentIntTest extends AbstractAppDeploymentIntTest {

    private static final String API_ENDPOINT_DEFINITION = """
        {"label": "Endpoint", "tasks": [], "triggers": [
            {"name": "trigger_1", "type": "apiPlatform/v1/newApiRequest"}]}""";

    @Autowired
    private AppReachResolver appReachResolver;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectFacade projectFacade;

    @Test
    void testANewDeploymentCreatesTheAppSwitchedOffWithoutAKey() {
        long appId = publishStandaloneApp("sendMessage");

        long projectDeploymentId = deploy(1, Environment.PRODUCTION);

        AppInstance appInstance = getAppInstance(appId, projectDeploymentId);

        assertThat(appInstance.isEnabled()).isFalse();
        assertThat(appInstance.getSecretKeyHash()).isNull();
        assertThat(appInstance.isInVersion()).isTrue();
        assertThat(appInstance.getEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(appInstance.getWorkspaceId()).isEqualTo(workspaceId);
    }

    @Test
    void testAVersionChangeKeepsTheRowTheKeyTheUrlTheSignInTheSharingAndTheFillings() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();
        long connectionId = createConnection(Environment.PRODUCTION);

        appConfirmedNeedsFacade.confirm(appInstanceId, 1, chatChoice(connectionId));
        appInstanceFacade.updateAppInstance(appInstanceId, null, "https://chat.example.com");
        appInstanceService.updateUserAuth(appInstanceId, AppUserAuthMode.REQUIRED, "app-client");
        appInstanceService.updateVisibility(appInstanceId, ResourceVisibility.PRIVATE);

        AppSecretKeyDTO appSecretKey = rotateKey(appInstanceId);

        publishProject();
        changeVersion(projectDeploymentId, 2);

        AppInstance appInstance = getAppInstance(appId, projectDeploymentId);

        assertThat(appInstance.getId()).isEqualTo(appInstanceId);
        assertThat(appInstance.getProjectVersion()).isEqualTo(2);
        assertThat(appInstance.getUrl()).isEqualTo("https://chat.example.com");
        assertThat(appInstance.getUserAuthMode()).isEqualTo(AppUserAuthMode.REQUIRED);
        assertThat(appInstance.getRegisteredClientId()).isEqualTo("app-client");
        assertThat(appInstance.getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
        assertThat(appVersionService.getDeployedAppVersions(List.of(appInstanceId))).singleElement()
            .satisfies(appVersion -> {
                assertThat(appVersion.getAppId()).isEqualTo(appId);
                assertThat(appVersion.getProjectVersion()).isEqualTo(2);
            });
        assertThat(appInstanceService.fetchAppInstanceBySecretKey(appSecretKey.secretKey())).get()
            .extracting(AppInstance::getId)
            .isEqualTo(appInstanceId);
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, 2)).isEmpty();
    }

    @Test
    void testAnAppThatIsOnRefusesAWiderVersionWithAListAndNothingChanges() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        assertThatThrownBy(() -> changeVersion(projectDeploymentId, widerVersion))
            .isInstanceOfSatisfying(
                ConflictException.class, exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey());
                    assertThat(exception.getMessage()).contains("connection chat");
                });

        AppInstance appInstance = getAppInstance(appId, projectDeploymentId);

        assertThat(appInstance.getId()).isEqualTo(appInstanceId);
        assertThat(appInstance.getProjectVersion()).isEqualTo(1);
        assertThat(appInstance.isEnabled()).isTrue();
    }

    @Test
    void testAnAppThatIsOffDeploysAWiderVersionButCannotBeSwitchedOnWithTheSameList() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appConfirmedNeedsFacade.confirm(appInstanceId, 1, chatChoice(createConnection(Environment.PRODUCTION)));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        changeVersion(projectDeploymentId, widerVersion);

        assertThatThrownBy(() -> appInstanceFacade.enableAppInstance(appInstanceId, true))
            .isInstanceOfSatisfying(
                ConflictException.class, exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey());
                    assertThat(exception.getMessage()).contains("connection chat");
                });
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, widerVersion))
            .extracting(MissingNeedDTO::label)
            .containsExactly("connection chat");
    }

    @Test
    void testSwitchingOffDeployingAWiderVersionAndSwitchingOnWithAppDeployOnlyIsRefused() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        grantAppDeployOnly();

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        changeVersion(projectDeploymentId, widerVersion);

        assertErrorType(
            () -> appInstanceFacade.enableAppInstance(appInstanceId, true), AppErrorType.APP_NEEDS_NOT_CONFIRMED);
        assertThatThrownBy(
            () -> appConfirmedNeedsFacade.confirm(
                appInstanceId, widerVersion, chatChoice(createConnection(Environment.PRODUCTION))))
                    .isInstanceOf(AccessDeniedException.class);

        assertThat(getAppInstance(appId, projectDeploymentId).isEnabled()).isFalse();
    }

    @Test
    void testGoingBackToAConfirmedVersionPassesAndAfterAWithdrawIsRefused() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();
        long connectionId = createConnection(Environment.PRODUCTION);

        appDraftFacade.updateNeeds(appId, chatNeeds("listChannels"));

        int otherVersion = publishProject();

        appConfirmedNeedsFacade.confirm(appInstanceId, otherVersion, chatChoice(connectionId));
        confirmAndSwitchOn(appInstanceId, 1, connectionId);

        changeVersion(projectDeploymentId, otherVersion);
        changeVersion(projectDeploymentId, 1);
        changeVersion(projectDeploymentId, otherVersion);

        String needHash = getRowHash(appInstanceId, "sendMessage");

        appConfirmedNeedsFacade.withdraw(appInstanceId, AppNeedFillings.CONNECTION, CHAT, needHash);

        assertErrorType(() -> changeVersion(projectDeploymentId, 1), AppErrorType.APP_NEEDS_NOT_CONFIRMED);
        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(otherVersion);
    }

    @Test
    void testANarrowerVersionPassesWithAppDeployOnly() {
        long appId = publishStandaloneApp("sendMessage", "deleteMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);

        confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        int narrowerVersion = publishProject();

        grantAppDeployOnly();

        changeVersion(projectDeploymentId, narrowerVersion);

        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(narrowerVersion);
    }

    @Test
    void testAVersionWithoutTheAppThenAWiderVersionWithItIsRefused() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        appFacade.deleteApp(appId);

        int versionWithoutTheApp = publishProject();

        grantAppDeployOnly();

        changeVersion(projectDeploymentId, versionWithoutTheApp);

        AppInstance dormantAppInstance = getAppInstance(appId, projectDeploymentId);

        assertThat(dormantAppInstance.isInVersion()).isFalse();
        assertThat(dormantAppInstance.isEnabled()).isTrue();

        grantEverything();

        projectFacade.restoreProjectVersion(projectId, 1);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        grantAppDeployOnly();

        assertErrorType(() -> changeVersion(projectDeploymentId, widerVersion), AppErrorType.APP_NEEDS_NOT_CONFIRMED);
        assertThat(getAppInstance(appId, projectDeploymentId).getId()).isEqualTo(appInstanceId);
    }

    @Test
    void testADormantRowIsDeletedWithAppManageOnlyAndNotWhileTheVersionHasTheApp() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        assertErrorType(() -> appInstanceFacade.deleteAppInstance(appInstanceId), AppErrorType.APP_VERSION_IN_USE);

        appFacade.deleteApp(appId);

        int versionWithoutTheApp = publishProject();

        changeVersion(projectDeploymentId, versionWithoutTheApp);

        grantAppDeployOnly();

        assertThatThrownBy(() -> appInstanceFacade.deleteAppInstance(appInstanceId))
            .isInstanceOf(AccessDeniedException.class);

        grantEverything();

        appInstanceFacade.deleteAppInstance(appInstanceId);

        assertThat(appInstanceService.fetchAppInstance(appInstanceId)).isEmpty();
        assertThat(appService.fetchApp(appId)).isPresent();
    }

    @Test
    void testAVersionWithoutTheAppRefusesTheKeyAndAVersionWithItBringsBackTheSameKeyAndUrl() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        appInstanceFacade.updateAppInstance(appInstanceId, null, "https://chat.example.com");

        appInstanceService.updateVisibility(appInstanceId, ResourceVisibility.PRIVATE);

        AppSecretKeyDTO appSecretKey = rotateKey(appInstanceId);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        assertThat(isKeyAllowed(appSecretKey.secretKey())).isTrue();

        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        appFacade.deleteApp(appId);

        int versionWithoutTheApp = publishProject();

        changeVersion(projectDeploymentId, versionWithoutTheApp);

        assertThat(isKeyAllowed(appSecretKey.secretKey())).isFalse();

        changeVersion(projectDeploymentId, 1);

        assertThat(isKeyAllowed(appSecretKey.secretKey())).isTrue();

        AppInstance appInstance = getAppInstance(appId, projectDeploymentId);

        assertThat(appInstance.getUrl()).isEqualTo("https://chat.example.com");
        assertThat(appInstance.getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
    }

    @Test
    void testAppDeployIsNeededWhenTheOldOrTheNewVersionHasApps() {
        int versionWithoutApps = publishProject();
        long projectDeploymentId = deploy(versionWithoutApps, Environment.PRODUCTION);

        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        int versionWithTheApp = publishProject();

        when(permissionService.hasResourceScopeInEnvironment(eq(projectId), anyString(), eq("APP_DEPLOY"),
            eq(Environment.PRODUCTION))).thenReturn(false);

        deploy(versionWithoutApps, Environment.PRODUCTION);

        assertThatThrownBy(() -> changeVersion(projectDeploymentId, versionWithTheApp))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> deploy(versionWithTheApp, Environment.PRODUCTION))
            .isInstanceOf(AccessDeniedException.class);

        grantEverything();

        long otherProjectDeploymentId = deploy(versionWithTheApp, Environment.PRODUCTION);

        when(permissionService.hasResourceScopeInEnvironment(eq(projectId), anyString(), eq("APP_DEPLOY"),
            eq(Environment.PRODUCTION))).thenReturn(false);

        assertThatThrownBy(() -> changeVersion(otherProjectDeploymentId, versionWithoutApps))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testDeletingADeploymentOrTheProjectIsRefusedWhileAnAppIsOn() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        assertErrorType(
            () -> projectDeploymentFacade.deleteProjectDeployment(projectDeploymentId), AppErrorType.APP_SWITCHED_ON);
        assertErrorType(() -> projectFacade.deleteProject(projectId), AppErrorType.APP_SWITCHED_ON);

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        projectDeploymentFacade.deleteProjectDeployment(projectDeploymentId);

        assertThat(appInstanceService.fetchAppInstance(appInstanceId)).isEmpty();

        projectFacade.deleteProject(projectId);

        assertThat(appService.fetchApp(appId)).isEmpty();
    }

    @Test
    void testAProjectWithOnlyAnAppIsPublishedDeployedAndMovedToTheNextVersion() {
        deleteWorkflows();

        assertThat(isPublishable()).isFalse();

        long appId = createStandaloneApp("Chat");

        assertThat(isPublishable()).isFalse();

        int versionWithoutContent = publishProject();

        assertThatThrownBy(
            () -> projectDeploymentFacade.deployProject(
                projectId, versionWithoutContent, Environment.PRODUCTION, null, null, null))
                    .isInstanceOfSatisfying(
                        ConfigurationException.class,
                        exception -> assertThat(exception.getErrorKey())
                            .isEqualTo(ProjectDeploymentErrorType.PROJECT_VERSION_WITHOUT_WORKFLOWS.getErrorKey()));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        assertThat(isPublishable()).isTrue();

        int version = publishProject();

        long projectDeploymentId = projectDeploymentFacade.deployProject(
            projectId, version, Environment.PRODUCTION, null, null, null)
            .projectDeploymentId();

        changeVersion(projectDeploymentId, publishProject());

        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(version + 1);
        assertThatThrownBy(() -> changeVersion(projectDeploymentId, versionWithoutContent))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testADeploymentWhoseVersionLeavesOutAnAppThatWasOnIsDeleted() {
        long projectDeploymentId = deployAVersionWithoutTheAppThatIsOn();

        projectDeploymentFacade.deleteProjectDeployment(projectDeploymentId);

        assertThat(appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId)).isEmpty();
    }

    @Test
    void testAProjectWhoseDeployedVersionLeavesOutAnAppThatWasOnIsDeleted() {
        long projectDeploymentId = deployAVersionWithoutTheAppThatIsOn();

        projectFacade.deleteProject(projectId);

        assertThat(appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId)).isEmpty();
        assertThat(appInstanceService.getProjectAppInstances(projectId)).isEmpty();
    }

    @Test
    void testAppDeployIsNotNeededWhenTheVersionStaysTheSame() {
        publishStandaloneApp("sendMessage");

        long projectDeploymentId = deploy(1, Environment.PRODUCTION);

        when(permissionService.hasResourceScopeInEnvironment(eq(projectId), anyString(), eq("APP_DEPLOY"),
            eq(Environment.PRODUCTION))).thenReturn(false);

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        projectDeploymentFacade.updateProjectDeployment(projectDeploymentDTO);

        assertThatThrownBy(() -> deploy(1, Environment.PRODUCTION)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testTwoDeploymentsOfOneProjectInOneEnvironmentHaveIndependentApps() {
        long appId = publishStandaloneApp("sendMessage");
        long firstProjectDeploymentId = deploy(1, Environment.PRODUCTION);
        long secondProjectDeploymentId = deploy(1, Environment.PRODUCTION);

        long firstAppInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, firstProjectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        AppInstance secondAppInstance = getAppInstance(appId, secondProjectDeploymentId);

        assertThat(secondAppInstance.getId()).isNotEqualTo(firstAppInstanceId);
        assertThat(secondAppInstance.isEnabled()).isFalse();
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(secondAppInstance.getId(), 1))
            .extracting(MissingNeedDTO::label)
            .containsExactly("connection chat");
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(firstAppInstanceId, 1)).isEmpty();
    }

    @Test
    void testANewRowInDevelopmentStartsWithThePreviewsChoicesAndElsewhereWithNone() {
        long appId = createAcceptedStandaloneApp("Chat");

        appPreviewFacade.setChoices(appId, chatChoice(createConnection(Environment.DEVELOPMENT)), null);

        int projectVersion = publishProject();

        long developmentProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);
        long stagingProjectDeploymentId = deploy(projectVersion, Environment.STAGING);

        long developmentAppInstanceId = getAppInstance(appId, developmentProjectDeploymentId).getId();
        long stagingAppInstanceId = getAppInstance(appId, stagingProjectDeploymentId).getId();

        assertThat(appConfirmedNeedsFacade.getMissingNeeds(developmentAppInstanceId, projectVersion)).isEmpty();
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(stagingAppInstanceId, projectVersion))
            .extracting(MissingNeedDTO::label)
            .containsExactly("connection chat");
    }

    @Test
    void testAnAppThatIsOnWhileItsDeploymentIsOffCannotBeUsed() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        AppSecretKeyDTO appSecretKey = rotateKey(appInstanceId);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        assertThat(isKeyAllowed(appSecretKey.secretKey())).isTrue();

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, false);

        assertThat(isKeyAllowed(appSecretKey.secretKey())).isFalse();
    }

    @Test
    void testDeployedAppsAreListedWithTheAppAndThePreviewIsNot() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);

        List<AppInstanceDTO> appInstances = appFacade.getApp(appId)
            .instances();

        assertThat(appInstances).extracting(AppInstanceDTO::projectDeploymentId)
            .containsExactly(projectDeploymentId);
    }

    @Test
    void testANarrowedVersionWhoseFittingConnectionsDisagreeIsRefusedUntilItIsConfirmed() {
        long appId = publishStandaloneApp("sendMessage", "listChannels");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long firstConnectionId = createConnection(Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, firstConnectionId);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "listChannels", "deleteMessage"));

        int widerVersion = publishProject();
        long secondConnectionId = createConnection(Environment.PRODUCTION);

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(secondConnectionId));

        changeVersion(projectDeploymentId, widerVersion);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        int narrowedVersion = publishProject();

        assertThatThrownBy(() -> changeVersion(projectDeploymentId, narrowedVersion))
            .isInstanceOfSatisfying(
                ConflictException.class, exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey());
                    assertThat(exception.getMessage()).contains("connection chat");
                });
        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(widerVersion);

        appConfirmedNeedsFacade.confirm(appInstanceId, narrowedVersion, chatChoice(secondConnectionId));

        changeVersion(projectDeploymentId, narrowedVersion);
        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        assertThat(
            appReachResolver.getReach(getAppInstance(appId, projectDeploymentId))
                .findConnection(CHAT))
                    .map(ConnectionReach::connectionId)
                    .contains(secondConnectionId);
    }

    @Test
    void testANarrowedVersionWhoseFittingTablesDisagreeIsRefusedUntilItIsConfirmed() {
        long appId = createByteChefApp("Tables");

        int firstVersion = publishItemsVersion(appId, AppDataTableOperation.READ, AppDataTableOperation.CREATE);
        long projectDeploymentId = deploy(firstVersion, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        stubDataTable(71L, workspaceId, ColumnType.STRING);
        stubDataTable(72L, workspaceId, ColumnType.STRING);

        appConfirmedNeedsFacade.confirm(appInstanceId, firstVersion, itemsChoice(71L));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        int widerVersion = publishItemsVersion(
            appId, AppDataTableOperation.READ, AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE);

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, itemsChoice(72L));

        changeVersion(projectDeploymentId, widerVersion);

        int narrowedVersion = publishItemsVersion(appId, AppDataTableOperation.READ);

        assertThatThrownBy(() -> changeVersion(projectDeploymentId, narrowedVersion))
            .isInstanceOfSatisfying(
                ConflictException.class, exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey());
                    assertThat(exception.getMessage()).contains("table items");
                });
        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(widerVersion);

        appConfirmedNeedsFacade.confirm(appInstanceId, narrowedVersion, itemsChoice(72L));

        changeVersion(projectDeploymentId, narrowedVersion);
        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        assertThat(
            appReachResolver.getReach(getAppInstance(appId, projectDeploymentId))
                .findTable(ITEMS))
                    .map(TableReach::dataTableId)
                    .contains(72L);
    }

    @Test
    void testAVersionThatDropsTheOwnerColumnIsRefusedWithAppDeployOnly() {
        long appId = createByteChefApp("Requests");

        int ownedVersion = publishRequestsVersion(appId, "requester");
        long projectDeploymentId = deploy(ownedVersion, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        when(dataTableService.fetchDataTableInfo(eq(81L), anyLong()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        81L, "Items", workspaceId, null,
                        List.of(
                            new ColumnSpec("name", ColumnType.STRING, null),
                            new ColumnSpec("requester", ColumnType.STRING, null)),
                        Instant.now())));

        appConfirmedNeedsFacade.confirm(appInstanceId, ownedVersion, itemsChoice(81L));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        int unownedVersion = publishRequestsVersion(appId, null);

        grantAppDeployOnly();

        assertThatThrownBy(() -> changeVersion(projectDeploymentId, unownedVersion))
            .isInstanceOfSatisfying(
                ConflictException.class, exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey());
                    assertThat(exception.getMessage()).contains("table items");
                });
        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(ownedVersion);
    }

    @Test
    void testANarrowedVersionWhoseFittingConnectionsAgreeIsDeployedOnAnExactRow() {
        long appId = publishStandaloneApp("sendMessage", "listChannels");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long connectionId = createConnection(Environment.PRODUCTION);
        long appInstanceId = confirmAndSwitchOn(getAppInstance(appId, projectDeploymentId).getId(), 1, connectionId);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "listChannels", "deleteMessage"));

        int widerVersion = publishProject();

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(connectionId));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        int narrowedVersion = publishProject();

        assertThat(findExactRow(appInstanceId, chatNeeds("sendMessage"))).isEmpty();

        grantAppDeployOnly();

        changeVersion(projectDeploymentId, narrowedVersion);

        assertThat(findExactRow(appInstanceId, chatNeeds("sendMessage")))
            .map(ConfirmedNeedDTO::fillingId)
            .contains(connectionId);
    }

    @Test
    void testSwitchingOnANarrowedVersionWritesAnExactRowOnlyWhenItsFittingConnectionsAgree() {
        long appId = publishStandaloneApp("sendMessage", "listChannels");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);
        long appInstanceId = getAppInstance(appId, projectDeploymentId).getId();
        long firstConnectionId = createConnection(Environment.PRODUCTION);

        appConfirmedNeedsFacade.confirm(appInstanceId, 1, chatChoice(firstConnectionId));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "listChannels", "deleteMessage"));

        int widerVersion = publishProject();
        long secondConnectionId = createConnection(Environment.PRODUCTION);

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(secondConnectionId));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        int narrowedVersion = publishProject();

        changeVersion(projectDeploymentId, narrowedVersion);

        assertErrorType(
            () -> appInstanceFacade.enableAppInstance(appInstanceId, true), AppErrorType.APP_NEEDS_NOT_CONFIRMED);

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(firstConnectionId));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        assertThat(findExactRow(appInstanceId, chatNeeds("sendMessage")))
            .map(ConfirmedNeedDTO::fillingId)
            .contains(firstConnectionId);
    }

    @Test
    void testADeploymentOfAProjectThatHasOnlyAppsIsListed() {
        deleteWorkflows();
        publishStandaloneApp("sendMessage");
        createProject("Not deployed");

        long projectDeploymentId = deploy(1, Environment.PRODUCTION);

        assertThat(projectFacade.getWorkspaceProjects(false, null, false, true, null, null, workspaceId))
            .extracting(ProjectDTO::id)
            .containsExactly(projectId);
        assertThat(
            projectDeploymentFacade.getWorkspaceProjectDeployments(
                workspaceId, (long) Environment.PRODUCTION.ordinal(), projectId, null, true))
                    .extracting(ProjectDeploymentDTO::id)
                    .containsExactly(projectDeploymentId);
    }

    @Test
    void testADeploymentOfAProjectWithAnAppAndOnlyApiEndpointsIsListed() {
        deleteWorkflows();

        long otherProjectId = createProject("Only endpoints");

        addApiEndpointWorkflow(projectId);
        addApiEndpointWorkflow(otherProjectId);

        long appId = publishStandaloneApp("sendMessage");

        projectFacade.publishProject(otherProjectId, null, false);

        deploy(1, Environment.PRODUCTION);
        projectDeploymentFacade.deployProject(otherProjectId, 1, Environment.PRODUCTION, "Only endpoints", null);

        appFacade.deleteApp(appId);

        assertThat(projectFacade.getWorkspaceProjects(false, null, false, true, null, null, workspaceId))
            .extracting(ProjectDTO::id)
            .containsExactly(projectId);
        assertThat(projectService.getProjects(false, null, true, null, null, null))
            .extracting(Project::getId)
            .contains(projectId)
            .doesNotContain(otherProjectId);
    }

    @Test
    void testProjectsWithAppsAreFoundPerWorkspace() {
        createAcceptedStandaloneApp("Portal");

        long firstProjectId = projectId;
        long firstWorkspaceId = workspaceId;

        workspaceId = createWorkspace();
        projectId = createProject("Support");

        createAcceptedStandaloneApp("Desk");

        assertThat(appService.getProjectIds(firstWorkspaceId)).containsExactly(firstProjectId);
        assertThat(appService.getProjectIds(workspaceId)).containsExactly(projectId);
        assertThat(appService.getProjectIds(null)).containsExactlyInAnyOrder(firstProjectId, projectId);
    }

    private void addApiEndpointWorkflow(long workflowProjectId) {
        projectWorkflowFacade.addWorkflow(workflowProjectId, API_ENDPOINT_DEFINITION);
    }

    private void deleteWorkflows() {
        jdbcTemplate.update("DELETE FROM project_workflow WHERE project_id = ?", projectId);
    }

    private boolean isPublishable() {
        List<ProjectDTO> projects = projectFacade.getWorkspaceProjects(
            null, null, true, null, null, null, workspaceId);

        boolean listedAsPublishable = projects.stream()
            .filter(project -> project.id() == projectId)
            .anyMatch(ProjectDTO::publishable);

        ProjectDTO project = projectFacade.getProject(projectId);

        assertThat(project.publishable()).isEqualTo(listedAsPublishable);

        return listedAsPublishable;
    }

    private long deployAVersionWithoutTheAppThatIsOn() {
        long appId = publishStandaloneApp("sendMessage");
        long projectDeploymentId = deploy(1, Environment.PRODUCTION);

        confirmAndSwitchOn(
            getAppInstance(appId, projectDeploymentId).getId(), 1, createConnection(Environment.PRODUCTION));

        appFacade.deleteApp(appId);

        changeVersion(projectDeploymentId, publishProject());

        return projectDeploymentId;
    }

    private Optional<ConfirmedNeedDTO> findExactRow(long appInstanceId, AppNeeds needs) {
        ConnectionNeed connectionNeed = needs.connections()
            .get(CHAT);

        return appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()
            .stream()
            .filter(confirmedNeed -> Objects.equals(
                confirmedNeed.need()
                    .get("actionNames"),
                connectionNeed.actionNames()))
            .findFirst();
    }

    private int publishItemsVersion(long appId, AppDataTableOperation... operations) {
        appDraftFacade.updateNeeds(appId, itemsNeeds(operations), NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        return publishProject();
    }

    private int publishRequestsVersion(long appId, @Nullable String ownerColumn) {
        TableNeed tableNeed = new TableNeed(
            ITEMS, Map.of("name", ColumnType.STRING, "requester", ColumnType.STRING),
            Set.of(AppDataTableOperation.READ), ownerColumn, List.of(), Map.of());

        appDraftFacade.updateNeeds(
            appId, new AppNeeds(Map.of(), Map.of(ITEMS, tableNeed), Map.of(), Map.of()),
            NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        return publishProject();
    }

    private String getRowHash(long appInstanceId, String actionName) {
        return appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()
            .stream()
            .filter(confirmedNeed -> String.valueOf(confirmedNeed.need()
                .get("actionNames"))
                .contains(actionName))
            .findFirst()
            .orElseThrow()
            .needHash();
    }

    private boolean isKeyAllowed(String secretKey) {
        return appInstanceService.fetchAppInstanceBySecretKey(secretKey)
            .map(appInstance -> {
                App app = appService.getApp(appInstance.getAppId());

                return AppKeyAccess.isAllowed(app.getStatus(), appInstance);
            })
            .orElse(false);
    }

    private AppSecretKeyDTO rotateKey(long appInstanceId) {
        return appInstanceFacade.rotateSecretKey(appInstanceId);
    }
}
