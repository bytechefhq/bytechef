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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollections;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollections.BindableApiCollection;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.oauth2.authorizationserver.domain.ClientRegistrationRequest;
import com.bytechef.platform.oauth2.authorizationserver.service.RegisteredClientService;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 */
class AppPreviewFacadeIntTest extends AbstractAppDeploymentIntTest {

    private static final AppNeedChoices REQUESTS_CHOICE = new AppNeedChoices(
        Map.of("requests", 71L), Map.of(), Map.of(), Map.of());

    @Autowired
    private AppAgentService appAgentService;

    @Autowired
    private AppDataTableService appDataTableService;

    @MockitoSpyBean
    private AppBindableApiCollections appBindableApiCollections;

    @MockitoSpyBean
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @MockitoBean
    private RegisteredClientService registeredClientService;

    @Test
    void testCreatingAnAppCreatesItsPreviewInDevelopmentSwitchedOnAndWithoutAKey() {
        long appId = createStandaloneApp("Chat");

        AppPreviewDTO appPreview = appPreviewFacade.getPreview(appId);

        AppInstanceDTO preview = appPreview.appInstance();

        assertThat(preview.projectDeploymentId()).isNull();
        assertThat(preview.environment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(preview.workspaceId()).isEqualTo(workspaceId);
        assertThat(preview.enabled()).isTrue();
        assertThat(preview.secretKeyHint()).isNull();
        assertThat(appInstanceService.getAppInstances(appId)).singleElement()
            .extracting(AppInstance::getId)
            .isEqualTo(preview.id());
    }

    @Test
    void testRotateKeyCreatesTheFirstKeyOnlyForAStandaloneAppInTheDraft() {
        long appId = createStandaloneApp("Chat");

        AppSecretKeyDTO appSecretKey = appPreviewFacade.rotateKey(appId);

        assertThat(appSecretKey.secretKey()).isNotBlank();
        assertThat(appInstanceService.fetchAppInstanceBySecretKey(appSecretKey.secretKey())).get()
            .extracting(AppInstance::isPreview)
            .isEqualTo(true);

        long byteChefAppId = createByteChefApp("Requests");

        assertErrorType(() -> appPreviewFacade.rotateKey(byteChefAppId), AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        appFacade.updateAppStatus(appId, AppStatus.SUSPENDED);

        assertErrorType(() -> appPreviewFacade.rotateKey(appId), AppErrorType.APP_DISABLED);

        appFacade.updateAppStatus(appId, AppStatus.ACTIVE);

        publishProject();

        appFacade.deleteApp(appId);

        assertErrorType(() -> appPreviewFacade.rotateKey(appId), AppErrorType.APP_NOT_FOUND);
    }

    @Test
    void testThePreviewUsesOnlyWhatTheAcceptedNeedsName() {
        long appId = createStandaloneApp("Chat");
        long connectionId = createConnection(Environment.DEVELOPMENT);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"), NeedsAcceptance.LEAVE_UNACCEPTED);

        assertErrorType(
            () -> appPreviewFacade.setChoices(appId, chatChoice(connectionId), null), AppErrorType.APP_NEEDS_INVALID);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        AppPreviewDTO appPreview = appPreviewFacade.setChoices(appId, chatChoice(connectionId), null);

        assertThat(appPreview.missingNeeds()).isEmpty();
        assertThat(appPreview.choices()
            .needs()).extracting(ConfirmedNeedDTO::fillingId)
                .containsExactly(connectionId);

        appDraftFacade.updateNeeds(
            appId, chatNeeds("sendMessage", "deleteMessage"), NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(getPreviewActionNames(appId)).isEqualTo("[sendMessage]");

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage", "deleteMessage"));

        assertThat(getPreviewActionNames(appId)).isEqualTo("[sendMessage, deleteMessage]");

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        assertThat(appPreviewFacade.getPreview(appId)
            .choices()
            .needs()).isEmpty();
    }

    @Test
    void testAConnectionOfAnotherEnvironmentCannotFillThePreview() {
        long appId = createAcceptedStandaloneApp("Chat");

        long productionConnectionId = createConnection(Environment.PRODUCTION);

        assertErrorType(
            () -> appPreviewFacade.setChoices(appId, chatChoice(productionConnectionId), null),
            AppErrorType.APP_CONNECTION_NOT_BINDABLE);
    }

    @Test
    void testThePreviewNeedsAppManageInDevelopment() {
        long appId = createStandaloneApp("Chat");

        when(permissionService.hasResourceScopeInEnvironment(
            eq(appId), anyString(), eq("APP_MANAGE"), eq(Environment.DEVELOPMENT))).thenReturn(false);

        List<Runnable> previewCalls = List.of(
            () -> appPreviewFacade.getPreview(appId), () -> appPreviewFacade.rotateKey(appId),
            () -> appPreviewFacade.setChoices(appId, chatChoice(1L), null));

        for (Runnable previewCall : previewCalls) {
            assertThatThrownBy(previewCall::run).isInstanceOf(AccessDeniedException.class);
        }

        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), anyString(), any()))
            .thenReturn(true);

        assertThat(appPreviewFacade.getPreview(appId)
            .appInstance()
            .id()).isPositive();
    }

