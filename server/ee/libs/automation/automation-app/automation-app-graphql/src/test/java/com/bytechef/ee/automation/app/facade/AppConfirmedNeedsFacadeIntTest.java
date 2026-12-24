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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.security.AppInstanceEnvironmentResolver;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 */
class AppConfirmedNeedsFacadeIntTest extends AbstractAppDeploymentIntTest {

    private static final Map<String, ColumnType> REQUEST_COLUMNS = Map.of(
        "requester", ColumnType.STRING, "title", ColumnType.STRING);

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
    void testConfirmRefusesATableWithALinkColumnAndAcceptsATableTargetedByOne() {
        long appId = createByteChefAppNeedingItems();

        int projectVersion = publishProject();

        long appInstanceId = getAppInstance(appId, deploy(projectVersion, Environment.PRODUCTION)).getId();

        when(dataTableService.fetchDataTableInfo(eq(71L), anyLong()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        71L, "Items", workspaceId, null,
                        List.of(
                            new ColumnSpec("name", ColumnType.STRING),
                            new ColumnSpec("customer", ColumnType.LINK, new LinkSpec(72L, LinkDeleteRule.BLOCK, null))),
                        Instant.now())));

        stubDataTable(73L, workspaceId, ColumnType.STRING);

        when(dataTableService.getLinksTo(eq(73L), anyLong())).thenReturn(List.of(new DataTableLinkColumn()));

        assertErrorType(
            () -> appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(71L)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertThat(appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId)
            .needs()).isEmpty();
        assertThat(appConfirmedNeedsFacade.confirm(appInstanceId, projectVersion, itemsChoice(73L))
            .needs()).extracting(ConfirmedNeedDTO::fillingId)
                .containsExactly(73L);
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

    private ConfirmedNeedDTO getUsedConfirmedNeed(long appInstanceId) {
        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId);

        List<ConfirmedNeedDTO> usedConfirmedNeeds = confirmedNeeds.needs()
            .stream()
            .filter(ConfirmedNeedDTO::usedByLiveVersion)
            .toList();

        assertThat(usedConfirmedNeeds).hasSize(1);

        return usedConfirmedNeeds.getFirst();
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
}
