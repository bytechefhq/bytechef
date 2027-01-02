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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppProjectDeploymentPromotionExtensionIntTest extends AbstractAppDeploymentIntTest {

    private static final String CREATED_DISABLED_WARNING =
        "The promoted deployment is created disabled; enable it after reviewing its connections.";

    @MockitoSpyBean
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @MockitoSpyBean
    private AppInstanceClients appInstanceClients;

    @MockitoSpyBean
    private AppProjectAccess appProjectAccess;

    @MockitoSpyBean
    private ProjectOwnershipService projectOwnershipService;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppReachResolver appReachResolver;

    @Autowired
    private EnvironmentPromotionContributor projectDeploymentPromotionContributor;

    @Autowired
    private ResourceGrantService resourceGrantService;

    @Autowired
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    @Test
    void testANewTargetGetsTheAppSwitchedOffWithoutKeyUrlSignInSharingOrConfirmations() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);
        long sourceAppInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), 1, createConnection(Environment.DEVELOPMENT));

        appInstanceFacade.updateAppInstance(sourceAppInstanceId, null, "https://chat.example.com");
        appInstanceService.updateUserAuth(sourceAppInstanceId, AppUserAuthMode.REQUIRED, "source-client");

        when(resourceGrantService.getGrantedUserIds("AppInstance", sourceAppInstanceId)).thenReturn(List.of(7L));

        appInstanceFacade.rotateSecretKey(sourceAppInstanceId);
        appInstanceService.updateVisibility(sourceAppInstanceId, ResourceVisibility.ORGANIZATION);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.changes())
            .filteredOn(AppProjectDeploymentPromotionExtensionIntTest::isApp)
            .extracting(
                PromotionChange::kind, PromotionChange::key, PromotionChange::parentName, PromotionChange::name,
                PromotionChange::destructive)
            .containsExactly(tuple(PromotionChange.Kind.CREATE, getUuid(appId), "Billing", "Chat", false));
        assertThat(preview.warnings())
            .anySatisfy(warning -> assertThat(warning).contains("Chat", "connection chat"));

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, preview.destructiveChangesHash());

        AppInstance targetAppInstance = getAppInstance(appId, targetProjectDeploymentId);
        AppInstance freshlyDeployedAppInstance = getAppInstance(appId, deploy(1, Environment.STAGING));

        assertThat(targetAppInstance.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(targetAppInstance.isEnabled()).isFalse();
        assertThat(targetAppInstance.getSecretKeyHash()).isNull();
        assertThat(targetAppInstance.getUrl()).isNull();
        assertThat(targetAppInstance.getRegisteredClientId()).isNull();
        assertThat(targetAppInstance.getUserAuthMode()).isEqualTo(freshlyDeployedAppInstance.getUserAuthMode());
        assertThat(targetAppInstance.getVisibility()).isEqualTo(ResourceVisibility.WORKSPACE);
        assertThat(getConfirmedNeeds(targetAppInstance.getId())).isEmpty();

        verify(resourceGrantService, never()).grant(anyString(), anyLong(), anyLong());

        assertThat(getAppInstance(appId, sourceProjectDeploymentId).isEnabled()).isTrue();
    }

    @Test
    void testAnExistingTargetWithTheAppOnRefusesANewNeedAndPassesOnceItIsConfirmedThere() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);
        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, null);
        long stagingConnectionId = createConnection(Environment.STAGING);
        long targetAppInstanceId = confirmAndSwitchOn(
            getAppInstance(appId, targetProjectDeploymentId).getId(), 1, stagingConnectionId);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        changeVersion(sourceProjectDeploymentId, widerVersion);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.changes())
            .filteredOn(AppProjectDeploymentPromotionExtensionIntTest::isApp)
            .singleElement()
            .satisfies(change -> {
                assertThat(change.kind()).isEqualTo(PromotionChange.Kind.UPDATE);
                assertThat(change.detail()).contains("connection chat");
            });
        assertThat(preview.warnings())
            .anySatisfy(warning -> assertThat(warning).contains("Chat", "connection chat"));

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, preview.destructiveChangesHash()))
            .isInstanceOfSatisfying(
                ConflictException.class, exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey());
                    assertThat(exception.getMessage()).contains("switched on in Staging",
                        "app 'Chat': connection chat");
                });

        assertThat(getAppInstance(appId, targetProjectDeploymentId).getProjectVersion()).isEqualTo(1);

        appConfirmedNeedsFacade.confirm(targetAppInstanceId, widerVersion, chatChoice(stagingConnectionId));

        promote(sourceProjectDeploymentId, null);

        AppInstance targetAppInstance = getAppInstance(appId, targetProjectDeploymentId);

        assertThat(targetAppInstance.getProjectVersion()).isEqualTo(widerVersion);
        assertThat(targetAppInstance.isEnabled()).isTrue();
    }

    @Test
    void testTablesAreSuggestedByNameOtherProjectsByTheirCounterpartAndNothingIsConfirmedByItself() {
        long otherProjectId = createProject("Other");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(otherProjectId, "Approve", CLOSED_SCHEMA);

        projectFacade.publishProject(otherProjectId, null, false);

        long otherSourceProjectDeploymentId = deployApprovals(otherProjectId);

        promote(otherSourceProjectDeploymentId, null);

        doReturn(
            Optional.of(
                new CallableWorkflow("workflow-id", "trigger_1", "Approve", null, CLOSED_SCHEMA, null, Map.of())))
                    .when(appCallableWorkflowResolver)
                    .resolve(anyLong(), any(Environment.class), anyLong(), any(String.class));

        long sourceDataTableId = 7001L;
        long stagingDataTableId = 7002L;

        stubDataTable(sourceDataTableId, workspaceId, ColumnType.STRING);

        when(dataTableService.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(List.of(itemsDataTableInfo(stagingDataTableId)));

        long appId = createByteChefApp("Tables");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "approve",
                    new WorkflowNeed(getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString(), null, null)),
                itemsNeeds().tables(), Map.of(), Map.of()),
            NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        int projectVersion = publishProject();

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion,
            new AppNeedChoices(
                Map.of(ITEMS, sourceDataTableId), Map.of(), Map.of("approve", otherSourceProjectDeploymentId),
                Map.of()));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.warnings())
            .anySatisfy(warning -> assertThat(warning).contains(
                "Tables", "table items (suggested table \"Items\")",
                "workflow approve (suggested deployment \"Approvals\")"));

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, preview.destructiveChangesHash());

        AppInstance targetAppInstance = getAppInstance(appId, targetProjectDeploymentId);

        assertThat(getConfirmedNeeds(targetAppInstance.getId())).isEmpty();
    }

    @Test
    void testTheTableOfAStandaloneAppIsSuggestedByNameOrReportedMissingAndNeverConfirmedByItself() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        long sourceDataTableId = 7001L;

        stubDataTable(sourceDataTableId, workspaceId, ColumnType.STRING);

        AppNeeds chatNeeds = chatNeeds("sendMessage");
        AppNeeds itemsNeeds = itemsNeeds();
        AppNeeds workflowNeeds = workflowNeeds(projectWorkflow);

        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(workflowNeeds.workflows(), itemsNeeds.tables(), chatNeeds.connections(), Map.of()));

        int projectVersion = publishProject();

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion,
            new AppNeedChoices(
                Map.of(ITEMS, sourceDataTableId), Map.of(CHAT, createConnection(Environment.DEVELOPMENT)), Map.of(),
                Map.of()));

        assertThat(preview(sourceProjectDeploymentId).warnings())
            .anySatisfy(warning -> assertThat(warning)
                .contains("Portal", "table items (no table \"Items\" with its columns in Staging)")
                .doesNotContain("suggested table"));

        when(dataTableService.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(List.of(itemsDataTableInfo(7002L)));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.warnings())
            .anySatisfy(warning -> assertThat(warning).contains(
                "Portal", "table items (suggested table \"Items\")"));

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, preview.destructiveChangesHash());

        AppInstance targetAppInstance = getAppInstance(appId, targetProjectDeploymentId);

        assertThat(getConfirmedNeeds(targetAppInstance.getId()))
            .extracting(ConfirmedNeedDTO::kind)
            .doesNotContain(AppNeedFillings.TABLE);
    }

    @ParameterizedTest
    @EnumSource(AppKind.class)
    void testAColumnThatBecomesAFileColumnIsConfirmedAgainBeforeItIsPromoted(AppKind appKind) {
        long appId = appKind == AppKind.BYTECHEF ? createByteChefApp("Portal") : createStandaloneApp("Portal");

        int projectVersion = publishTableNeeds(appId, photoNeeds(ColumnType.STRING));

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);
        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, null);

        AppInstance targetAppInstance = getAppInstance(appId, targetProjectDeploymentId);

        long targetAppInstanceId = targetAppInstance.getId();

        stubTable(7001L, "Items", new ColumnSpec("photo", ColumnType.STRING));

        appConfirmedNeedsFacade.confirm(targetAppInstanceId, projectVersion, itemsChoice(7001L));
        appInstanceFacade.enableAppInstance(targetAppInstanceId, true);

        int fileVersion = publishTableNeeds(appId, photoNeeds(ColumnType.FILE));

        AppVersion fileAppVersion = getAppVersion(appId, fileVersion);

        assertThat(fileAppVersion.getNeeds()
            .tables()).isEqualTo(photoNeeds(ColumnType.FILE));

        changeVersion(sourceProjectDeploymentId, fileVersion);

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, null))
            .isInstanceOfSatisfying(
                ConflictException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey()));

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(targetAppInstanceId, fileVersion, itemsChoice(7001L)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);

        stubTable(7002L, "Items", new ColumnSpec("photo", ColumnType.FILE));

        PromotionChange appChange = getAppChange(preview(sourceProjectDeploymentId));

        assertThat(appChange.detail()).contains(
            appKind == AppKind.BYTECHEF
                ? "everyone who can see a row can also open its file" : "whoever the app lets in can open these files");

        appConfirmedNeedsFacade.confirm(targetAppInstanceId, fileVersion, itemsChoice(7002L));

        promote(sourceProjectDeploymentId, null);

        AppInstance promotedAppInstance = getAppInstance(appId, targetProjectDeploymentId);

        assertThat(promotedAppInstance.getProjectVersion()).isEqualTo(fileVersion);
        assertThat(promotedAppInstance.isEnabled()).isTrue();
    }

    @Test
    void testWithoutAppDeployInTheTargetAVersionWithAppsIsRefused() {
        publishStandaloneApp("sendMessage");

        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);

        when(
            permissionService.hasResourceScopeInEnvironment(
                any(), anyString(), eq("APP_DEPLOY"), eq(Environment.STAGING)))
                    .thenReturn(false);

        assertThat(preview(sourceProjectDeploymentId).warnings())
            .anySatisfy(warning -> assertThat(warning).contains("APP_DEPLOY"));

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, null))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(projectDeploymentService.getProjectDeployments(projectId))
            .extracting(ProjectDeployment::getEnvironment)
            .containsExactly(Environment.DEVELOPMENT);
    }

    @Test
    void testATargetWhoseAppChangedSinceThePreviewIsRefused() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);
        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, null);
        long targetAppInstanceId = getAppInstance(appId, targetProjectDeploymentId).getId();

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        confirmAndSwitchOn(targetAppInstanceId, 1, createConnection(Environment.STAGING));

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, preview.destructiveChangesHash()))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey()));

        EnvironmentPromotionPreview currentPreview = preview(sourceProjectDeploymentId);

        assertThat(currentPreview.destructiveChangesHash()).isNotEqualTo(preview.destructiveChangesHash());

        promote(sourceProjectDeploymentId, currentPreview.destructiveChangesHash());
    }

    @Test
    void testAProjectWithoutAppsGetsTheSamePreviewAndHashAsBefore() {
        long sourceProjectDeploymentId = deploy(publishProject(), Environment.DEVELOPMENT);

        EnvironmentPromotionPreview freshTargetPreview = preview(sourceProjectDeploymentId);

        assertThat(freshTargetPreview.changes())
            .extracting(PromotionChange::assetType)
            .containsOnly("DEPLOYMENT_WORKFLOW");
        assertThat(freshTargetPreview.warnings()).containsExactly(CREATED_DISABLED_WARNING);
        assertThat(freshTargetPreview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(freshTargetPreview.changes()));

        promote(sourceProjectDeploymentId, freshTargetPreview.destructiveChangesHash());

        EnvironmentPromotionPreview existingTargetPreview = preview(sourceProjectDeploymentId);

        assertThat(existingTargetPreview.changes()).isEmpty();
        assertThat(existingTargetPreview.warnings()).isEmpty();
        assertThat(existingTargetPreview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(List.of()));
    }

    @Test
    void testAFeatureOwnedProjectWithAppsIsPromotedTheWayItIsDeployed() {
        publishStandaloneApp("sendMessage");

        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);

        doReturn(Set.of(projectId))
            .when(projectOwnershipService)
            .getOwnedProjectIds(List.of(projectId), EnumSet.allOf(ProjectOwner.class));
        when(
            permissionService.hasResourceScopeInEnvironment(
                any(), anyString(), eq("APP_DEPLOY"), any(Environment.class)))
                    .thenReturn(false);

        deploy(1, Environment.PRODUCTION);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.changes()).noneMatch(AppProjectDeploymentPromotionExtensionIntTest::isApp);
        assertThat(preview.warnings()).noneMatch(warning -> warning.contains("APP_DEPLOY"));

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, preview.destructiveChangesHash());

        ProjectDeployment targetProjectDeployment = projectDeploymentService.getProjectDeployment(
            targetProjectDeploymentId);

        assertThat(targetProjectDeployment.getEnvironment()).isEqualTo(Environment.STAGING);
    }

    @Test
    void testATargetThatAlreadyUsesANeedShowsItAsFilled() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);
        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, null);

        confirmAndSwitchOn(
            getAppInstance(appId, targetProjectDeploymentId).getId(), 1, createConnection(Environment.STAGING));

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        int nextVersion = publishProject();

        changeVersion(sourceProjectDeploymentId, nextVersion);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(getAppChange(preview).detail()).isEqualTo("Filled in Staging: connection chat");
        assertThat(preview.warnings()).noneMatch(warning -> warning.contains("Chat"));
    }

    @Test
    void testANeedConfirmedInTheTargetButUnusedByItsLiveVersionIsShownAsNewlyUsed() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);
        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, null);
        long targetAppInstanceId = getAppInstance(appId, targetProjectDeploymentId).getId();

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        int widerVersion = publishProject();

        appConfirmedNeedsFacade.confirm(
            targetAppInstanceId, widerVersion, chatChoice(createConnection(Environment.STAGING)));

        changeVersion(sourceProjectDeploymentId, widerVersion);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(getAppChange(preview).detail()).isEqualTo(
            "Newly uses in Staging without anyone being asked, as it is already confirmed there: connection chat");
        assertThat(preview.warnings()).noneMatch(warning -> warning.contains("Chat"));
    }

    @Test
    void testAnAppTheNewVersionDropsFromTheTargetIsListed() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);

        promote(sourceProjectDeploymentId, null);

        appFacade.deleteApp(appId);

        int versionWithoutApps = publishProject();

        changeVersion(sourceProjectDeploymentId, versionWithoutApps);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.changes())
            .filteredOn(AppProjectDeploymentPromotionExtensionIntTest::isApp)
            .extracting(
                PromotionChange::kind, PromotionChange::key, PromotionChange::parentName, PromotionChange::name,
                PromotionChange::detail)
            .containsExactly(
                tuple(PromotionChange.Kind.UPDATE, getUuid(appId), "Billing", "Chat", "No longer in this version"));
        assertThat(preview.destructiveChangesHash())
            .isNotEqualTo(PromotionChangeHashes.destructiveChangesHash(preview.changes()));

        promote(sourceProjectDeploymentId, preview.destructiveChangesHash());

        EnvironmentPromotionPreview promotedPreview = preview(sourceProjectDeploymentId);

        assertThat(promotedPreview.changes()).noneMatch(AppProjectDeploymentPromotionExtensionIntTest::isApp);
    }

    @Test
    void testWithoutAppDeployAVersionThatDropsTheLastAppIsWarnedAboutAndRefused() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);

        promote(sourceProjectDeploymentId, null);

        appFacade.deleteApp(appId);

        int versionWithoutApps = publishProject();

        changeVersion(sourceProjectDeploymentId, versionWithoutApps);

        when(
            permissionService.hasResourceScopeInEnvironment(
                any(), anyString(), eq("APP_DEPLOY"), eq(Environment.STAGING)))
                    .thenReturn(false);

        assertThat(preview(sourceProjectDeploymentId).warnings())
            .anySatisfy(warning -> assertThat(warning).contains("APP_DEPLOY"));

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, null))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testATableWhoseColumnsDoNotFitAndADeploymentWithoutCounterpartAreNamed() {
        long otherProjectId = createProject("Other");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(otherProjectId, "Approve", CLOSED_SCHEMA);

        projectFacade.publishProject(otherProjectId, null, false);

        long otherSourceProjectDeploymentId = deployApprovals(otherProjectId);

        doReturn(
            Optional.of(
                new CallableWorkflow("workflow-id", "trigger_1", "Approve", null, CLOSED_SCHEMA, null, Map.of())))
                    .when(appCallableWorkflowResolver)
                    .resolve(anyLong(), any(Environment.class), anyLong(), any(String.class));

        long sourceDataTableId = 7001L;

        stubDataTable(sourceDataTableId, workspaceId, ColumnType.STRING);

        when(dataTableService.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(
                List.of(
                    new DataTableInfo(
                        7002L, "items", null, null, List.of(new ColumnSpec("name", ColumnType.NUMBER, null)),
                        Instant.now())));

        long appId = createByteChefApp("Tables");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "approve",
                    new WorkflowNeed(getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString(), null, null)),
                itemsNeeds().tables(), Map.of(), Map.of()),
            NeedsAcceptance.LEAVE_UNACCEPTED);

        acceptDraft(appId);

        int projectVersion = publishProject();

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion,
            new AppNeedChoices(
                Map.of(ITEMS, sourceDataTableId), Map.of(), Map.of("approve", otherSourceProjectDeploymentId),
                Map.of()));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.warnings())
            .anySatisfy(warning -> assertThat(warning).contains(
                "table items (no table \"Items\" with its columns in Staging)",
                "workflow approve (deployment \"Approvals\" has no counterpart in Staging)"));
    }

    @Test
    void testTheTablesThatOnlyAnAppUsesArePromotedWithItsProject() {
        long sourceDataTableId = 7001L;

        stubDataTable(sourceDataTableId, workspaceId, ColumnType.STRING);

        when(dataTableService.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(List.of());
        when(workspaceDataTableFacade.listTables(workspaceId, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(List.of(itemsDataTableInfo(sourceDataTableId)));
        when(workspaceDataTableFacade.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(List.of());

        long appId = createByteChefAppNeedingItems();
        int projectVersion = publishProject();
        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        assertItemsDependency(sourceProjectDeploymentId, sourceDataTableId, true);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion, itemsChoice(sourceDataTableId));

        assertItemsDependency(sourceProjectDeploymentId, sourceDataTableId, true);

        assertThat(preview(sourceProjectDeploymentId).warnings())
            .anySatisfy(warning -> assertThat(warning).contains(
                "table items (table \"Items\" will be created in Staging by this promotion)"));

        when(workspaceDataTableFacade.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(List.of(itemsDataTableInfo(7002L)));

        assertItemsDependency(sourceProjectDeploymentId, sourceDataTableId, false);

        assertThat(preview(sourceProjectDeploymentId).warnings())
            .anySatisfy(warning -> assertThat(warning).contains(
                "table items (table \"Items\" will be updated in Staging by this promotion)"));
    }

    @Test
    void testATableThatTheSamePromotionCreatesIsNamedAsCreated() {
        long sourceDataTableId = 7001L;

        stubDataTable(sourceDataTableId, workspaceId, ColumnType.STRING);

        when(dataTableService.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(List.of());
        when(workspaceDataTableFacade.listTables(workspaceId, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(List.of(itemsDataTableInfo(sourceDataTableId)));
        when(workspaceDataTableFacade.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(List.of());

        projectWorkflowFacade.addWorkflow(
            projectId,
            JsonUtils.write(
                Map.of(
                    "label", "Reads the table", "triggers", List.of(), "tasks",
                    List.of(
                        Map.of(
                            "name", "dataTable_1", "type", "dataTable/v1/queryRecords", "parameters",
                            Map.of("table", "Items"))))));

        long appId = createByteChefAppNeedingItems();
        int projectVersion = publishProject();
        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion, itemsChoice(sourceDataTableId));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.warnings())
            .anySatisfy(warning -> assertThat(warning).contains(
                "not confirmed in Staging: " +
                    "table items (table \"Items\" will be created in Staging by this promotion)"))
            .noneMatch(warning -> warning.contains("no table"));
    }

    @Test
    void testATableConflictInTheTargetLeavesOutTheNeedLines() {
        long appId = createByteChefApp("Tables");
        long sourceDataTableId = 7001L;
        long stagingDataTableId = 7002L;

        stubDataTable(sourceDataTableId, workspaceId, ColumnType.STRING);
        stubDataTable(stagingDataTableId, workspaceId, ColumnType.STRING);

        TableNeed ownedNeed = new TableNeed(
            "owned", Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.READ), "name", List.of(),
            Map.of());
        TableNeed sharedNeed = new TableNeed(
            "shared", Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.UPDATE), null, List.of("name"),
            Map.of());

        int ownedVersion = publishTableNeeds(appId, Map.of("owned", ownedNeed));
        long sourceProjectDeploymentId = deploy(ownedVersion, Environment.DEVELOPMENT);
        long targetAppInstanceId = getAppInstance(appId, promote(sourceProjectDeploymentId, null)).getId();

        appConfirmedNeedsFacade.confirm(
            targetAppInstanceId, ownedVersion,
            new AppNeedChoices(Map.of("owned", stagingDataTableId), Map.of(), Map.of(), Map.of()));

        int sharedVersion = publishTableNeeds(appId, Map.of("shared", sharedNeed));

        appConfirmedNeedsFacade.confirm(
            targetAppInstanceId, sharedVersion,
            new AppNeedChoices(Map.of("shared", stagingDataTableId), Map.of(), Map.of(), Map.of()));

        changeVersion(
            sourceProjectDeploymentId, publishTableNeeds(appId, Map.of("owned", ownedNeed, "shared", sharedNeed)));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.warnings())
            .anySatisfy(warning -> assertThat(warning).contains("cannot use the tables confirmed for it in Staging"));
        assertThat(getAppChange(preview).detail()).isEmpty();
    }

    @Test
    void testATableIsSuggestedOnlyWhenItsLinksPointToTheTablesOfTheNeed() {
        long sourceDataTableId = 7001L;
        long stagingDataTableId = 7002L;

        stubRequestsLinkedTo(sourceDataTableId, 7010L);
        stubLinkedTable(7010L, "customers", "name");

        when(dataTableService.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(
                List.of(
                    new DataTableInfo(
                        stagingDataTableId, "requests", null, null,
                        List.of(new ColumnSpec("title", ColumnType.STRING), linkColumn("customer", 7020L)),
                        Instant.now())));

        long appId = createByteChefApp("Tables");

        int projectVersion = publishTableNeeds(
            appId, Map.of("requests", linkedRequestsNeed("customers", "name")));

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion,
            new AppNeedChoices(Map.of("requests", sourceDataTableId), Map.of(), Map.of(), Map.of()));

        String suggestion = "table requests (suggested table \"requests\")";
        String noTable = "table requests (no table \"requests\" with its columns in Staging)";

        stubLinkedTable(7020L, "customers", "name");

        assertAppWarning(sourceProjectDeploymentId, suggestion);

        stubLinkedTable(7020L, "suppliers", "name");

        assertAppWarning(sourceProjectDeploymentId, noTable);

        stubLinkedTable(7020L, "customers", "title");

        assertAppWarning(sourceProjectDeploymentId, noTable);
    }

    @Test
    void testATableIsSuggestedForThePromotedNeedAndNotForTheWiderConfirmedOne() {
        long sourceDataTableId = 7001L;

        stubRequestsLinkedTo(sourceDataTableId, 7010L);
        stubLinkedTable(7010L, "customers", "name", "city");
        stubLinkedTable(7020L, "customers", "name");

        when(dataTableService.listTables(workspaceId, Environment.STAGING.ordinal()))
            .thenReturn(
                List.of(
                    new DataTableInfo(
                        7002L, "requests", null, null,
                        List.of(new ColumnSpec("title", ColumnType.STRING), linkColumn("customer", 7020L)),
                        Instant.now())));

        long appId = createByteChefApp("Tables");

        int widerVersion = publishTableNeeds(
            appId, Map.of("requests", linkedRequestsNeed("customers", "name", "city")));

        long sourceProjectDeploymentId = deploy(widerVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), widerVersion,
            new AppNeedChoices(Map.of("requests", sourceDataTableId), Map.of(), Map.of(), Map.of()));

        assertAppWarning(
            sourceProjectDeploymentId, "table requests (no table \"requests\" with its columns in Staging)");

        changeVersion(
            sourceProjectDeploymentId,
            publishTableNeeds(appId, Map.of("requests", linkedRequestsNeed("customers", "name"))));

        assertAppWarning(sourceProjectDeploymentId, "table requests (suggested table \"requests\")");
    }

    @Test
    void testTheIdsOfTheSourceStayInTheSourceAndAMovedLinkStopsThePromotion() {
        long sourceDataTableId = 7001L;
        long stagingDataTableId = 7002L;

        stubRequestsLinkedTo(sourceDataTableId, 7010L);
        stubLinkedTable(7010L, "customers", "name");

        long appId = createByteChefApp("Tables");

        int projectVersion = publishTableNeeds(
            appId, Map.of("requests", linkedRequestsNeed("customers", "name")));

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion,
            new AppNeedChoices(Map.of("requests", sourceDataTableId), Map.of(), Map.of(), Map.of()));

        long targetAppInstanceId = getAppInstance(appId, promote(sourceProjectDeploymentId, null)).getId();

        assertThat(appDataTableService.getConfirmedRows(targetAppInstanceId)).isEmpty();

        stubRequestsLinkedTo(stagingDataTableId, 7020L);
        stubLinkedTable(7020L, "customers", "name");

        appConfirmedNeedsFacade.confirm(
            targetAppInstanceId, projectVersion,
            new AppNeedChoices(Map.of("requests", stagingDataTableId), Map.of(), Map.of(), Map.of()));

        String destructiveChangesHash = preview(sourceProjectDeploymentId).destructiveChangesHash();

        promote(sourceProjectDeploymentId, destructiveChangesHash);

        assertThat(appDataTableService.getConfirmedRows(targetAppInstanceId)).singleElement()
            .extracting(AppDataTable::getLinkedDataTableIds)
            .isEqualTo(Map.of("customer", 7020L));

        appInstanceFacade.enableAppInstance(targetAppInstanceId, true);

        stubRequestsLinkedTo(stagingDataTableId, 7030L);
        stubLinkedTable(7030L, "customers", "name");

        int nextVersion = publishTableNeeds(appId, Map.of("requests", linkedRequestsNeed("customers", "name")));

        changeVersion(sourceProjectDeploymentId, nextVersion);

        assertAppWarning(sourceProjectDeploymentId, "not confirmed in Staging: table requests");
        assertErrorType(
            () -> promote(sourceProjectDeploymentId, null), AppErrorType.APP_NEEDS_NOT_CONFIRMED);

        appConfirmedNeedsFacade.confirm(
            targetAppInstanceId, nextVersion,
            new AppNeedChoices(Map.of("requests", stagingDataTableId), Map.of(), Map.of(), Map.of()));

        assertThat(preview(sourceProjectDeploymentId).destructiveChangesHash()).isNotEqualTo(destructiveChangesHash);

        promote(sourceProjectDeploymentId, null);

        assertThat(appDataTableService.getConfirmedRows(targetAppInstanceId)).singleElement()
            .extracting(AppDataTable::getLinkedDataTableIds)
            .isEqualTo(Map.of("customer", 7030L));
    }

    @Test
    void testTheChangeSaysWhatTheLinksOfAMissingAGainedAndAFilledTableOpen() {
        long stagingDataTableId = 7002L;
        String nameAndCity = "table requests (column customer also shows name, city of its entry in \"customers\")";

        stubRequestsLinkedTo(stagingDataTableId, 7020L);
        stubLinkedTable(7020L, "customers", "name", "city");

        long appId = createByteChefApp("Tables");

        int nameVersion = publishTableNeeds(appId, Map.of("requests", linkedRequestsNeed("customers", "name")));

        long sourceProjectDeploymentId = deploy(nameVersion, Environment.DEVELOPMENT);

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Starts switched off in Staging. May newly use in Staging once confirmed there: "
                + "table requests (column customer also shows name of its entry in \"customers\")");

        long targetAppInstanceId = getAppInstance(appId, promote(sourceProjectDeploymentId, null)).getId();

        confirmRequests(targetAppInstanceId, nameVersion, stagingDataTableId);

        int cityVersion = publishTableNeeds(
            appId, Map.of("requests", linkedRequestsNeed("customers", "name", "city")));

        changeVersion(sourceProjectDeploymentId, cityVersion);

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "May newly use in Staging once confirmed there: " + nameAndCity);

        confirmRequests(targetAppInstanceId, cityVersion, stagingDataTableId);

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Newly uses in Staging without anyone being asked, as it is already confirmed there: " + nameAndCity);

        promote(sourceProjectDeploymentId, null);

        changeVersion(
            sourceProjectDeploymentId,
            publishTableNeeds(appId, Map.of("requests", linkedRequestsNeed("customers", "name", "city"))));

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Filled in Staging: " + nameAndCity);
    }

    @Test
    void testAConfirmedTableThatGetsOneMoreLinkOrAWritableLinkSaysWhatItNewlyOpens() {
        long stagingDataTableId = 7002L;
        LinkNeed customerLink = new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name");

        stubTable(
            stagingDataTableId, "requests", new ColumnSpec("title", ColumnType.STRING),
            linkColumn("customer", 7020L), linkColumn("supplier", 7021L));
        stubLinkedTable(7020L, "customers", "name");
        stubLinkedTable(7021L, "suppliers", "title");

        long appId = createByteChefApp("Tables");

        int oneLinkVersion = publishTableNeeds(appId, Map.of("requests", linkedRequestsNeed("customers", "name")));

        long sourceProjectDeploymentId = deploy(oneLinkVersion, Environment.DEVELOPMENT);
        long targetAppInstanceId = getAppInstance(appId, promote(sourceProjectDeploymentId, null)).getId();

        confirmRequests(targetAppInstanceId, oneLinkVersion, stagingDataTableId);

        TableNeed twoLinksNeed = new TableNeed(
            "requests", Map.of("customer", ColumnType.LINK, "supplier", ColumnType.LINK),
            Set.of(AppDataTableOperation.READ), null, List.of(), Map.of(),
            Map.of(
                "customer", customerLink, "supplier",
                new LinkNeed("suppliers", Map.of("title", ColumnType.STRING), "title")));

        changeVersion(sourceProjectDeploymentId, publishTableNeeds(appId, Map.of("requests", twoLinksNeed)));

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "May newly use in Staging once confirmed there: "
                + "table requests (column customer also shows name of its entry in \"customers\"; "
                + "column supplier also shows title of its entry in \"suppliers\")");

        TableNeed writableNeed = new TableNeed(
            "requests", Map.of("customer", ColumnType.LINK),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("customer"), Map.of(),
            Map.of("customer", customerLink));

        int writableVersion = publishTableNeeds(appId, Map.of("requests", writableNeed));

        changeVersion(sourceProjectDeploymentId, writableVersion);

        confirmRequests(targetAppInstanceId, writableVersion, stagingDataTableId);

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Newly uses in Staging without anyone being asked, as it is already confirmed there: "
                + "table requests (column customer also shows name of its entry in \"customers\"; "
                + "everyone who can use the app can search and see every entry in \"customers\": name)");
    }

    @Test
    void testATargetWhoseSignInChangedSinceThePreviewIsRefused() {
        long appId = publishStandaloneApp("sendMessage");
        long sourceProjectDeploymentId = deploy(1, Environment.DEVELOPMENT);
        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, null);
        long targetAppInstanceId = getAppInstance(appId, targetProjectDeploymentId).getId();

        appInstanceService.updateUserAuth(targetAppInstanceId, AppUserAuthMode.REQUIRED, "target-client");

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        appInstanceService.updateUserAuth(targetAppInstanceId, AppUserAuthMode.NONE, null);

        assertThatThrownBy(() -> promote(sourceProjectDeploymentId, preview.destructiveChangesHash()))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey()));

        EnvironmentPromotionPreview currentPreview = preview(sourceProjectDeploymentId);

        promote(sourceProjectDeploymentId, currentPreview.destructiveChangesHash());
    }

    @Test
    void testAnAppThatIsNewInTheTargetNeedsNoSignInSentenceWhereSignInIsTheDefault() {
        TableNeed ownedNeed = new TableNeed(
            "requests", Map.of("title", ColumnType.STRING, "owner_id", ColumnType.STRING),
            Set.of(AppDataTableOperation.READ), "owner_id", List.of(), Map.of());

        long appId = createStandaloneApp("Portal");

        long sourceProjectDeploymentId = deploy(
            publishTableNeeds(appId, Map.of("requests", ownedNeed)), Environment.DEVELOPMENT);

        doReturn(AppUserAuthMode.REQUIRED).when(appInstanceClients)
            .getDefaultUserAuthMode();

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Starts switched off in Staging. May newly use in Staging once confirmed there: table requests");
    }

    @Test
    void testAStandaloneAppSaysWhatVisitorsCanDoWithAMissingAGainedAndAFilledTableAndThatItNeedsSignIn() {
        long stagingDataTableId = 7002L;
        String signInSentence = "this table needs sign-in, which is switched off for this app";

        stubTable(
            stagingDataTableId, "requests", new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("owner_id", ColumnType.STRING), new ColumnSpec("created_by", ColumnType.STRING));

        TableNeed ownedNeed = new TableNeed(
            "requests", Map.of("title", ColumnType.STRING, "owner_id", ColumnType.STRING),
            Set.of(AppDataTableOperation.READ), "owner_id", List.of(), Map.of());
        TableNeed stampedNeed = new TableNeed(
            "requests", Map.of("title", ColumnType.STRING, "created_by", ColumnType.STRING),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("title"),
            Map.of("created_by", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)));

        long appId = createStandaloneApp("Portal");

        int ownedVersion = publishTableNeeds(appId, Map.of("requests", ownedNeed));

        long sourceProjectDeploymentId = deploy(ownedVersion, Environment.DEVELOPMENT);

        assertThat(getAppInstance(appId, sourceProjectDeploymentId).getUserAuthMode()).isEqualTo(AppUserAuthMode.NONE);
        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Starts switched off in Staging. May newly use in Staging once confirmed there: table requests ("
                + signInSentence + ")");

        long targetAppInstanceId = getAppInstance(appId, promote(sourceProjectDeploymentId, null)).getId();

        int stampedVersion = publishTableNeeds(appId, Map.of("requests", stampedNeed));

        changeVersion(sourceProjectDeploymentId, stampedVersion);

        confirmRequests(targetAppInstanceId, stampedVersion, stagingDataTableId);

        String stamped = "table requests (whoever the app lets in can see and add these rows; " + signInSentence + ")";

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Newly uses in Staging without anyone being asked, as it is already confirmed there: " + stamped);

        promote(sourceProjectDeploymentId, null);

        changeVersion(sourceProjectDeploymentId, publishTableNeeds(appId, Map.of("requests", stampedNeed)));

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail())
            .isEqualTo("Filled in Staging: " + stamped);

        appInstanceService.updateUserAuth(targetAppInstanceId, AppUserAuthMode.REQUIRED, "target-client");

        assertThat(getAppChange(preview(sourceProjectDeploymentId)).detail()).isEqualTo(
            "Filled in Staging: table requests (whoever the app lets in can see and add these rows)");
    }

    @Test
    void testOwnAgentNeedsNoDeploymentInTheTarget() {
        ProjectWorkflow agentWorkflow = addAgent(projectId, "Order helper");
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(
            appId, agentNeeds(getProjectUuid(projectId), agentWorkflow.getUuidAsString()));

        int projectVersion = publishProject();

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        assertThat(getReachedAgents(appId, sourceProjectDeploymentId)).extracting(AgentReach::projectDeploymentId)
            .containsExactly(sourceProjectDeploymentId);

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        assertThat(preview.warnings()).anySatisfy(
            warning -> assertThat(warning).contains("Portal", "agent helper.")
                .doesNotContain("suggested", "counterpart"));

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, preview.destructiveChangesHash());

        AppInstance targetAppInstance = getAppInstance(appId, targetProjectDeploymentId);

        assertErrorType(
            () -> getReachedAgents(appId, targetProjectDeploymentId), AppErrorType.APP_NEEDS_NOT_CONFIRMED);

        appConfirmedNeedsFacade.confirm(targetAppInstance.getId(), projectVersion, AppNeedChoices.empty());

        assertThat(getReachedAgents(appId, targetProjectDeploymentId)).extracting(AgentReach::projectDeploymentId)
            .containsExactly(targetProjectDeploymentId);
    }

    @Test
    void testAgentOfAnotherProjectWithACounterpart() {
        long otherProjectId = createProject("Support");
        AppNeeds needs = publishAgentNeeds(otherProjectId);
        long otherSourceProjectDeploymentId = deployOtherProject(otherProjectId, Environment.DEVELOPMENT, true);
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(appId, needs);

        int projectVersion = publishProject();

        long sourceProjectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, sourceProjectDeploymentId).getId(), projectVersion,
            agentChoice(otherSourceProjectDeploymentId));

        ProjectDeployment otherSourceProjectDeployment = projectDeploymentService.getProjectDeployment(
            otherSourceProjectDeploymentId);

        String deploymentName = otherSourceProjectDeployment.getName();

        assertAppWarning(
            sourceProjectDeploymentId,
            "agent helper (deployment \"%s\" has no counterpart in Staging)".formatted(deploymentName));

        long otherTargetProjectDeploymentId = promote(otherSourceProjectDeploymentId, null);

        assertAppWarning(
            sourceProjectDeploymentId, "agent helper (suggested deployment \"%s\")".formatted(deploymentName));

        EnvironmentPromotionPreview preview = preview(sourceProjectDeploymentId);

        long targetProjectDeploymentId = promote(sourceProjectDeploymentId, preview.destructiveChangesHash());

        assertErrorType(
            () -> getReachedAgents(appId, targetProjectDeploymentId), AppErrorType.APP_NEEDS_NOT_CONFIRMED);

        projectDeploymentFacade.enableProjectDeployment(otherTargetProjectDeploymentId, true);
        appConfirmedNeedsFacade.confirm(
            getAppInstance(appId, targetProjectDeploymentId).getId(), projectVersion,
            agentChoice(otherTargetProjectDeploymentId));

        assertThat(getReachedAgents(appId, targetProjectDeploymentId)).extracting(AgentReach::projectDeploymentId)
            .containsExactly(otherTargetProjectDeploymentId);
        assertThat(preview(sourceProjectDeploymentId).warnings())
            .noneSatisfy(warning -> assertThat(warning).contains("agent helper"));
    }

    private List<AgentReach> getReachedAgents(long appId, long projectDeploymentId) {
        AppInstance appInstance = getAppInstance(appId, projectDeploymentId);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);
        appInstanceFacade.enableAppInstance(appInstance.getId(), true);

        AppReach appReach = appReachResolver.getReach(getAppInstance(appId, projectDeploymentId));

        return appReach.getAgents(HELPER);
    }

    private AppNeeds publishAgentNeeds(long agentProjectId) {
        ProjectWorkflow agentWorkflow = addAgent(agentProjectId, "Order helper");

        projectFacade.publishProject(agentProjectId, null, false);

        return agentNeeds(getProjectUuid(agentProjectId), agentWorkflow.getUuidAsString());
    }

    private void confirmRequests(long appInstanceId, int projectVersion, long dataTableId) {
        appConfirmedNeedsFacade.confirm(
            appInstanceId, projectVersion,
            new AppNeedChoices(Map.of("requests", dataTableId), Map.of(), Map.of(), Map.of()));
    }

    private void assertItemsDependency(
        long sourceProjectDeploymentId, long sourceDataTableId, boolean missingInTarget) {

        PromotionDependencies dependencies = projectDeploymentPromotionContributor.dependencies(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(dependencies.dependencies())
            .singleElement()
            .satisfies(dependency -> {
                assertThat(dependency.resourceType()).isEqualTo("DATA_TABLE");
                assertThat(dependency.sourceId()).isEqualTo(sourceDataTableId);
                assertThat(dependency.missingInTargetWarning() != null).isEqualTo(missingInTarget);
            });
        assertThat(dependencies.unresolvedWarnings()).isEmpty();
    }

    private void assertAppWarning(long sourceProjectDeploymentId, String warningPart) {
        assertThat(preview(sourceProjectDeploymentId).warnings())
            .anySatisfy(warning -> assertThat(warning).contains(warningPart));
    }

    private static boolean isApp(PromotionChange change) {
        return "App".equals(change.assetType());
    }

    private long deployApprovals(long otherProjectId) {
        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            otherProjectId, 1, Environment.DEVELOPMENT, "Approvals", null);

        return deployedProject.projectDeploymentId();
    }

    private static PromotionChange getAppChange(EnvironmentPromotionPreview preview) {
        List<PromotionChange> appChanges = preview.changes()
            .stream()
            .filter(AppProjectDeploymentPromotionExtensionIntTest::isApp)
            .toList();

        assertThat(appChanges).hasSize(1);

        return appChanges.getFirst();
    }

    private List<ConfirmedNeedDTO> getConfirmedNeeds(long appInstanceId) {
        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId);

        return confirmedNeeds.needs();
    }

    private static DataTableInfo itemsDataTableInfo(long dataTableId) {
        return new DataTableInfo(
            dataTableId, "Items", null, null, List.of(new ColumnSpec("name", ColumnType.STRING, null)),
            Instant.now());
    }

    private static Map<String, TableNeed> photoNeeds(ColumnType columnType) {
        return Map.of(
            ITEMS,
            new TableNeed(
                ITEMS, Map.of("photo", columnType), Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE),
                null, List.of("photo"), Map.of()));
    }

    private EnvironmentPromotionPreview preview(long sourceProjectDeploymentId) {
        return projectDeploymentPromotionContributor.preview(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING);
    }

    private long promote(long sourceProjectDeploymentId, @Nullable String expectedDestructiveChangesHash) {
        EnvironmentPromotionResult promotionResult = projectDeploymentPromotionContributor.promote(
            sourceProjectDeploymentId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(),
            expectedDestructiveChangesHash);

        return promotionResult.targetId();
    }
}