    @Test
    void testThePreviewIsNotADeployedAppForTheInstanceCalls() {
        long appId = createStandaloneApp("Chat");

        long previewId = appPreviewFacade.getPreview(appId)
            .appInstance()
            .id();

        assertErrorType(() -> appInstanceFacade.enableAppInstance(previewId, false),
            AppErrorType.APP_PREVIEW_NOT_SUPPORTED);
        assertErrorType(() -> appInstanceFacade.rotateSecretKey(previewId), AppErrorType.APP_PREVIEW_NOT_SUPPORTED);
        assertErrorType(() -> appInstanceFacade.deleteAppInstance(previewId), AppErrorType.APP_PREVIEW_NOT_SUPPORTED);
    }

    @Test
    void testPreviewSignInRegistersTheLocalhostCallback() {
        long appId = createStandaloneApp("Chat");

        appPreviewFacade.updateUserAuth(appId, AppUserAuthMode.NONE);
        appPreviewFacade.updateUserAuth(appId, AppUserAuthMode.REQUIRED);

        ArgumentCaptor<ClientRegistrationRequest> clientRegistrationRequestCaptor = ArgumentCaptor.forClass(
            ClientRegistrationRequest.class);

        verify(registeredClientService).registerClient(clientRegistrationRequestCaptor.capture());

        ClientRegistrationRequest clientRegistrationRequest = clientRegistrationRequestCaptor.getValue();

        assertThat(clientRegistrationRequest.redirectUris()).containsExactly("http://localhost:3000/auth/callback");
    }

    @Test
    void testRotatingTheKeyMakesTheOldKeyUseless() {
        long appId = createStandaloneApp("Chat");

        String oldSecretKey = appPreviewFacade.rotateKey(appId)
            .secretKey();
        String newSecretKey = appPreviewFacade.rotateKey(appId)
            .secretKey();

        assertThat(newSecretKey).isNotEqualTo(oldSecretKey);
        assertThat(appInstanceService.fetchAppInstanceBySecretKey(oldSecretKey)).isEmpty();
        assertThat(appInstanceService.fetchAppInstanceBySecretKey(newSecretKey)).isPresent();
    }

