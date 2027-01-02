/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.WantedAppNeedsDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import({
    AbstractByteChefAppIntTest.DataTableConfiguration.class, PostgreSQLContainerConfiguration.class
})
class ByteChefAppNeedsProposalIntTest extends AbstractByteChefAppIntTest {

    private static final Map<String, Object> EARLIER_SCHEMA = Map.of("type", "object");

    @Autowired
    private DataTableService dataTableService;

    @AfterEach
    void dropDataTables() {
        for (long dataTableId : jdbcTemplate.queryForList("SELECT id FROM data_table", Long.class)) {
            for (Environment environment : Environment.values()) {
                dataTableService.dropTable(dataTableId, environment.ordinal());
            }
        }
    }

    @Test
    void testNewAppWaitsForAPerson() {
        long dataTableId = createDataTable("stock");

        AppDraftDTO draft = createProposedApp(newStockTable(dataTableId));

        long appId = draft.appId();

        assertThat(draft.needsAccepted()).isFalse();
        assertThat(Objects.requireNonNull(draft.proposal())
            .plan()
            .tables()).containsExactly(newStockTable(dataTableId));

        App app = appService.getApp(appId);

        assertThat(app.getAcceptedNeeds()).isNull();
        assertThat(getPublishState(appId)).isEqualTo(State.LEFT_OUT);
        assertRefused(AppErrorType.APP_DRAFT_NOT_ACCEPTED, () -> saveFirstSource(appId));
        assertThat(getAuditEvents(AppAuditEvent.APP_NEEDS_PROPOSED)).hasSize(1);

        acceptNeeds(appId);

        assertThat(getProposalCount()).isZero();
        assertThat(getFilledTableIds(appId)).containsExactly(dataTableId);
        assertThat(byteChefAppBuilderFacade.getState(appId)
            .missingNeeds()).isEmpty();
        assertUnchangedPlanChangesNothing(appId);

        saveFirstSource(appId);

        assertThat(isSourceUnread(appId)).isTrue();
    }

    @Test
    void testNewAppWithoutNeedsWaitsToo() {
        AppDraftDTO draft = createProposedApp();

        assertThat(draft.needsAccepted()).isFalse();
        assertThat(draft.proposal()).isNotNull();

        acceptNeeds(draft.appId());

        saveFirstSource(draft.appId());
    }

    @Test
    void testNewAppNeedsAProjectAndThingsThatExist() {
        assertRefused(
            AppErrorType.APP_PLAN_INVALID,
            () -> byteChefAppBuilderFacade.createProposedApp(
                workspaceId, wanted(newPlan(null, List.of(), List.of()))));
        assertRefused(
            AppErrorType.APP_PLAN_INVALID,
            () -> byteChefAppBuilderFacade.createProposedApp(
                workspaceId, wanted(newPlan(projectId, List.of(newRequestsTable()), List.of()))));
        assertRefused(
            AppErrorType.APP_PLAN_INVALID,
            () -> byteChefAppBuilderFacade.createProposedApp(
                workspaceId, wanted(newPlan(projectId, List.of(), List.of(newWorkflow("approve"))))));

        long warehouseProjectId = createProject("Warehouse");

        addCallableWorkflow(warehouseProjectId, "Count", CLOSED_SCHEMA);

        long warehouseDeploymentId = deployProject(warehouseProjectId);

        assertRefused(
            AppErrorType.APP_PLAN_INVALID,
            () -> byteChefAppBuilderFacade.createProposedApp(
                workspaceId, new WantedAppNeedsDTO(newPlan(projectId, List.of(), List.of()), warehouseDeploymentId)));

        assertThat(getCount("app")).isZero();
        assertThat(getCount("data_table")).isZero();
    }

    @Test
    void testProposalChangesNothingUntilAccepted() {
        long stockId = createDataTable("stock");
        long ordersId = createDataTable("orders");
        long appId = createAcceptedApp(newStockTable(stockId));

        saveFirstSource(appId);

        AppNeeds acceptedNeeds = appService.getApp(appId)
            .getAcceptedNeeds();

        propose(appId, newStockTable(stockId), newTable("orders", ordersId));

        assertThat(appService.getApp(appId)
            .getAcceptedNeeds()).isEqualTo(acceptedNeeds);
        assertThat(getFilledTableIds(appId)).containsExactly(stockId);
        assertThat(getPublishState(appId)).isEqualTo(State.CHANGED);

        acceptNeeds(appId);

        assertThat(getFilledTableIds(appId)).containsExactlyInAnyOrder(stockId, ordersId);
        assertThat(getPublishState(appId)).isNotEqualTo(State.CHANGED);
    }

