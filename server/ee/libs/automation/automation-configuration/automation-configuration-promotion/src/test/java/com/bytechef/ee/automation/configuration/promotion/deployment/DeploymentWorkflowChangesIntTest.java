/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.projectDeploymentWorkflow;
import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.workflowDefinition;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.exception.WorkflowErrorType;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.HashMap;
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
class DeploymentWorkflowChangesIntTest {

    private static final String PROJECT_NAME = "Billing";

    @Autowired
    private DeploymentWorkflowChanges deploymentWorkflowChanges;

    @Autowired
    private ProjectDeploymentPromotionIntTestFixture fixture;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    private long projectId;

    @BeforeEach
    void beforeEach() {
        long workspaceId = fixture.setUp();

        projectId = fixture.createProject(workspaceId, PROJECT_NAME);
    }

    @AfterEach
    void afterEach() {
        fixture.tearDown();
    }

    @Test
    void testNewTargetYieldsOnlyCreates() {
        String ordersUuid = addHttpWorkflow("Orders", "https://orders.example");
        String invoicesUuid = addHttpWorkflow("Invoices", "https://invoices.example");

        fixture.publish(projectId, "v1");

        ProjectDeployment source = createDeployment(Environment.DEVELOPMENT, 1, ordersUuid, invoicesUuid);

        assertThat(predict(source, null))
            .containsExactlyInAnyOrder(
                new PromotionChange(Kind.CREATE, "DEPLOYMENT_WORKFLOW", ordersUuid, PROJECT_NAME, "Orders", null,
                    false),
                new PromotionChange(
                    Kind.CREATE, "DEPLOYMENT_WORKFLOW", invoicesUuid, PROJECT_NAME, "Invoices", null, false));
    }

    @Test
    void testUnchangedWorkflowYieldsNothing() {
        String ordersUuid = addHttpWorkflow("Orders", "https://orders.example");

        fixture.publish(projectId, "v1");
        fixture.publish(projectId, "v2");

        ProjectDeployment source = createDeployment(Environment.DEVELOPMENT, 2, ordersUuid);
        ProjectDeployment target = createDeployment(Environment.STAGING, 1, ordersUuid);

        assertThat(predict(source, target)).isEmpty();
    }

    @Test
    void testChangedDefinitionYieldsUpdate() {
        String ordersUuid = addHttpWorkflow("Orders", "https://orders.example");

        fixture.publish(projectId, "v1");
        fixture.updateWorkflowDefinition(
            fixture.workflowIdByUuid(projectId, 2, ordersUuid), httpWorkflowDefinition("Orders",
                "https://orders-v2.example"));
        fixture.publish(projectId, "v2");

        ProjectDeployment source = createDeployment(Environment.DEVELOPMENT, 2, ordersUuid);
        ProjectDeployment target = createDeployment(Environment.STAGING, 1, ordersUuid);

        assertThat(predict(source, target))
            .containsExactly(
                new PromotionChange(Kind.UPDATE, "DEPLOYMENT_WORKFLOW", ordersUuid, PROJECT_NAME, "Orders", null,
                    false));
    }

    @Test
    void testTargetWorkflowMissingFromSourceYieldsDestructiveDelete() {
        String ordersUuid = addHttpWorkflow("Orders", "https://orders.example");
        String invoicesUuid = addHttpWorkflow("Invoices", "https://invoices.example");

        fixture.publish(projectId, "v1");

        ProjectDeployment source = createDeployment(Environment.DEVELOPMENT, 1, ordersUuid);
        ProjectDeployment target = createDeployment(Environment.STAGING, 1, ordersUuid, invoicesUuid);

        assertThat(predict(source, target))
            .containsExactly(
                new PromotionChange(
                    Kind.DELETE, "DEPLOYMENT_WORKFLOW", invoicesUuid, PROJECT_NAME, "Invoices", null, true));
    }

