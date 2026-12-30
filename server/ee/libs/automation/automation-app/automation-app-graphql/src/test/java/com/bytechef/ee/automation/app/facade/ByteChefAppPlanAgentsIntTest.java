/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlannedAgentReview;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO.Outcome;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import({
    ByteChefAppBuilderFacadeIntTest.DataTableConfiguration.class, PostgreSQLContainerConfiguration.class
})
class ByteChefAppPlanAgentsIntTest extends AbstractByteChefAppIntTest {

    @Autowired
    private AppAgentAbilitiesReader appAgentAbilitiesReader;

    @BeforeEach
    void stubAgentAbilities() {
        when(appAgentAbilitiesReader.fetchPublishedWorkflowId(any(), anyString())).thenReturn(Optional.of("published"));
        when(appAgentAbilitiesReader.read(anyLong(), anyString(), any(), any()))
            .thenAnswer(invocation -> newAbilities(invocation.getArgument(2)));
    }

    @Test
    void testCreateAppWithAgents() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        String agentUuid = ownAgent.getUuidAsString();

        ByteChefAppPlanDTO plan = newAgentPlan(
            projectId, new PlannedAgent("helper", agentUuid.toUpperCase(), null),
            deployedAgent.toPlannedAgent("sales"));

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.agents()).extracting(PlannedAgentReview::key, PlannedAgentReview::abilities)
            .containsExactly(
                tuple("helper", newAbilities(Source.DRAFT)), tuple("sales", newAbilities(Source.DEPLOYED)));
        assertThat(review.agents()).extracting(PlannedAgentReview::projectName)
            .containsExactly(getProjectName(projectId), getProjectName(deployedAgent.projectId()));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        App app = appService.getApp(state.appId());

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        assertThat(app.areNeedsAccepted()).isTrue();
        assertThat(acceptedNeeds.agents()).isEqualTo(
            Map.of(
                "helper", new AgentNeed(getProjectUuid(projectId), agentUuid, "Order helper"), "sales",
                new AgentNeed(
                    getProjectUuid(deployedAgent.projectId()), deployedAgent.workflowUuid(), "Sales helper")));
        assertThat(state.missingNeeds()).isEmpty();
        assertThat(state.plan()
            .agents()).containsExactly(
                new PlannedAgent("helper", agentUuid, null), deployedAgent.toPlannedAgent("sales"));
        assertThat(state.neededAgents()).containsExactly(
            new NeededAgent("helper", newAbilities(Source.DRAFT)),
            new NeededAgent("sales", newAbilities(Source.DEPLOYED)));

        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testAgentThatCannotBePlannedIsRefused() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        ProjectWorkflow workflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        String agentUuid = ownAgent.getUuidAsString();
        String workflowUuid = workflow.getUuidAsString();

        assertProblem(
            newAgentPlan(null, new PlannedAgent("helper", agentUuid, null)), "Agent 'helper': the agent " + agentUuid,
            "cannot be in the new project", "projectDeploymentId");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("helper", workflowUuid, null)), "Agent 'helper'",
            "there is no such agent in the project");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("helper", deployedAgent.workflowUuid(), null)),
            "there is no such agent in the project");
        assertProblem(
            newAgentPlan(deployedAgent.projectId(), deployedAgent.toPlannedAgent("sales")),
            "belongs to the app's own project. Plan it without projectDeploymentId");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("sales", agentUuid, deployedAgent.projectDeploymentId())),
            "Agent 'sales'", "cannot run the agent 'sales'");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("1", agentUuid, null)), "Agent '1'", "Agent key must match");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("helper", agentUuid, null), new PlannedAgent(
                "helper", agentUuid, null)),
            "Agent 'helper': the key is planned more than once");

        for (Long projectDeploymentId : Arrays.asList(null, deployedAgent.projectDeploymentId())) {
            assertProblem(
                newAgentPlan(projectId, new PlannedAgent("helper", "no-uuid", projectDeploymentId)),
                "Agent 'helper': 'no-uuid' is not a workflowUuid");
        }

        hideProject(deployedAgent.projectId());

        runAsUser(
            "colleague",
            () -> assertProblem(
                newAgentPlan(projectId, deployedAgent.toPlannedAgent("sales")),
                "of a project whose agents you can see"));
    }

    @Test
    void testNewWorkflowThatIsAnAgentIsRefused() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        DeployedWorkflow deployedAgent = deployCallableAgent();

        String agentUuid = ownAgent.getUuidAsString();

        assertProblem(
            newPlan(projectId, List.of(), List.of(new PlannedWorkflow("approve", null, agentUuid, null))),
            "the workflow " + agentUuid + " is an agent. Plan it under agents");
        assertProblem(
            newPlan(projectId, List.of(), List.of(deployedAgent.toPlannedWorkflow("notify"))),
            "the workflow " + deployedAgent.workflowUuid() + " is an agent. Plan it under agents");

        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        String builtAgentUuid = addAgent(state.projectId(), "Approver").getUuidAsString();

        assertDeployRefused(
            state.appId(), Map.of("approve", builtAgentUuid),
            "the workflow " + builtAgentUuid + " is an agent. Plan it under agents");
    }

    @Test
    void testStoredWorkflowThatIsAnAgentStays() {
        DeployedWorkflow deployedAgent = deployCallableAgent();
        long appId = createByteChefApp("By hand");

        fillNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "notify",
                    new WorkflowNeed(
                        getProjectUuid(deployedAgent.projectId()), deployedAgent.workflowUuid(), null, null)),
                Map.of(), Map.of(), Map.of()),
            new AppNeedChoices(
                Map.of(), Map.of(), Map.of("notify", deployedAgent.projectDeploymentId()), Map.of()));
        acceptDraft(appId);

        assertUnchangedPlanChangesNothing(appId);
    }

    @Test
    void testPlanAddsRemovesAndRedeploysAgents() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        DeployedAgent deployedAgent = deployAgent("Sales helper");
        PlannedAgent plannedAgent = new PlannedAgent("helper", ownAgent.getUuidAsString(), null);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, newAgentPlan(projectId));

        long appId = state.appId();

        ByteChefAppPlanDTO addingPlan = withAgents(
            state.plan(), plannedAgent, deployedAgent.toPlannedAgent("sales"));

        ByteChefAppPlanReviewDTO addingReview = reviewChangedPlan(appId, addingPlan);

        assertThat(addingReview.problems()).isEmpty();
        assertThat(addingReview.changes()).isEmpty();

        updatePlan(appId, addingPlan);

        Long confirmedProjectDeploymentId = jdbcTemplate.queryForObject(
            "SELECT project_deployment_id FROM app_agent WHERE agent_key = 'sales'", Long.class);

        assertThat(confirmedProjectDeploymentId).isEqualTo(deployedAgent.projectDeploymentId());

        long otherProjectDeploymentId = deployVersion(deployedAgent.projectId(), 1);

        ByteChefAppPlanDTO changedPlan = withAgents(
            state.plan(), new PlannedAgent("sales", deployedAgent.workflowUuid(), otherProjectDeploymentId));

        assertThat(reviewChangedPlan(appId, changedPlan).changes()).containsExactly(
            "The app no longer uses the agent 'Order helper' as 'helper'",
            "The app uses the agent 'Sales helper' as 'sales' through another deployment");

        ByteChefAppBuilderStateDTO changedState = updatePlan(appId, changedPlan);

        assertThat(changedState.plan()
            .agents()).isEqualTo(changedPlan.agents());
        assertThat(changedState.missingNeeds()).isEmpty();
    }

    @Test
    void testPlanKeepsAHiddenAgent() {
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newAgentPlan(projectId, deployedAgent.toPlannedAgent("sales")));

        long appId = state.appId();

        jdbcTemplate.update("DELETE FROM app_agent");

        ByteChefAppBuilderStateDTO hiddenState = byteChefAppBuilderFacade.getState(appId);

        ByteChefAppPlanDTO hiddenPlan = hiddenState.plan();

        assertThat(hiddenPlan.agents()).isEmpty();
        assertThat(hiddenState.missingNeeds()).containsExactly("agent sales");
        assertThat(hiddenState.neededAgents()).containsExactly(
            new NeededAgent("sales", newAbilities(Source.PUBLISHED)));

        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(
            appId, withAgents(hiddenPlan, new PlannedAgent("sales", ownAgent.getUuidAsString(), null)));

        assertThat(review.problems()).hasSize(1);
        assertThat(review.problems()
            .getFirst()).contains("already uses the key 'sales'");

        updatePlan(appId, withAgents(hiddenPlan, new PlannedAgent("helper", ownAgent.getUuidAsString(), null)));

        App app = appService.getApp(appId);

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        assertThat(acceptedNeeds.agents()).containsOnlyKeys("helper", "sales");
    }

    @Test
    void testAgentOfAProjectTheCallerCannotSeeStaysButShowsNoTools() {
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newAgentPlan(projectId, deployedAgent.toPlannedAgent("sales")));

        long appId = state.appId();

        hideProject(deployedAgent.projectId());

        runAsUser("colleague", () -> {
            ByteChefAppBuilderStateDTO colleagueState = byteChefAppBuilderFacade.getState(appId);

            assertThat(colleagueState.neededAgents()).containsExactly(
                new NeededAgent("sales", AppAgentAbilitiesDTO.hidden("Sales helper")));
            assertThat(reviewChangedPlan(appId, colleagueState.plan()).agents()).containsExactly(
                new PlannedAgentReview("sales", null, AppAgentAbilitiesDTO.hidden("Sales helper")));
            assertUnchangedPlanChangesNothing(appId);
        });
    }

    @Test
    void testAgentCreatedMeanwhileDoesNotFillThePlannedWorkflow() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        assertOpenPlanSteps(state.appId(), true, true);

        addAgent(state.projectId(), "Approver");

        assertOpenPlanSteps(state.appId(), false, false);
    }

    @Test
    void testOwnAgentIsDeployedWithThePlannedWorkflow() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String agentUuid = addAgent(state.projectId(), "Order helper").getUuidAsString();

        ByteChefAppBuilderStateDTO changedState = updatePlan(
            state.appId(), withAgents(state.plan(), new PlannedAgent("helper", agentUuid, null)));

        assertOpenPlanSteps(state.appId(), true, true);
        assertThat(changedState.missingNeeds()).isEmpty();

        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", workflowUuid));

        assertThat(deployment.message()).isNull();
        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);

        Long projectDeploymentId = getPreview(state.appId()).getWorkflowProjectDeploymentId();

        assertThat(projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, agentUuid)).isPresent();
        assertThat(deployment.state()
            .neededAgents()).containsExactly(new NeededAgent("helper", newAbilities(Source.DEPLOYED)));
    }

    @Test
    void testDeletedOwnAgentIsMissingAndStopsTheDeployment() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow ownAgent = addAgent(state.projectId(), "Order helper");

        String agentUuid = ownAgent.getUuidAsString();

        updatePlan(state.appId(), withAgents(state.plan(), new PlannedAgent("helper", agentUuid, null)));

        jdbcTemplate.update("DELETE FROM project_workflow WHERE id = ?", ownAgent.getId());

        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.getState(state.appId());

        assertThat(changedState.missingNeeds()).containsExactly("agent helper");
        assertThat(changedState.neededAgents()).containsExactly(
            new NeededAgent("helper", AppAgentAbilitiesDTO.unavailable("Order helper")));
        assertDeployRefused(
            state.appId(), Map.of("approve", workflowUuid), "Agent 'helper'", "there is no such agent in the project");
    }

    private DeployedAgent deployAgent(String title) {
        long agentProjectId = createProject(title);
        String workflowUuid = addAgent(agentProjectId, title).getUuidAsString();

        return new DeployedAgent(agentProjectId, deployProject(agentProjectId), workflowUuid);
    }

    private DeployedWorkflow deployCallableAgent() {
        long agentProjectId = createProject("Callable agents");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(agentProjectId, "Notify", CLOSED_SCHEMA);

        jdbcTemplate.update(
            "UPDATE project_workflow SET type = ? WHERE id = ?", ProjectWorkflowType.AI_AGENT.ordinal(),
            projectWorkflow.getId());

        return new DeployedWorkflow(
            agentProjectId, deployProject(agentProjectId), projectWorkflow.getUuidAsString());
    }

    private String getProjectName(long namedProjectId) {
        return projectService.getProject(namedProjectId)
            .getName();
    }

    private static AppAgentAbilitiesDTO newAbilities(Source source) {
        return new AppAgentAbilitiesDTO(State.AVAILABLE, source, "Helper", true, false, false, true, List.of());
    }

    private static ByteChefAppPlanDTO newAgentPlan(@Nullable Long projectId, PlannedAgent... agents) {
        return new ByteChefAppPlanDTO(
            APP_NAME, "Ask for equipment", projectId, List.of("My requests"), List.of(), List.of(), List.of(agents));
    }

    private static ByteChefAppPlanDTO withAgents(ByteChefAppPlanDTO plan, PlannedAgent... agents) {
        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), plan.tables(), plan.workflows(),
            List.of(agents));
    }

    private record DeployedAgent(long projectId, long projectDeploymentId, String workflowUuid) {

        PlannedAgent toPlannedAgent(String key) {
            return new PlannedAgent(key, workflowUuid, projectDeploymentId);
        }
    }
}