    @Test
    void testNewProposalReplacesTheWaitingOne() {
        long stockId = createDataTable("stock");
        long ordersId = createDataTable("orders");
        long appId = createAcceptedApp();

        propose(appId, newStockTable(stockId));

        AppDraftDTO draft = propose(appId, newTable("orders", ordersId));

        assertThat(draft.needs()
            .tables()).containsOnlyKeys("orders");
        assertThat(getProposalCount()).isEqualTo(1);

        assertRefused(AppErrorType.APP_NEEDS_INVALID, () -> propose(appId, newTable("orders", ordersId)));

        AppDraftDTO withdrawnDraft = propose(appId);

        assertThat(withdrawnDraft.needsAccepted()).isTrue();
        assertThat(withdrawnDraft.proposal()).isNull();
        assertThat(getProposalCount()).isZero();
        assertThat(getAuditEvents(AppAuditEvent.APP_NEEDS_PROPOSAL_DISCARDED)).hasSize(1);
    }

    @Test
    void testProposalWithoutAChangeRefused() {
        long stockId = createDataTable("stock");
        long appId = createAcceptedApp(newStockTable(stockId));

        assertRefused(AppErrorType.APP_NEEDS_INVALID, () -> propose(appId, newStockTable(stockId)));

        assertThat(getProposalCount()).isZero();
    }

    @Test
    void testDiscardedProposalLeavesTheAcceptedNeeds() {
        long stockId = createDataTable("stock");
        long appId = createAcceptedApp(newStockTable(stockId));

        AppNeeds acceptedNeeds = appService.getApp(appId)
            .getNeeds();

        AppDraftDTO draft = propose(appId);

        assertRefused(
            AppErrorType.APP_NEEDS_CHANGED, () -> appDraftFacade.discardProposal(appId, "a".repeat(64)));

        AppDraftDTO discardedDraft = appDraftFacade.discardProposal(appId, draft.needsWithSchemasSha256());

        assertThat(discardedDraft.needs()).isEqualTo(acceptedNeeds);
        assertThat(discardedDraft.needsAccepted()).isTrue();
        assertThat(getProposalCount()).isZero();
        assertThat(getFilledTableIds(appId)).containsExactly(stockId);
        assertRefused(
            AppErrorType.APP_NEEDS_CHANGED,
            () -> appDraftFacade.discardProposal(appId, discardedDraft.needsWithSchemasSha256()));
    }

    @Test
    void testDiscardedFirstProposalLeavesAnAppWithoutNeeds() {
        AppDraftDTO draft = createProposedApp(newStockTable(createDataTable("stock")));

        AppDraftDTO discardedDraft = appDraftFacade.discardProposal(
            draft.appId(), draft.needsWithSchemasSha256());

        assertThat(discardedDraft.needs()).isEqualTo(AppNeeds.empty());
        assertThat(discardedDraft.proposal()).isNull();

        AppDraftDTO secondDraft = propose(draft.appId());

        assertThat(secondDraft.proposal()).isNotNull();
    }

    @Test
    void testNeedsAPersonLeftAreNotOverwritten() {
        long appId = createAcceptedApp(newStockTable(createDataTable("stock")));

        saveUnacceptedNeeds(appId, AppNeeds.empty());

        assertThat(appDraftFacade.getDraft(appId)
            .proposal()).isNull();
        assertRefused(AppErrorType.APP_DRAFT_NOT_ACCEPTED, () -> propose(appId));
    }

    @Test
    void testNeedsSavedByOthersMakeAProposalMeaningless() {
        long appId = createAcceptedApp();

        propose(appId, newStockTable(createDataTable("stock")));

        jdbcTemplate.update(
            "UPDATE app SET needs = (SELECT accepted_needs FROM app WHERE id = ?) WHERE id = ?", appId, appId);

        AppDraftDTO draft = appDraftFacade.getDraft(appId);

        assertThat(draft.proposal()).isNull();
        assertThat(draft.needsAccepted()).isTrue();
        assertThat(getProposalCount()).isEqualTo(1);
    }

    @Test
    void testOutdatedHashesRefused() {
        long stockId = createDataTable("stock");
        long appId = createAcceptedApp(newStockTable(stockId));

        AppDraftDTO draft = appDraftFacade.getDraft(appId);
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);
        String otherHash = "a".repeat(64);

        assertRefused(
            AppErrorType.APP_NEEDS_CHANGED,
            () -> byteChefAppBuilderFacade.proposeNeeds(
                appId, wanted(newNeeds()), otherHash, state.planSha256()));
        assertRefused(
            AppErrorType.APP_NEEDS_CHANGED,
            () -> byteChefAppBuilderFacade.proposeNeeds(
                appId, wanted(newNeeds()), draft.needsWithSchemasSha256(), otherHash));
        assertRefused(
            AppErrorType.APP_NEEDS_CHANGED, () -> appDraftFacade.updateNeeds(appId, AppNeeds.empty(), otherHash));