    @Test
    void testChoicesFromAnotherWorkspaceOrWithAnotherColumnTypeAreRefused() {
        long appId = createAcceptedStandaloneApp("Chat");

        assertErrorType(
            () -> appPreviewFacade.setChoices(
                appId, chatChoice(createConnectionOfAnotherWorkspace(Environment.DEVELOPMENT)), null),
            AppErrorType.APP_CONNECTION_NOT_BINDABLE);

        long tablesAppId = createByteChefAppNeedingItems();

        stubDataTable(41L, workspaceId, ColumnType.NUMBER);
        stubDataTable(42L, createWorkspace(), ColumnType.STRING);

        assertErrorType(
            () -> appPreviewFacade.setChoices(tablesAppId, itemsChoice(41L), null),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertErrorType(
            () -> appPreviewFacade.setChoices(tablesAppId, itemsChoice(42L), null),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);

        stubDataTable(43L, workspaceId, ColumnType.STRING);

        assertThat(appPreviewFacade.setChoices(tablesAppId, itemsChoice(43L), null)
            .missingNeeds()).isEmpty();
    }

    @Test
    void testAppManageOnlyInStagingIsRefusedAndInDevelopmentPasses() {
        long appId = createAcceptedStandaloneApp("Chat");
        long connectionId = createConnection(Environment.DEVELOPMENT);

        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), eq("APP_MANAGE"), any()))
            .thenAnswer(invocation -> invocation.getArgument(3) == Environment.STAGING);

        assertThatThrownBy(() -> appPreviewFacade.setChoices(appId, chatChoice(connectionId), null))
            .isInstanceOf(AccessDeniedException.class);

        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), eq("APP_MANAGE"), any()))
            .thenAnswer(invocation -> invocation.getArgument(3) == Environment.DEVELOPMENT);

        assertThat(appPreviewFacade.setChoices(appId, chatChoice(connectionId), null)
            .missingNeeds()).isEmpty();
    }

    @Test
    void testADraftSaveKeepsTheChoicesTheSaverCouldNotMakeAndTheNextDevelopmentRowCopiesThem() {
        long otherProjectId = createProject("Other");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(otherProjectId, "Approve", CLOSED_SCHEMA);

        projectFacade.publishProject(otherProjectId, null, false);

        long otherProjectDeploymentId = projectDeploymentFacade
            .deployProject(otherProjectId, 1, Environment.DEVELOPMENT, "Other", null)
            .projectDeploymentId();

        doReturn(
            Optional.of(
                new CallableWorkflow("workflow-id", "trigger_1", "Approve", null, CLOSED_SCHEMA, null, Map.of())))
                    .when(appCallableWorkflowResolver)
                    .resolve(anyLong(), any(Environment.class), anyLong(), any(String.class));

        AppNeeds needs = new AppNeeds(
            Map.of(
                "approve",
                new WorkflowNeed(getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString(), null, null)),
            Map.of(),
            Map.of(CHAT, new ConnectionNeed("slack", 1, List.of("sendMessage"), List.of(), false, List.of())),
            Map.of());

        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, needs);

        long connectionId = createConnection(Environment.DEVELOPMENT);

        appPreviewFacade.setChoices(
            appId,
            new AppNeedChoices(
                Map.of(), Map.of(CHAT, connectionId), Map.of("approve", otherProjectDeploymentId), Map.of()),
            null);

        when(permissionService.hasResourceScope(eq(connectionId), anyString(), eq("CONNECTION_EDIT")))
            .thenReturn(false);
        doReturn(Optional.empty()).when(appCallableWorkflowResolver)
            .resolve(anyLong(), any(Environment.class), anyLong(), any(String.class));

        appDraftFacade.updateNeeds(appId, needs, NeedsAcceptance.LEAVE_UNACCEPTED);
        appDraftFacade.updateNeeds(appId, needs);

        assertThat(appPreviewFacade.getPreview(appId)
            .choices()
            .needs()).extracting(ConfirmedNeedDTO::fillingId)
                .containsExactlyInAnyOrder(connectionId, otherProjectDeploymentId);

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.DEVELOPMENT)).getId();

        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).extracting(ConfirmedNeedDTO::fillingId)
                .containsExactlyInAnyOrder(connectionId, otherProjectDeploymentId);

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        assertThat(appPreviewFacade.getPreview(appId)
            .choices()
            .needs()).extracting(ConfirmedNeedDTO::fillingId)
                .containsExactly(connectionId);
    }

    @Test
    void testARefreshOfThePreviewAndTheNextDevelopmentRowCarryTheLinkedTables() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(71L, 110L);
        stubLinkedTable(110L, "customers", "name", "city");

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name", "city"));

        long previewId = appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null)
            .appInstance()
            .id();

        assertThat(getLinkedDataTableIds(previewId)).isEqualTo(Map.of("customer", 110L));

        stubLinkedTable(110L, "clients", "name", "city");

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name"));

        assertThat(getLinkedDataTableIds(previewId)).isEqualTo(Map.of("customer", 110L));

        acceptDraft(appId);

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.DEVELOPMENT)).getId();

        assertThat(getLinkedDataTableIds(appInstanceId)).isEqualTo(Map.of("customer", 110L));

        stubRequestsLinkedTo(71L, 120L);
        stubLinkedTable(120L, "customers", "name", "city");

        assertThat(appPreviewFacade.getPreview(appId)
            .missingNeeds()).containsExactly("table requests");

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name", "city"));

        assertThat(appDataTableService.getConfirmedRows(previewId)).isEmpty();
        assertThat(appPreviewFacade.getPreview(appId)
            .missingNeeds()).containsExactly("table requests");
    }

    @Test
    void testANewLinkOfAnAcceptedNeedIsCheckedByItsName() {
        long appId = createByteChefApp("Linked");

        TableNeed needWithoutLink = new TableNeed(
            "requests", Map.of("title", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of());

        AppNeeds needsWithoutLink = new AppNeeds(
            Map.of(), Map.of("requests", needWithoutLink), Map.of(), Map.of());

        stubRequestsLinkedTo(71L, 110L);
        stubLinkedTable(110L, "customers", "name");

        appDraftFacade.updateNeeds(appId, needsWithoutLink);

        long previewId = appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null)
            .appInstance()
            .id();

        assertThat(getLinkedDataTableIds(previewId)).isEmpty();

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name"));

        assertThat(getLinkedDataTableIds(previewId)).isEqualTo(Map.of("customer", 110L));

        appDraftFacade.updateNeeds(appId, needsWithoutLink);

        assertThat(getLinkedDataTableIds(previewId)).isEmpty();

        appDraftFacade.updateNeeds(appId, linkedNeeds("suppliers", "name"));

        assertThat(appDataTableService.getConfirmedRows(previewId)).isEmpty();
    }

    @Test
    void testALinkNamedAfterAnotherTableIsNotKeptByTheStoredTable() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(71L, 110L);
        stubLinkedTable(110L, "customers", "name", "salary");

        long previewId = confirmLinkedPreview(appId, linkedNeeds("customers", "name"));

        appDraftFacade.updateNeeds(appId, linkedNeeds("suppliers", "name", "salary"));

        assertThat(appDataTableService.getConfirmedRows(previewId)).isEmpty();
        assertThat(appPreviewFacade.getPreview(appId)
            .missingNeeds()).containsExactly("table requests");

        long appInstanceId = deployAcceptedDraft(appId);

        assertThat(appDataTableService.getConfirmedRows(appInstanceId)).isEmpty();
    }

    @Test
    void testOneMoreColumnOfARenamedLinkedTableNeedsItsNewName() {
        for (String linkedTableName : List.of("customers", "clients")) {
            long appId = createByteChefApp("Linked " + linkedTableName);

            stubRequestsLinkedTo(71L, 110L);
            stubLinkedTable(110L, "customers", "name", "city");

            long previewId = confirmLinkedPreview(appId, linkedNeeds("customers", "name"));

            stubLinkedTable(110L, "clients", "name", "city");

            appDraftFacade.updateNeeds(appId, linkedNeeds(linkedTableName, "name", "city"));

            long appInstanceId = deployAcceptedDraft(appId);

            for (long confirmedAppInstanceId : List.of(previewId, appInstanceId)) {
                if ("clients".equals(linkedTableName)) {
                    assertThat(getLinkedDataTableIds(confirmedAppInstanceId)).isEqualTo(Map.of("customer", 110L));
                } else {
                    assertThat(appDataTableService.getConfirmedRows(confirmedAppInstanceId)).isEmpty();
                }
            }
        }
    }

    @Test
    void testAMovedLinkAsksAPersonWhateverTheNeedAndTheName() {
        for (String nextColumnName : List.of("name", "city")) {
            long appId = createByteChefApp("Linked " + nextColumnName);

            stubRequestsLinkedTo(71L, 110L);
            stubLinkedTable(110L, "customers", "name", "city");

            long previewId = confirmLinkedPreview(appId, linkedNeeds("customers", "name"));

            assertThat(getMovedLinkColumns(appId)).isEmpty();

            stubRequestsLinkedTo(71L, 120L);
            stubLinkedTable(120L, "customers", "name", "city");

            assertThat(getMovedLinkColumns(appId)).containsExactly("customer");

            appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name", nextColumnName));

            assertThat(appDataTableService.getConfirmedRows(previewId)).isEmpty();
            assertThat(appPreviewFacade.getPreview(appId)
                .missingNeeds()).containsExactly("table requests");

            long appInstanceId = deployAcceptedDraft(appId);

            assertThat(appDataTableService.getConfirmedRows(appInstanceId)).isEmpty();

            appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null);

            assertThat(getLinkedDataTableIds(previewId)).isEqualTo(Map.of("customer", 120L));
        }
    }

    @Test
    void testOneMoreColumnOfAnUnmovedLinkKeepsTheTable() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(71L, 110L);
        stubLinkedTable(110L, "customers", "name", "city");

        long previewId = confirmLinkedPreview(appId, linkedNeeds("customers", "name"));

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name", "city"));

        assertThat(getLinkedDataTableIds(previewId)).isEqualTo(Map.of("customer", 110L));
        assertThat(getLinkedDataTableIds(deployAcceptedDraft(appId))).isEqualTo(Map.of("customer", 110L));
    }

    @Test
    void testALinkMovedAfterTheAcceptanceIsAlsoAskedForInDevelopment() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(71L, 110L);
        stubLinkedTable(110L, "customers", "name");

        confirmLinkedPreview(appId, linkedNeeds("customers", "name"));
        acceptDraft(appId);

        int projectVersion = publishProject();

        stubRequestsLinkedTo(71L, 120L);
        stubLinkedTable(120L, "customers", "name");

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.DEVELOPMENT)).getId();

        assertThat(getLinkedDataTableIds(appInstanceId)).isEqualTo(Map.of("customer", 110L));
        assertThat(appConfirmedNeedsFacade.getMissingNeeds(appInstanceId, projectVersion))
            .extracting(MissingNeedDTO::linkColumn)
            .containsExactly("customer");
        assertErrorType(
            () -> appInstanceFacade.enableAppInstance(appInstanceId, true), AppErrorType.APP_NEEDS_NOT_CONFIRMED);
    }

    @Test
    void testAStandaloneAppFillsItsTableAndAWiderNeedAsksAgain() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createStandaloneApp("Portal");

        stubTable(
            71L, "requests", new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("status", ColumnType.STRING));

        AppPreviewDTO appPreview = updateStandaloneNeeds(
            appId, projectWorkflow, requestsNeed(AppDataTableOperation.READ, "title"));

        assertThat(appPreview.missingNeeds()).containsExactlyInAnyOrder("table requests", "connection chat");

        long connectionId = createConnection(Environment.DEVELOPMENT);

        AppPreviewDTO filledPreview = appPreviewFacade.setChoices(
            appId, new AppNeedChoices(Map.of("requests", 71L), Map.of(CHAT, connectionId), Map.of(), Map.of()), null);

        assertThat(filledPreview.missingNeeds()).isEmpty();

        List<TableNeed> widerNeeds = List.of(
            requestsNeed(AppDataTableOperation.READ, "title", "status"),
            requestsNeed(AppDataTableOperation.DELETE, "title", "status"));

        for (TableNeed widerNeed : widerNeeds) {
            assertThat(updateStandaloneNeeds(appId, projectWorkflow, widerNeed).missingNeeds())
                .containsExactly("table requests");
            assertThat(appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null)
                .missingNeeds()).isEmpty();
        }
    }

    @Test
    void testAWiderLinkOfAStandaloneAppAsksAgain() {
        long appId = createStandaloneApp("Portal");

        stubRequestsLinkedTo(71L, 110L);
        stubLinkedTable(110L, "customers", "name", "city");

        confirmLinkedPreview(appId, linkedNeeds("customers", "name"));

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name", "city"));

        assertThat(appPreviewFacade.getPreview(appId)
            .missingNeeds()).containsExactly("table requests");
        assertThat(appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null)
            .missingNeeds()).isEmpty();
    }

    @Test
    void testADraftSaveOfAStandaloneAppKeepsATableTheSaverMayNotSee() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long appId = createStandaloneApp("Portal");

        stubTable(
            71L, "requests", new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("status", ColumnType.STRING));

        updateStandaloneNeeds(appId, projectWorkflow, requestsNeed(AppDataTableOperation.READ, "title", "status"));

        appPreviewFacade.setChoices(
            appId,
            new AppNeedChoices(
                Map.of("requests", 71L), Map.of(CHAT, createConnection(Environment.DEVELOPMENT)), Map.of(), Map.of()),
            null);

        denyDataTableScope(71L, "DATA_TABLE_VIEW");

        assertThat(
            updateStandaloneNeeds(
                appId, projectWorkflow, requestsNeed(AppDataTableOperation.READ, "title", "status")).missingNeeds())
                    .isEmpty();
        assertThat(
            updateStandaloneNeeds(appId, projectWorkflow, requestsNeed(AppDataTableOperation.READ, "title"))
                .missingNeeds()).isEmpty();
        assertThat(
            updateStandaloneNeeds(appId, projectWorkflow, requestsNeed(AppDataTableOperation.READ, "title", "status"))
                .missingNeeds()).containsExactly("table requests");
        assertDataTableNotFound(() -> appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null), 71L);
    }

    @Test
    void testATableTheCallerMayNotSeeCannotFillTheStandalonePreview() {
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(appId, itemsNeeds());

        stubDataTable(71L, workspaceId, ColumnType.NUMBER);
        denyDataTableScope(71L, "DATA_TABLE_VIEW");

        when(dataTableService.fetchDataTableInfo(eq(72L), anyLong())).thenReturn(Optional.empty());

        assertDataTableNotFound(() -> appPreviewFacade.setChoices(appId, itemsChoice(71L), null), 71L);
        assertDataTableNotFound(() -> appPreviewFacade.setChoices(appId, itemsChoice(72L), null), 72L);

        assertThat(appPreviewFacade.getPreview(appId)
            .missingNeeds()).containsExactly("table items");
    }

    @ParameterizedTest
    @EnumSource(value = AppDataTableOperation.class, names = {
        "CREATE", "UPDATE", "DELETE"
    })
    void testATableTheCallerMayNotEditFillsOnlyAReadingStandalonePreview(AppDataTableOperation operation) {
        long appId = createStandaloneApp("Portal");

        stubDataTable(71L, workspaceId, ColumnType.STRING);
        denyDataTableScope(71L, "DATA_TABLE_EDIT");

        appDraftFacade.updateNeeds(
            appId, new AppNeeds(Map.of(), Map.of(ITEMS, writingItemsNeed(operation)), Map.of(), Map.of()));

        assertDataTableNotFound(() -> appPreviewFacade.setChoices(appId, itemsChoice(71L), null), 71L);

        appDraftFacade.updateNeeds(appId, itemsNeeds());

        assertThat(appPreviewFacade.setChoices(appId, itemsChoice(71L), null)
            .missingNeeds()).isEmpty();
    }

    @Test
    void testALinkedTableTheCallerMayNotSeeIsRefusedLikeAMissingOneInTheStandalonePreview() {
        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name"));

        stubRequestsLinkedTo(71L, 110L);

        when(dataTableService.fetchDataTableInfo(eq(110L), anyLong())).thenReturn(Optional.empty());

        assertLinkedTableNotFound(() -> appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null));

        stubLinkedTable(110L, "salaries", "amount");
        denyDataTableScope(110L, "DATA_TABLE_VIEW");

        assertLinkedTableNotFound(() -> appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null));

        stubLinkedTable(110L, "customers", "name");
        grantEverything();
        denyDataTableScope(110L, "DATA_TABLE_EDIT");

        assertThat(appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null)
            .missingNeeds()).isEmpty();
    }

    @Test
    void testTheDataTableRightsOfTheCallerDoNotMatterForAByteChefPreview() {
        long appId = createByteChefApp("Linked");

        stubRequestsLinkedTo(71L, 110L);
        stubLinkedTable(110L, "customers", "name", "city");

        for (long dataTableId : List.of(71L, 110L)) {
            denyDataTableScope(dataTableId, "DATA_TABLE_VIEW");
            denyDataTableScope(dataTableId, "DATA_TABLE_EDIT");
        }

        long previewId = confirmLinkedPreview(appId, linkedNeeds("customers", "name"));

        appDraftFacade.updateNeeds(appId, linkedNeeds("customers", "name", "city"));

        assertThat(getLinkedDataTableIds(previewId)).isEqualTo(Map.of("customer", 110L));
    }

    @Test
    void testChoicesForNeedsThatChangedMeanwhileAreRefusedBeforeAnythingIsStored() {
        for (long appId : List.of(createStandaloneApp("Portal"), createByteChefApp("Requests"))) {
            stubDataTable(71L, workspaceId, ColumnType.STRING);
            stubDataTable(72L, workspaceId, ColumnType.STRING);

            appDraftFacade.updateNeeds(appId, itemsNeeds());

            String shownNeedsSha256 = getAcceptedNeedsSha256(appId);

            assertThat(getFillingIds(setReviewedChoices(appId, itemsChoice(71L), null, shownNeedsSha256)))
                .isEqualTo(Map.of(ITEMS, 71L));

            appDraftFacade.updateNeeds(
                appId,
                new AppNeeds(
                    Map.of(), Map.of(ITEMS, writingItemsNeed(AppDataTableOperation.UPDATE)), Map.of(), Map.of()));

            AppPreviewDTO previewBefore = appPreviewFacade.getPreview(appId);

            assertThatThrownBy(() -> setReviewedChoices(appId, itemsChoice(72L), null, shownNeedsSha256))
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_NEEDS_CHANGED.getErrorKey()))
                .hasMessage(
                    "The needs of app %s changed since they were shown, so no choice was saved".formatted(appId));

            assertThat(appPreviewFacade.getPreview(appId)).isEqualTo(previewBefore);
            assertThat(
                getFillingIds(
                    setReviewedChoices(appId, itemsChoice(72L), null, getAcceptedNeedsSha256(appId))))
                        .isEqualTo(Map.of(ITEMS, 72L));
        }
    }

    @Test
    void testANeedThatIsOnlySavedAndNotAcceptedDoesNotRefuseTheChoices() {
        long appId = createStandaloneApp("Portal");

        stubDataTable(71L, workspaceId, ColumnType.STRING);

        appDraftFacade.updateNeeds(appId, itemsNeeds());

        String shownNeedsSha256 = getAcceptedNeedsSha256(appId);

        appDraftFacade.updateNeeds(appId, AppNeeds.empty(), NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(getFillingIds(setReviewedChoices(appId, itemsChoice(71L), null, shownNeedsSha256)))
            .isEqualTo(Map.of(ITEMS, 71L));
    }

    @Test
    void testAKeyLeftOutOfTheChoicesKeepsWhatFillsItForEachKindOfNeed() {
        long otherProjectId = createProject("Other");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(otherProjectId, "Approve", CLOSED_SCHEMA);

        projectFacade.publishProject(otherProjectId, null, false);

        List<Long> projectDeploymentIds = List.of(deployOther(otherProjectId), deployOther(otherProjectId));

        doReturn(
            Optional.of(
                new CallableWorkflow("workflow-id", "trigger_1", "Approve", null, CLOSED_SCHEMA, null, Map.of())))
                    .when(appCallableWorkflowResolver)
                    .resolve(anyLong(), any(Environment.class), anyLong(), any(String.class));
        doReturn(List.of(bindableApiCollection(61L), bindableApiCollection(62L))).when(appBindableApiCollections)
            .getVisibleBindableApiCollections(anyLong(), any(Environment.class));

        stubDataTable(71L, workspaceId, ColumnType.STRING);
        stubDataTable(72L, workspaceId, ColumnType.STRING);

        List<Long> connectionIds = List.of(
            createConnection(Environment.DEVELOPMENT), createConnection(Environment.DEVELOPMENT));

        long appId = createStandaloneApp("Portal");

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "approve",
                    new WorkflowNeed(getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString(), null, null)),
                itemsNeeds().tables(), chatNeeds("sendMessage").connections(), ordersNeeds().apiCollections()));

        appPreviewFacade.setChoices(
            appId,
            new AppNeedChoices(
                Map.of(ITEMS, 71L), Map.of(CHAT, connectionIds.getFirst()),
                Map.of("approve", projectDeploymentIds.getFirst()), Map.of(ORDERS, 61L)),
            null);

        Map<String, Long> fillingIds = new HashMap<>(
            Map.of(
                ITEMS, 71L, CHAT, connectionIds.getFirst(), "approve", projectDeploymentIds.getFirst(), ORDERS, 61L));

        assertThat(getFillingIds(appPreviewFacade.getPreview(appId))).isEqualTo(fillingIds);

        Map<String, AppNeedChoices> choicesByKey = Map.of(
            ITEMS, itemsChoice(72L), CHAT, chatChoice(connectionIds.getLast()), "approve",
            new AppNeedChoices(Map.of(), Map.of(), Map.of("approve", projectDeploymentIds.getLast()), Map.of()),
            ORDERS, ordersChoice(62L));
        Map<String, Long> nextFillingIds = Map.of(
            ITEMS, 72L, CHAT, connectionIds.getLast(), "approve", projectDeploymentIds.getLast(), ORDERS, 62L);

        for (Map.Entry<String, AppNeedChoices> entry : choicesByKey.entrySet()) {
            fillingIds.put(entry.getKey(), nextFillingIds.get(entry.getKey()));

            assertThat(
                getFillingIds(setReviewedChoices(appId, entry.getValue(), null, getAcceptedNeedsSha256(appId))))
                    .isEqualTo(fillingIds);
        }
    }

    @Test
    void testTheWorkflowDeploymentStaysWhenTheScreenDidNotChangeIt() {
        long appId = createStandaloneApp("Portal");
        int projectVersion = publishProject();
        long projectDeploymentId = deploy(projectVersion, Environment.DEVELOPMENT);

        assertThat(
            setReviewedChoices(appId, AppNeedChoices.empty(), projectDeploymentId, getAcceptedNeedsSha256(appId))
                .workflowProjectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(
            setReviewedChoices(appId, AppNeedChoices.empty(), null, getAcceptedNeedsSha256(appId))
                .workflowProjectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(appPreviewFacade.setChoices(appId, AppNeedChoices.empty(), null)
            .workflowProjectDeploymentId()).isNull();
    }

    @Test
    void testAnAgentOfTheOwnProjectFillsThePreviewAtOnceAndLeavesWithItsNeed() {
        ProjectWorkflow projectWorkflow = addAgent(projectId, "Order helper");
        long appId = createStandaloneApp("Chat");

        AppPreviewDTO emptyPreview = appPreviewFacade.getPreview(appId);

        assertThat(emptyPreview.choices()
            .needs()).isEmpty();

        appDraftFacade.updateNeeds(
            appId, agentNeeds(getProjectUuid(projectId), projectWorkflow.getUuidAsString()));

        AppPreviewDTO filledPreview = appPreviewFacade.getPreview(appId);

        assertThat(filledPreview.choices()
            .needs()).extracting(ConfirmedNeedDTO::kind, ConfirmedNeedDTO::key, ConfirmedNeedDTO::fillingId)
                .containsExactly(tuple("agent", HELPER, null));
        assertThat(filledPreview.missingNeeds()).isEmpty();

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        AppPreviewDTO clearedPreview = appPreviewFacade.getPreview(appId);

        assertThat(clearedPreview.choices()
            .needs()).isEmpty();
    }

    @Test
    void testADraftSaveKeepsTheRowOfAnAgent() {
        AppNeeds needs = publishAgentNeeds();
        ProjectWorkflow projectWorkflow = addAgent(projectId, "Own helper");
        long appId = createStandaloneApp("Chat");

        Map<String, AgentNeed> agentNeeds = new HashMap<>(needs.agents());

        agentNeeds.put("own", new AgentNeed(getProjectUuid(projectId), projectWorkflow.getUuidAsString(), null));

        AppNeeds bothNeeds = new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), agentNeeds);

        appDraftFacade.updateNeeds(appId, bothNeeds);

        appPreviewFacade.setChoices(appId, agentChoice(deployAgent(needs)), null);

        List<AppAgent> appAgents = getPreviewAgents(appId);

        assertThat(appAgents).hasSize(2);

        appDraftFacade.updateNeeds(appId, bothNeeds);

        assertThat(getPreviewAgents(appId))
            .extracting(AppAgent::getId)
            .containsExactlyElementsOf(appAgents.stream()
                .map(AppAgent::getId)
                .toList());
    }

    @Test
    void testAnotherAgentUnderTheSameKeyAsksAgain() {
        AppNeeds firstNeeds = publishAgentNeeds();
        AppNeeds secondNeeds = publishAgentNeeds();
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, firstNeeds);

        assertThat(appPreviewFacade.getPreview(appId)
            .missingNeeds()).containsExactly("agent helper");

        long projectDeploymentId = deployAgent(firstNeeds);

        AppPreviewDTO filledPreview = appPreviewFacade.setChoices(appId, agentChoice(projectDeploymentId), null);

        assertThat(filledPreview.missingNeeds()).isEmpty();

        appDraftFacade.updateNeeds(appId, secondNeeds);

        AppPreviewDTO appPreview = appPreviewFacade.getPreview(appId);

        assertThat(appPreview.choices()
            .needs()).isEmpty();
        assertThat(appPreview.missingNeeds()).containsExactly("agent helper");
    }

    @Test
    void testCopyTakesAgents() {
        AppNeeds needs = publishAgentNeeds();
        long appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, needs);

        long projectDeploymentId = deployAgent(needs);

        appPreviewFacade.setChoices(appId, agentChoice(projectDeploymentId), null);

        when(permissionService.hasWorkspaceScopeForProject(anyLong(), eq("AGENT_VIEW"))).thenReturn(false);

        AppInstance appInstance = getAppInstance(appId, deploy(publishProject(), Environment.DEVELOPMENT));

        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstance.getId())
            .needs()).extracting(ConfirmedNeedDTO::kind, ConfirmedNeedDTO::key, ConfirmedNeedDTO::fillingId)
                .containsExactly(tuple("agent", HELPER, projectDeploymentId));
    }

    private static BindableApiCollection bindableApiCollection(long apiCollectionId) {
        ApiCollection apiCollection = mock(ApiCollection.class);

        when(apiCollection.getId()).thenReturn(apiCollectionId);

        return new BindableApiCollection(apiCollection, mock(ProjectDeployment.class), mock(Project.class));
    }

    private long deployAgent(AppNeeds needs) {
        Map<String, AgentNeed> agentNeeds = needs.agents();

        AgentNeed agentNeed = agentNeeds.get(HELPER);

        Project project = projectService.getProject(agentNeed.projectUuid());

        return deployOtherProject(project.getId(), Environment.DEVELOPMENT, true);
    }

    private List<AppAgent> getPreviewAgents(long appId) {
        AppPreviewDTO appPreview = appPreviewFacade.getPreview(appId);

        AppInstanceDTO appInstance = appPreview.appInstance();

        return appAgentService.getConfirmedRows(appInstance.id());
    }

    private AppNeeds publishAgentNeeds() {
        long otherProjectId = createProject("Agents");

        ProjectWorkflow projectWorkflow = addAgent(otherProjectId, "Order helper");

        projectFacade.publishProject(otherProjectId, null, false);

        return agentNeeds(getProjectUuid(otherProjectId), projectWorkflow.getUuidAsString());
    }

    private long deployOther(long otherProjectId) {
        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            otherProjectId, 1, Environment.DEVELOPMENT, "Other", null);

        return deployedProject.projectDeploymentId();
    }

    private String getAcceptedNeedsSha256(long appId) {
        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        return appDraft.acceptedNeedsSha256();
    }

    private static Map<String, Long> getFillingIds(AppPreviewDTO appPreview) {
        ConfirmedNeedsDTO choices = appPreview.choices();

        return choices.needs()
            .stream()
            .collect(Collectors.toMap(ConfirmedNeedDTO::key, ConfirmedNeedDTO::fillingId));
    }

    private AppPreviewDTO setReviewedChoices(
        long appId, AppNeedChoices choices, @Nullable Long workflowProjectDeploymentId, String acceptedNeedsSha256) {

        return appPreviewFacade.setChoices(
            appId,
            new AppPreviewChoices(
                choices, workflowProjectDeploymentId, workflowProjectDeploymentId == null, acceptedNeedsSha256));
    }

    private long confirmLinkedPreview(long appId, AppNeeds needs) {
        appDraftFacade.updateNeeds(appId, needs);

        long previewId = appPreviewFacade.setChoices(appId, REQUESTS_CHOICE, null)
            .appInstance()
            .id();

        assertThat(getLinkedDataTableIds(previewId)).isEqualTo(Map.of("customer", 110L));

        return previewId;
    }

    private long deployAcceptedDraft(long appId) {
        acceptDraft(appId);

        AppInstance appInstance = getAppInstance(appId, deploy(publishProject(), Environment.DEVELOPMENT));

        return appInstance.getId();
    }

    private static AppNeeds linkedNeeds(String linkedTableName, String... linkedColumnNames) {
        return new AppNeeds(
            Map.of(), Map.of("requests", linkedRequestsNeed(linkedTableName, linkedColumnNames)), Map.of(), Map.of());
    }

    private Map<String, Long> getLinkedDataTableIds(long appInstanceId) {
        List<AppDataTable> confirmedRows = appDataTableService.getConfirmedRows(appInstanceId);

        assertThat(confirmedRows).hasSize(1);

        AppDataTable confirmedRow = confirmedRows.getFirst();

        return confirmedRow.getLinkedDataTableIds();
    }

    private String getPreviewActionNames(long appId) {
        ConfirmedNeedDTO confirmedNeed = appPreviewFacade.getPreview(appId)
            .choices()
            .needs()
            .getFirst();

        return String.valueOf(confirmedNeed.need()
            .get("actionNames"));
    }

    private List<String> getMovedLinkColumns(long appId) {
        ConfirmedNeedsDTO choices = appPreviewFacade.getPreview(appId)
            .choices();

        return choices.needs()
            .stream()
            .flatMap(confirmedNeed -> confirmedNeed.movedLinkColumns()
                .stream())
            .toList();
    }

    private static TableNeed requestsNeed(AppDataTableOperation operation, String... columnNames) {
        Map<String, ColumnType> columns = new HashMap<>();

        for (String columnName : columnNames) {
            columns.put(columnName, ColumnType.STRING);
        }

        return new TableNeed(
            "requests", columns, EnumSet.of(AppDataTableOperation.READ, operation), null, List.of(), Map.of());
    }

    private AppPreviewDTO updateStandaloneNeeds(long appId, ProjectWorkflow projectWorkflow, TableNeed tableNeed) {
        AppNeeds chatNeeds = chatNeeds("sendMessage");
        AppNeeds workflowNeeds = workflowNeeds(projectWorkflow);

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                workflowNeeds.workflows(), Map.of("requests", tableNeed), chatNeeds.connections(), Map.of()));

        return appPreviewFacade.getPreview(appId);
    }
}
