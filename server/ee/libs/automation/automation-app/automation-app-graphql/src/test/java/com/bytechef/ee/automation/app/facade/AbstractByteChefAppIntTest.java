/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.service.AppBuilderPlanService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
abstract class AbstractByteChefAppIntTest extends AbstractAppProjectIntTest {

    static final String APP_NAME = "Equipment \"requests\"";
    static final String CLOSED_OUTPUT_SCHEMA = """
        {"type": "object", "properties": {"requestId": {"type": "string"}}}""";
    static final long DEVELOPMENT = Environment.DEVELOPMENT.ordinal();
    static final Set<AppDataTableOperation> READ = Set.of(AppDataTableOperation.READ);
    static final Set<AppDataTableOperation> READ_AND_CREATE = Set.of(
        AppDataTableOperation.READ, AppDataTableOperation.CREATE);

    @MockitoSpyBean
    AppBuilderPlanService appBuilderPlanService;

    @Autowired
    AppNeedFillings appNeedFillings;

    @Autowired
    AppPreviewFacade appPreviewFacade;

    @Autowired
    ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    ProjectDeploymentFacade projectDeploymentFacade;

    @MockitoSpyBean
    ProjectOwnershipService projectOwnershipService;

    void assertDeployRefused(long appId, Map<String, String> workflowUuids, String... messageParts) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class, () -> byteChefAppBuilderFacade.deployWorkflows(appId, workflowUuids));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException.getMessage()).contains(messageParts);
        assertThat(byteChefAppBuilderFacade.getState(appId)).isEqualTo(state);
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(
            getAppBuilderPlan(appId).isPlanDeploymentDone() ? 1 : 0);
    }

    void assertOpenPlanSteps(long appId, boolean planPublishOpen, boolean planDeploymentOpen) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        assertThat(state.planPublishOpen()).isEqualTo(planPublishOpen);
        assertThat(state.planDeploymentOpen()).isEqualTo(planDeploymentOpen);
        assertOpenPlanSteps(reviewChangedPlan(appId, state.plan()), planPublishOpen, planDeploymentOpen);
    }

    static void assertOpenPlanSteps(
        ByteChefAppPlanReviewDTO review, boolean planPublishOpen, boolean planDeploymentOpen) {

        assertThat(review.planPublishOpen()).isEqualTo(planPublishOpen);
        assertThat(review.planDeploymentOpen()).isEqualTo(planDeploymentOpen);
    }

    void assertProblem(ByteChefAppPlanDTO plan, String... problemParts) {
        assertThat(getProblem(plan)).contains(problemParts);
    }

    void assertUnchangedPlanChangesNothing(long appId) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);
        App app = appService.getApp(appId);
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(state.previewInstanceId());
        AppInstance preview = getPreview(appId);
        long dataTableCount = getCount("data_table");
        Set<String> knownWorkflowUuids = getKnownWorkflowUuids(state);
        List<AppPublishReviewDTO> publishReviews = appPublishReviewFacade.review(state.projectId());

        ByteChefAppPlanDTO plan = JsonUtils.read(JsonUtils.write(state.plan()), ByteChefAppPlanDTO.class);

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(appId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).isEmpty();
        assertThat(updatePlan(appId, plan)).isEqualTo(state);

        ByteChefAppBuilderStateDTO unchangedState = byteChefAppBuilderFacade.getState(appId);

        assertThat(unchangedState).isEqualTo(state);

        App unchangedApp = appService.getApp(appId);

        assertThat(AppNeedRules.hashWithSchemas(unchangedApp.getAcceptedNeeds()))
            .isEqualTo(AppNeedRules.hashWithSchemas(app.getAcceptedNeeds()));
        assertThat(unchangedApp.getAcceptedNeeds()).isEqualTo(app.getAcceptedNeeds());
        assertThat(unchangedApp.areNeedsAccepted()).isTrue();
        assertThat(unchangedApp.getName()).isEqualTo(app.getName());
        assertThat(unchangedApp.getDescription()).isEqualTo(app.getDescription());
        assertThat(unchangedApp.getAcceptedSourceHash()).isEqualTo(app.getAcceptedSourceHash());
        assertThat(appNeedFillings.getConfirmedNeeds(state.previewInstanceId())).isEqualTo(confirmedNeeds);
        assertThat(getPreview(appId).getWorkflowProjectDeploymentId())
            .isEqualTo(preview.getWorkflowProjectDeploymentId());
        assertThat(getCount("data_table")).isEqualTo(dataTableCount);
        assertThat(getKnownWorkflowUuids(unchangedState)).isEqualTo(knownWorkflowUuids);
        assertThat(appPublishReviewFacade.review(state.projectId())).isEqualTo(publishReviews);
    }

    ByteChefAppBuilderStateDTO createAppWithNewWorkflow() {
        return byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(), List.of(newWorkflow("approve"))));
    }

    long deployProject(long deployedProjectId) {
        return deployVersion(deployedProjectId, projectFacade.publishProject(deployedProjectId, null, false) - 1);
    }

    long deployVersion(long deployedProjectId, int projectVersion) {
        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            deployedProjectId, projectVersion, Environment.DEVELOPMENT, "Development", null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        jdbcTemplate.update("UPDATE project_deployment SET enabled = TRUE WHERE id = ?", projectDeploymentId);
        jdbcTemplate.update(
            "UPDATE project_deployment_workflow SET enabled = TRUE WHERE project_deployment_id = ?",
            projectDeploymentId);

        return projectDeploymentId;
    }

    void fillNeeds(long appId, AppNeeds needs, AppNeedChoices choices) {
        appDraftFacade.updateNeeds(appId, needs);
        appPreviewFacade.getPreview(appId);

        AppInstance preview = getPreview(appId);

        appPreviewFacade.setChoices(appId, choices, preview.getWorkflowProjectDeploymentId());
    }

    AppBuilderPlan getAppBuilderPlan(long appId) {
        Optional<AppBuilderPlan> appBuilderPlan = appBuilderPlanService.fetchAppBuilderPlan(appId);

        return appBuilderPlan.orElseThrow();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    long getCount(String tableName) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Long.class);

        return count == null ? 0 : count;
    }

    Set<String> getKnownWorkflowUuids(ByteChefAppBuilderStateDTO state) {
        Optional<AppBuilderPlan> appBuilderPlan = appBuilderPlanService.fetchAppBuilderPlan(state.appId());

        if (appBuilderPlan.isPresent()) {
            return Set.copyOf(
                appBuilderPlan.get()
                    .getKnownWorkflowUuids());
        }

        return state.plan()
            .workflows()
            .stream()
            .filter(workflow -> workflow.projectDeploymentId() == null)
            .map(PlannedWorkflow::workflowUuid)
            .collect(Collectors.toSet());
    }

    AppInstance getPreview(long appId) {
        Optional<AppInstance> preview = appInstanceService.fetchPreview(appId);

        return preview.orElseThrow();
    }

    String getProblem(ByteChefAppPlanDTO plan) {
        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        List<String> problems = review.problems();

        assertThat(problems).hasSize(1);

        return problems.getFirst();
    }

    long getPublishedVersionCount(long publishedProjectId) {
        Project project = projectService.getProject(publishedProjectId);

        return project.getProjectVersions()
            .stream()
            .filter(projectVersion -> projectVersion.getStatus() == ProjectVersion.Status.PUBLISHED)
            .count();
    }

    void hideProject(long hiddenProjectId) {
        jdbcTemplate.update(
            "UPDATE project SET visibility = ?, created_by = 'owner' WHERE id = ?",
            ResourceVisibility.PRIVATE.ordinal(), hiddenProjectId);
    }

    ByteChefAppPlanReviewDTO reviewChangedPlan(long appId, ByteChefAppPlanDTO plan) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        return byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, appId, plan, state.planSha256());
    }

    ByteChefAppBuilderStateDTO updatePlan(long appId, ByteChefAppPlanDTO plan) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        return byteChefAppBuilderFacade.updatePlan(appId, plan, state.planSha256());
    }

    static void runAsUser(String login, Runnable runnable) {
        SecurityContext previousSecurityContext = SecurityContextHolder.getContext();

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                login, "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.USER))));

        SecurityContextHolder.setContext(securityContext);

        try {
            runnable.run();
        } finally {
            SecurityContextHolder.setContext(previousSecurityContext);
        }
    }

    static ByteChefAppPlanDTO newPlan(
        @Nullable Long projectId, List<PlannedTable> tables, List<PlannedWorkflow> workflows) {

        return new ByteChefAppPlanDTO(
            APP_NAME, "Ask for equipment", projectId, List.of("My requests"), tables, workflows);
    }

    static PlannedWorkflow newWorkflow(String key) {
        return new PlannedWorkflow(key, "Approves a request and tells the requester", null, null);
    }

    record DeployedWorkflow(long projectId, long projectDeploymentId, String workflowUuid) {

        PlannedWorkflow toPlannedWorkflow(String key) {
            return new PlannedWorkflow(key, "Tells the warehouse", workflowUuid, projectDeploymentId);
        }
    }
}