        assertThat(appDraftFacade.getDraft(appId)).isEqualTo(draft);

        appDraftFacade.updateNeeds(appId, AppNeeds.empty(), draft.needsWithSchemasSha256());

        assertThat(appDraftFacade.getDraft(appId)
            .needs()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testPersonCanChangeTheProposalBeforeAccepting() {
        long stockId = createDataTable("stock");
        long ordersId = createDataTable("orders");
        long appId = createAcceptedApp();

        AppDraftDTO draft = propose(appId, newStockTable(stockId), newTable("orders", ordersId));

        AppNeeds proposedNeeds = draft.needs();

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(), Map.of("stock", proposedNeeds.tables()
                    .get("stock")),
                Map.of(), Map.of()),
            draft.needsWithSchemasSha256());

        assertThat(getFilledTableIds(appId)).containsExactly(stockId);
        assertThat(getProposalCount()).isZero();
    }

    @Test
    void testAcceptingWithoutTheReviewedHashLeavesThePreviewEmpty() {
        long appId = createAcceptedApp();

        AppDraftDTO draft = propose(appId, newStockTable(createDataTable("stock")));

        appDraftFacade.updateNeeds(appId, draft.needs(), NeedsAcceptance.ACCEPT, false);

        App app = appService.getApp(appId);

        assertThat(app.areNeedsAccepted()).isTrue();
        assertThat(getFilledTableIds(appId)).isEmpty();
        assertThat(getProposalCount()).isZero();
    }

    @Test
    void testGoneTableDoesNotStopTheAcceptance() {
        long stockId = createDataTable("stock");
        long ordersId = createDataTable("orders");
        long appId = createAcceptedApp();

        propose(appId, newStockTable(stockId), newTable("orders", ordersId));

        dataTableService.dropTable(ordersId, DEVELOPMENT);

        acceptNeeds(appId);

        App app = appService.getApp(appId);

        assertThat(app.areNeedsAccepted()).isTrue();
        assertThat(getFilledTableIds(appId)).containsExactly(stockId);
    }

    @Test
    void testChangedSchemaOfAWorkflowIsAProposal() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        PlannedWorkflow workflow = new PlannedWorkflow("approve", "Approves", projectWorkflow.getUuidAsString(), null);

        AppDraftDTO draft = byteChefAppBuilderFacade.createProposedApp(
            workspaceId, wanted(newPlan(projectId, List.of(), List.of(workflow))));

        long appId = draft.appId();

        acceptNeeds(appId);

        AppNeeds needs = appService.getApp(appId)
            .getNeeds();

        WorkflowNeed workflowNeed = needs.workflows()
            .get("approve");

        appService.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "approve",
                    new WorkflowNeed(
                        workflowNeed.projectUuid(), workflowNeed.workflowUuid(), EARLIER_SCHEMA, null)),
                Map.of(), Map.of(), Map.of()));

        assertThat(appService.getApp(appId)
            .areNeedsAccepted()).isTrue();

        AppDraftDTO currentDraft = appDraftFacade.getDraft(appId);
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        AppDraftDTO proposedDraft = byteChefAppBuilderFacade.proposeNeeds(
            appId, wanted(new ByteChefAppPlanDTO(null, null, null, null, List.of(), List.of(workflow))),
            currentDraft.needsWithSchemasSha256(), state.planSha256());

        assertThat(proposedDraft.needsAccepted()).isFalse();
        assertThat(proposedDraft.needsSha256()).isEqualTo(currentDraft.needsSha256());
        assertThat(proposedDraft.needsWithSchemasSha256()).isNotEqualTo(currentDraft.needsWithSchemasSha256());

        acceptNeeds(appId);

        assertThat(appService.getApp(appId)
            .areNeedsAccepted()).isTrue();
    }

    @Test
    void testAcceptingUsesTheDeploymentsTheProposalNamed() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        long otherProjectId = createProject("Warehouse");
        ProjectWorkflow otherProjectWorkflow = addCallableWorkflow(otherProjectId, "Notify", CLOSED_SCHEMA);
        long projectDeploymentId = deployProject(projectId);
        long otherProjectDeploymentId = deployProject(otherProjectId);

        AppDraftDTO draft = byteChefAppBuilderFacade.createProposedApp(
            workspaceId,
            new WantedAppNeedsDTO(newPlan(
                projectId, List.of(),
                List.of(
                    new PlannedWorkflow("approve", "Approves", projectWorkflow.getUuidAsString(), null),
                    new PlannedWorkflow(
                        "notify", "Notifies", otherProjectWorkflow.getUuidAsString(), otherProjectDeploymentId))),
                projectDeploymentId));

        acceptNeeds(draft.appId());

        assertThat(getPreview(draft.appId()).getWorkflowProjectDeploymentId()).isEqualTo(projectDeploymentId);

        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(getPreview(draft.appId()).getId());

        assertThat(confirmedNeeds.workflows()
            .get("notify")).extracting(ConfirmedNeeds.Confirmed::fillingId)
                .containsExactly(otherProjectDeploymentId);
    }

    @Test
    void testChatCannotChangeAnAppWhileAProposalWaits() {
        long appId = createAcceptedApp();

        ByteChefAppPlanDTO plan = byteChefAppBuilderFacade.getState(appId)
            .plan();

        propose(appId, newStockTable(createDataTable("stock")));

        assertRefused(
            AppErrorType.APP_DRAFT_NOT_ACCEPTED, () -> updatePlan(appId, withScreens(plan, List.of("Other"))));
        assertRefused(
            AppErrorType.APP_DRAFT_NOT_ACCEPTED, () -> byteChefAppBuilderFacade.deployWorkflows(appId, Map.of()));
    }

    @Test
    void testAppsAcceptedBeforeStayAccepted() {
        long appId = createAcceptedApp(newStockTable(createDataTable("stock")));

        App app = appService.getApp(appId);

        assertThat(app.areNeedsAccepted()).isTrue();
        assertThat(AppNeedRules.hashWithSchemas(app.getNeeds()))
            .isEqualTo(AppNeedRules.hashWithSchemas(app.getAcceptedNeeds()));
    }

    @Test
    void testDeletedAppTakesItsProposalWithIt() {
        AppDraftDTO draft = createProposedApp();

        assertThat(getProposalCount()).isEqualTo(1);

        appFacade.deleteApp(draft.appId());

        assertThat(getProposalCount()).isZero();
    }

    private void acceptNeeds(long appId) {
        AppDraftDTO draft = appDraftFacade.getDraft(appId);

        appDraftFacade.updateNeeds(appId, draft.needs(), draft.needsWithSchemasSha256());
    }

    private static void assertRefused(AppErrorType appErrorType, Runnable runnable) {
        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class, runnable::run);

        assertThat(configurationException).isNotNull();
        assertThat(configurationException.getErrorKey()).isEqualTo(appErrorType.getErrorKey());
    }

    private long createAcceptedApp(PlannedTable... tables) {
        AppDraftDTO draft = createProposedApp(tables);

        acceptNeeds(draft.appId());

        return draft.appId();
    }

    private long createDataTable(String name) {
        return dataTableService.createTable(
            workspaceId, name, "",
            List.of(new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("note", ColumnType.STRING)), DEVELOPMENT);
    }

    private AppDraftDTO createProposedApp(PlannedTable... tables) {
        return byteChefAppBuilderFacade.createProposedApp(
            workspaceId, wanted(newPlan(projectId, List.of(tables), List.of())));
    }

    private List<Long> getFilledTableIds(long appId) {
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(getPreview(appId).getId());

        return confirmedNeeds.tables()
            .values()
            .stream()
            .flatMap(List::stream)
            .map(ConfirmedNeeds.Confirmed::fillingId)
            .toList();
    }

    private long getProposalCount() {
        return getCount("app_needs_proposal");
    }

    private State getPublishState(long appId) {
        return appPublishReviewFacade.review(projectId)
            .stream()
            .filter(appPublishReview -> appPublishReview.appId() == appId)
            .map(AppPublishReviewDTO::state)
            .findFirst()
            .orElseThrow();
    }

    private static ByteChefAppPlanDTO newNeeds(PlannedTable... tables) {
        return new ByteChefAppPlanDTO(null, null, null, null, List.of(tables), List.of());
    }

    private static PlannedTable newStockTable(long dataTableId) {
        return newTable("stock", dataTableId);
    }

    private static PlannedTable newTable(String key, long dataTableId) {
        return new PlannedTable(
            key, dataTableId, null, null, List.of("item"), READ, null, null, null);
    }

    private AppDraftDTO propose(long appId, PlannedTable... tables) {
        AppDraftDTO draft = appDraftFacade.getDraft(appId);
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        return byteChefAppBuilderFacade.proposeNeeds(
            appId, wanted(newNeeds(tables)), draft.needsWithSchemasSha256(), state.planSha256());
    }

    private void saveFirstSource(long appId) {
        byteChefAppSourceFacade.saveSource(appId, SOURCE, null);
    }

    private static WantedAppNeedsDTO wanted(ByteChefAppPlanDTO plan) {
        return new WantedAppNeedsDTO(plan, null);
    }
}