    @Test
    void testSkippedSourceWorkflowYieldsDelete() {
        String ordersUuid = addHttpWorkflow("Orders", "https://orders.example");
        String invoicesUuid = addHttpWorkflow("Invoices", "https://invoices.example");

        fixture.publish(projectId, "v1");
        fixture.deleteWorkflow(fixture.workflowIdByUuid(projectId, 2, invoicesUuid));
        fixture.publish(projectId, "v2");

        ProjectDeployment source = createDeployment(Environment.DEVELOPMENT, 2, ordersUuid);

        fixture.createProjectDeploymentWorkflow(
            getId(source), fixture.workflowIdByUuid(projectId, 1, invoicesUuid), false, Map.of(), List.of());

        ProjectDeployment target = createDeployment(Environment.STAGING, 1, ordersUuid, invoicesUuid);

        assertThat(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(getId(source))).hasSize(2);
        assertThat(predict(source, target))
            .containsExactly(
                new PromotionChange(
                    Kind.DELETE, "DEPLOYMENT_WORKFLOW", invoicesUuid, PROJECT_NAME, "Invoices", null, true));
    }

    @Test
    void testSameLabelDifferentUuidsAreSeparateChanges() {
        String ordersUuid = addHttpWorkflow("Orders", "https://orders.example");
        String oldOrdersUuid = addHttpWorkflow("Orders", "https://orders-old.example");

        fixture.publish(projectId, "v1");
        fixture.deleteWorkflow(fixture.workflowIdByUuid(projectId, 2, oldOrdersUuid));

        String ordersCopyUuid = addHttpWorkflow("Orders", "https://orders-copy.example");

        fixture.publish(projectId, "v2");

        ProjectDeployment source = createDeployment(Environment.DEVELOPMENT, 2, ordersUuid, ordersCopyUuid);
        ProjectDeployment target = createDeployment(Environment.STAGING, 1, ordersUuid, oldOrdersUuid);

        assertThat(predict(source, target))
            .containsExactly(
                new PromotionChange(
                    Kind.CREATE, "DEPLOYMENT_WORKFLOW", ordersCopyUuid, PROJECT_NAME, "Orders", null, false),
                new PromotionChange(
                    Kind.DELETE, "DEPLOYMENT_WORKFLOW", oldOrdersUuid, PROJECT_NAME, "Orders", null, true));
    }

    @Test
    void testTargetWorkflowInNoProjectVersionIsRejected() {
        String ordersUuid = addHttpWorkflow("Orders", "https://orders.example");

        fixture.publish(projectId, "v1");

        ProjectDeployment source = createDeployment(Environment.DEVELOPMENT, 1, ordersUuid);
        ProjectDeployment target = createDeployment(Environment.STAGING, 1, ordersUuid);

        fixture.createProjectDeploymentWorkflow(
            getId(target), fixture.createStandaloneWorkflow(httpWorkflowDefinition("Orphan", "https://orphan.example")),
            false, Map.of(), List.of());

        assertThatThrownBy(() -> predict(source, target))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(WorkflowErrorType.WORKFLOW_NOT_FOUND.getErrorKey());
    }

    private String addHttpWorkflow(String label, String uri) {
        ProjectWorkflow projectWorkflow =
            fixture.addWorkflowDefinition(projectId, httpWorkflowDefinition(label, uri));

        return projectWorkflow.getUuidAsString();
    }

    private ProjectDeployment createDeployment(Environment environment, int projectVersion, String... workflowUuids) {
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows = new ArrayList<>();

        for (String workflowUuid : workflowUuids) {
            projectDeploymentWorkflows.add(
                projectDeploymentWorkflow(
                    fixture.workflowIdByUuid(projectId, projectVersion, workflowUuid), false, Map.of(), List.of()));
        }

        return fixture.createProjectDeployment(
            projectId, projectVersion, environment, environment.name(), projectDeploymentWorkflows);
    }

    private List<PromotionChange> predict(ProjectDeployment source, ProjectDeployment target) {
        Map<String, ProjectWorkflow> sourceProjectWorkflowsByWorkflowId = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(
            projectId, source.getProjectVersion())) {

            sourceProjectWorkflowsByWorkflowId.put(projectWorkflow.getWorkflowId(), projectWorkflow);
        }

        return deploymentWorkflowChanges.predict(
            target, projectDeploymentWorkflowService.getProjectDeploymentWorkflows(getId(source)),
            sourceProjectWorkflowsByWorkflowId, PROJECT_NAME);
    }

    private static long getId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getId(), "id");
    }

    private static String httpWorkflowDefinition(String label, String uri) {
        return workflowDefinition(
            label, "[]",
            "[{\"name\": \"http_1\", \"type\": \"httpClient/v1/get\", \"parameters\": {\"uri\": \"%s\"}}]"
                .formatted(uri));
    }
}
