/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.projectDeploymentWorkflow;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.ChangedMapping;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.Mapping;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.MappingPlan;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.NewMapping;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectDeploymentPromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class ProjectWorkflowMappingReconcilerIntTest {

    private static final Map<String, ?> GET_ORDERS_PARAMETERS = Map.of("toolName", "getOrders");
    private static final String PROJECT_NAME = "Billing";

    @Autowired
    private ProjectDeploymentPromotionIntTestFixture fixture;

    @Autowired
    private ProjectWorkflowMappingReconciler projectWorkflowMappingReconciler;

    private String droppedWorkflowUuid;
    private String keptSourceWorkflowId;
    private String keptWorkflowUuid;
    private long projectId;
    private ProjectDeployment source;
    private long sourceKeptProjectDeploymentWorkflowId;

    @BeforeEach
    void beforeEach() {
        long workspaceId = fixture.setUp();

        projectId = fixture.createProject(workspaceId, PROJECT_NAME);

        fixture.addWorkflow(projectId, "Kept");
        fixture.addWorkflow(projectId, "Dropped");
        fixture.publish(projectId, "v1");
        fixture.deleteWorkflow(fixture.workflowId(projectId, 2, "Dropped"));
        fixture.publish(projectId, "v2");

        keptSourceWorkflowId = fixture.workflowId(projectId, 2, "Kept");
        keptWorkflowUuid = fixture.workflowUuid(keptSourceWorkflowId);
        droppedWorkflowUuid = fixture.workflowUuid(fixture.workflowId(projectId, 1, "Dropped"));

        source = fixture.createProjectDeployment(
            projectId, 2, Environment.DEVELOPMENT, "source",
            List.of(projectDeploymentWorkflow(keptSourceWorkflowId, false, Map.of(), List.of())));

        sourceKeptProjectDeploymentWorkflowId = deploymentWorkflowId(source, keptSourceWorkflowId);
    }

    @AfterEach
    void afterEach() {
        fixture.tearDown();
    }

    @Test
    void testDeleteStaleMappingsKeepsMappingsWhoseWorkflowTheSourceStillExposes() {
        ProjectDeployment target = createTarget("Kept");

        long targetKeptId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Kept"));

        assertThat(deletedMappingIds(target, List.of(new Mapping(320L, targetKeptId, Map.of())))).isEmpty();
    }

    @Test
    void testDeleteStaleMappingsDeletesMappingsWhoseWorkflowTheSourceNoLongerExposes() {
        ProjectDeployment target = createTarget("Kept", "Dropped");

        long targetKeptId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Kept"));
        long targetDroppedId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Dropped"));

        assertThat(
            deletedMappingIds(
                target,
                List.of(new Mapping(320L, targetKeptId, Map.of()), new Mapping(321L, targetDroppedId, Map.of()))))
                    .containsExactly(321L);
    }

    @Test
    void testDeleteStaleMappingsDeletesMappingsWhoseWorkflowIsAbsentFromTheTargetVersion() {
        ProjectDeployment initialTarget = createTarget("Kept");

        long targetKeptId = deploymentWorkflowId(initialTarget, fixture.workflowId(projectId, 1, "Kept"));

        fixture.changeProjectVersion(getId(initialTarget), 2);

        ProjectDeployment target = fixture.getProjectDeployment(getId(initialTarget));

        assertThat(deletedMappingIds(target, List.of(new Mapping(320L, targetKeptId, Map.of()))))
            .containsExactly(320L);
    }

    @Test
    void testDeleteStaleMappingsDeletesMappingsPointingAtNoDeploymentWorkflowAtAll() {
        ProjectDeployment target = createTarget();

        assertThat(deletedMappingIds(target, List.of(new Mapping(320L, Long.MAX_VALUE, Map.of()))))
            .containsExactly(320L);
    }

    @Test
    void testPlanMappingsOverwritesParametersOfAnExistingMappingThatDiffer() {
        ProjectDeployment target = createTarget("Kept");

        long targetKeptId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Kept"));

        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            source, target, List.of(new Mapping(320L, targetKeptId, Map.of())),
            Map.of(sourceKeptProjectDeploymentWorkflowId, GET_ORDERS_PARAMETERS));

        Map<Long, Map<String, ?>> updatedParameters = new LinkedHashMap<>();

        projectWorkflowMappingReconciler.syncMappings(
            mappingPlan, Map.of(sourceKeptProjectDeploymentWorkflowId, targetKeptId),
            projectDeploymentWorkflowId -> {
                throw new AssertionError("no mapping should be created");
            },
            updatedParameters::put);

        assertThat(updatedParameters).containsExactly(Map.entry(320L, GET_ORDERS_PARAMETERS));
        assertThat(mappingPlan.changedMappings())
            .containsExactly(new ChangedMapping(320L, keptWorkflowUuid, keptSourceWorkflowId, GET_ORDERS_PARAMETERS));
    }

    @Test
    void testPlanMappingsLeavesAnExistingMappingWithEqualParametersAlone() {
        ProjectDeployment target = createTarget("Kept");

        long targetKeptId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Kept"));

        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            source, target, List.of(new Mapping(320L, targetKeptId, GET_ORDERS_PARAMETERS)),
            Map.of(sourceKeptProjectDeploymentWorkflowId, GET_ORDERS_PARAMETERS));

        assertThat(mappingPlan.staleMappings()).isEmpty();
        assertThat(mappingPlan.newMappings()).isEmpty();
        assertThat(mappingPlan.changedMappings()).isEmpty();
    }

    @Test
    void testPlanMappingsCreatesAMappingTheTargetDoesNotHaveYet() {
        ProjectDeployment target = createTarget("Kept");

        long targetKeptId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Kept"));

        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            source, target, List.of(), Map.of(sourceKeptProjectDeploymentWorkflowId, GET_ORDERS_PARAMETERS));

        List<Long> createdForProjectDeploymentWorkflowIds = new ArrayList<>();
        Map<Long, Map<String, ?>> updatedParameters = new LinkedHashMap<>();

        projectWorkflowMappingReconciler.syncMappings(
            mappingPlan, Map.of(sourceKeptProjectDeploymentWorkflowId, targetKeptId),
            projectDeploymentWorkflowId -> {
                createdForProjectDeploymentWorkflowIds.add(projectDeploymentWorkflowId);

                return 999L;
            },
            updatedParameters::put);

        assertThat(createdForProjectDeploymentWorkflowIds).containsExactly(targetKeptId);
        assertThat(updatedParameters).containsExactly(Map.entry(999L, GET_ORDERS_PARAMETERS));
    }

    @Test
    void testPlanMappingsCreatesEveryMappingForANewTarget() {
        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            source, null, List.of(), Map.of(sourceKeptProjectDeploymentWorkflowId, GET_ORDERS_PARAMETERS));

        assertThat(mappingPlan.newMappings())
            .containsExactly(
                new NewMapping(
                    sourceKeptProjectDeploymentWorkflowId, keptWorkflowUuid, keptSourceWorkflowId,
                    GET_ORDERS_PARAMETERS));
    }

    @Test
    void testSyncMappingsSkipsASourceMappingWithNoTargetCounterpart() {
        ProjectDeployment target = createTarget("Kept");

        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            source, target, List.of(), Map.of(sourceKeptProjectDeploymentWorkflowId, GET_ORDERS_PARAMETERS));

        Map<Long, Map<String, ?>> updatedParameters = new LinkedHashMap<>();

        projectWorkflowMappingReconciler.syncMappings(
            mappingPlan, Map.of(),
            projectDeploymentWorkflowId -> {
                throw new AssertionError("no mapping should be created");
            },
            updatedParameters::put);

        assertThat(updatedParameters).isEmpty();
    }

    @Test
    void testPlanMappingsSkipsASourceMappingWhoseWorkflowIsNotInTheSourceVersion() {
        ProjectDeployment target = createTarget("Kept");

        long targetKeptId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Kept"));

        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            source, target, List.of(),
            Map.of(sourceKeptProjectDeploymentWorkflowId, Map.of(), targetKeptId, Map.of("toolName", "unknown")));

        assertThat(mappingPlan.newMappings())
            .extracting(NewMapping::sourceProjectDeploymentWorkflowId)
            .containsExactly(sourceKeptProjectDeploymentWorkflowId);
    }

    @Test
    void testPredictChangesListsCreatesUpdatesAndDestructiveDeletes() {
        ProjectDeployment target = createTarget("Kept", "Dropped");

        long targetKeptId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Kept"));
        long targetDroppedId = deploymentWorkflowId(target, fixture.workflowId(projectId, 1, "Dropped"));

        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            source, target,
            List.of(new Mapping(320L, targetKeptId, Map.of()), new Mapping(321L, targetDroppedId, Map.of())),
            Map.of(sourceKeptProjectDeploymentWorkflowId, GET_ORDERS_PARAMETERS));

        assertThat(projectWorkflowMappingReconciler.predictChanges(mappingPlan, PROJECT_NAME))
            .containsExactly(
                new PromotionChange(
                    Kind.UPDATE, "EXPOSED_WORKFLOW", keptWorkflowUuid, PROJECT_NAME, "Kept", null, false),
                new PromotionChange(
                    Kind.DELETE, "EXPOSED_WORKFLOW", droppedWorkflowUuid, PROJECT_NAME, "Dropped", null, true));
    }

    private ProjectDeployment createTarget(String... workflowLabels) {
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = new ArrayList<>();

        for (String workflowLabel : workflowLabels) {
            projectDeploymentWorkflows.add(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, 1, workflowLabel), false, Map.of(), List.of()));
        }

        return fixture.createProjectDeployment(
            projectId, 1, Environment.STAGING, "target", projectDeploymentWorkflows);
    }

    private List<Long> deletedMappingIds(ProjectDeployment target, List<Mapping> mappings) {
        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(source, target, mappings, Map.of());

        List<Long> deletedMappingIds = new ArrayList<>();

        projectWorkflowMappingReconciler.deleteStaleMappings(mappingPlan, deletedMappingIds::add);

        return deletedMappingIds;
    }

    private long deploymentWorkflowId(ProjectDeployment projectDeployment, String workflowId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            fixture.getProjectDeploymentWorkflow(getId(projectDeployment), workflowId);

        return Objects.requireNonNull(projectDeploymentWorkflow.getId(), "id");
    }

    private static long getId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getId(), "id");
    }
}
