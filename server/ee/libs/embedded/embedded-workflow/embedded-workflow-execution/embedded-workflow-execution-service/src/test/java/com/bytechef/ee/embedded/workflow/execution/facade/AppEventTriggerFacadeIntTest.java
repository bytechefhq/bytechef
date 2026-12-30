/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.domain.AppEvent;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.repository.IntegrationWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.AppEventService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacade;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestFixture;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventTriggerIntTestConfiguration;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.jdbc.JdbcTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AppEventTriggerIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true",
        "spring.liquibase.contexts=configuration,execution,user"
    })
@Import(PostgreSQLContainerConfiguration.class)
class AppEventTriggerFacadeIntTest {

    private static final String EXTERNAL_USER_ID = "user-1";
    private static final String KEY = "key-1";
    private static final Map<String, Object> PAYLOAD = Map.of("orderId", 17);

    @Autowired
    private AppEventService appEventService;

    @Autowired
    private AppEventTriggerFacade appEventTriggerFacade;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService;

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private AppEventDispatchIntTestFixture fixture;

    @Autowired
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Autowired
    private IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;

    @Autowired
    private IntegrationInstanceService integrationInstanceService;

    @Autowired
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;

    @Autowired
    private IntegrationService integrationService;

    @Autowired
    private IntegrationWorkflowRepository integrationWorkflowRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobService jobService;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    private long connectedUserId;
    private long orderPlacedId;
    private long userSignedUpId;

    @BeforeEach
    void beforeEach() {
        connectedUserId = createConnectedUser(Environment.PRODUCTION);
        orderPlacedId = createAppEvent("order.placed");
        userSignedUpId = createAppEvent("user.signed_up");
    }

    @AfterEach
    void afterEach() {
        JdbcTestUtils.deleteFromTables(
            jdbcTemplate, "app_event_dispatch", "app_event_request", "app_event", "connected_user_project_workflow",
            "connected_user_project", "project_deployment_workflow", "project_deployment", "project_workflow",
            "project_version", "project");

        fixture.clear();
    }

    @Test
    void testEventStartsNothingForAWorkflowSubscribedToAnotherEvent() {
        createIntegrationSubscriber(connectedUserId, Environment.PRODUCTION, userSignedUpId);

        assertThat(fire(Environment.PRODUCTION)).isEmpty();
        assertThat(fixture.countRows("job")).isZero();
        assertThat(fixture.countRows("app_event_request")).isEqualTo(1);
    }

    @Test
    void testWorkflowWithTwoAppEventTriggersStartsFromTheMatchingOne() {
        Subscriber subscriber = createIntegrationSubscriber(
            connectedUserId, Environment.PRODUCTION, userSignedUpId, orderPlacedId);

        assertThat(fire(Environment.PRODUCTION)).isEmpty();

        Job job = getOnlyJob(subscriber);

        assertThat(job.getInputs()
            .get("trigger_2")).isEqualTo(PAYLOAD);
        assertThat(job.getInputs()).doesNotContainKey("trigger_1");
    }

    @Test
    void testIntegrationReferenceAndCopyEachStartOneJobOnce() {
        Subscriber integrationSubscriber = createIntegrationSubscriber(
            connectedUserId, Environment.PRODUCTION, orderPlacedId);
        Subscriber referenceSubscriber = createAutomationSubscriber(false);
        Subscriber copySubscriber = createAutomationSubscriber(true);

        assertThat(fire(Environment.PRODUCTION)).isEmpty();
        assertThat(fire(Environment.PRODUCTION)).isEmpty();
        assertThat(fixture.countRows("job")).isEqualTo(3);

        for (Subscriber subscriber : List.of(integrationSubscriber, referenceSubscriber, copySubscriber)) {
            Job job = getOnlyJob(subscriber);

            assertThat(job.getWorkflowId()).isEqualTo(subscriber.workflowId());
        }
    }

    @Test
    void testDisabledSubscribersAreNotStarted() {
        Subscriber integrationSubscriber = createIntegrationSubscriber(
            connectedUserId, Environment.PRODUCTION, orderPlacedId);
        Subscriber referenceSubscriber = createAutomationSubscriber(false);

        integrationInstanceService.updateEnabled(integrationSubscriber.principalId(), false);
        projectDeploymentService.updateEnabled(referenceSubscriber.principalId(), false);

        assertThat(fire(Environment.PRODUCTION)).isEmpty();
        assertThat(fixture.countRows("job")).isZero();
    }

    @Test
    void testSameExternalIdAndKeyStartOneJobInEachEnvironment() {
        long stagingConnectedUserId = createConnectedUser(Environment.STAGING);

        Subscriber productionSubscriber = createIntegrationSubscriber(
            connectedUserId, Environment.PRODUCTION, orderPlacedId);
        Subscriber stagingSubscriber = createIntegrationSubscriber(
            stagingConnectedUserId, Environment.STAGING, orderPlacedId);

        assertThat(fire(Environment.PRODUCTION)).isEmpty();

        getOnlyJob(productionSubscriber);

        assertThat(getJobIds(stagingSubscriber)).isEmpty();
        assertThat(fire(Environment.STAGING)).isEmpty();

        getOnlyJob(productionSubscriber);
        getOnlyJob(stagingSubscriber);
    }

    @Test
    void testUnreadableWorkflowsAreReportedAndTheOthersAreStarted() {
        Subscriber unreadableIntegrationSubscriber = createIntegrationSubscriber(
            connectedUserId, Environment.PRODUCTION, orderPlacedId);
        Subscriber unreadableReferenceSubscriber = createAutomationSubscriber(false);
        Subscriber integrationSubscriber = createIntegrationSubscriber(
            connectedUserId, Environment.PRODUCTION, orderPlacedId);
        Subscriber copySubscriber = createAutomationSubscriber(true);

        breakDefinition(unreadableIntegrationSubscriber);
        breakDefinition(unreadableReferenceSubscriber);

        assertThat(fire(Environment.PRODUCTION)).containsExactlyInAnyOrder(
            unreadableIntegrationSubscriber.workflowUuid(), unreadableReferenceSubscriber.workflowUuid());
        assertThat(fixture.countRows("job")).isEqualTo(2);

        getOnlyJob(integrationSubscriber);
        getOnlyJob(copySubscriber);
    }

    @Test
    void testUnpublishedCopyIsNotReportedAndThePublishedOneIsStarted() {
        createUnpublishedCopy();

        Subscriber copySubscriber = createAutomationSubscriber(true);

        assertThat(fire(Environment.PRODUCTION)).isEmpty();
        assertThat(fixture.countRows("job")).isEqualTo(1);

        getOnlyJob(copySubscriber);
    }

    @Test
    void testAnotherPayloadForTheSameKeyStartsNothing() {
        Subscriber subscriber = createIntegrationSubscriber(connectedUserId, Environment.PRODUCTION, orderPlacedId);

        fire(Environment.PRODUCTION);

        assertThatThrownBy(
            () -> appEventTriggerFacade.fireAppEvent(
                EXTERNAL_USER_ID, Environment.PRODUCTION, "order.placed", KEY, Map.of("orderId", 18)))
                    .isInstanceOf(ConflictException.class);

        getOnlyJob(subscriber);
    }

    private void breakDefinition(Subscriber subscriber) {
        jdbcTemplate.update("UPDATE workflow SET definition = '{broken' WHERE id = ?", subscriber.workflowId());

        for (String cacheName : cacheManager.getCacheNames()) {
            Cache cache = Objects.requireNonNull(cacheManager.getCache(cacheName));

            cache.clear();
        }
    }

    private long createAppEvent(String name) {
        AppEvent appEvent = new AppEvent();

        appEvent.setName(name);
        appEvent.setSchema("{}");

        appEvent = appEventService.create(appEvent);

        return Objects.requireNonNull(appEvent.getId());
    }

    private Subscriber createAutomationSubscriber(boolean copy) {
        String workflowId = createWorkflow(orderPlacedId);

        long projectId = createProject();

        ProjectWorkflow projectWorkflow = projectWorkflowService.addWorkflow(
            projectId, 1, workflowId, UUID.randomUUID(), ProjectWorkflowType.WORKFLOW);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setName("Deployment " + UUID.randomUUID());
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(1);

        projectDeployment = projectDeploymentService.create(projectDeployment);

        long projectDeploymentId = Objects.requireNonNull(projectDeployment.getId());

        projectDeploymentService.updateEnabled(projectDeploymentId, true);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setEnabled(true);
        projectDeploymentWorkflow.setInputs(Map.of());
        projectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        projectDeploymentWorkflowService.create(projectDeploymentWorkflow);

        ConnectedUserProjectWorkflow connectedUserProjectWorkflow = new ConnectedUserProjectWorkflow();

        connectedUserProjectWorkflow.setConnectedUserProjectId(createConnectedUserProject(projectId));

        if (copy) {
            connectedUserProjectWorkflow.setProjectWorkflowId(projectWorkflow.getId());
        } else {
            connectedUserProjectWorkflow.setAutomationUuid(projectWorkflow.getUuidAsString());
            connectedUserProjectWorkflow.setProjectDeploymentId(projectDeploymentId);
        }

        connectedUserProjectWorkflowService.create(connectedUserProjectWorkflow);

        return new Subscriber(
            PlatformType.AUTOMATION, projectDeploymentId, workflowId, projectWorkflow.getUuidAsString());
    }

    private long createConnectedUser(Environment environment) {
        ConnectedUser connectedUser = connectedUserService.createConnectedUser(EXTERNAL_USER_ID, environment);

        return connectedUser.getId();
    }

    private long createConnectedUserProject(long projectId) {
        Long connectedUserProjectId = jdbcTemplate.queryForObject(
            "INSERT INTO connected_user_project (connected_user_id, project_id) VALUES (?, ?) RETURNING id",
            Long.class, connectedUserId, projectId);

        return Objects.requireNonNull(connectedUserProjectId);
    }

    private Subscriber createIntegrationSubscriber(
        long connectedUserId, Environment environment, long... appEventIds) {

        String workflowId = createWorkflow(appEventIds);

        Integration integration = new Integration();

        integration.setComponentName("slack");
        integration.setName("Slack " + UUID.randomUUID());

        integration = integrationService.create(integration);

        long integrationId = Objects.requireNonNull(integration.getId());

        IntegrationWorkflow integrationWorkflow = integrationWorkflowRepository.save(
            new IntegrationWorkflow(integrationId, 1, workflowId, UUID.randomUUID()));

        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(environment);
        integrationInstanceConfiguration.setIntegrationId(integrationId);
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("Configuration " + UUID.randomUUID());

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        long integrationInstanceConfigurationId = Objects.requireNonNull(integrationInstanceConfiguration.getId());

        integrationInstanceConfigurationService.updateEnabled(integrationInstanceConfigurationId, true);

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setEnabled(true);
        integrationInstanceConfigurationWorkflow.setInputs(Map.of());
        integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
        integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

        integrationInstanceConfigurationWorkflow = integrationInstanceConfigurationWorkflowService.create(
            integrationInstanceConfigurationWorkflow);

        IntegrationInstance integrationInstance = integrationInstanceService.create(
            connectedUserId, 1L, integrationInstanceConfigurationId);

        long integrationInstanceId = Objects.requireNonNull(integrationInstance.getId());

        IntegrationInstanceWorkflow integrationInstanceWorkflow =
            integrationInstanceWorkflowService.createIntegrationInstanceWorkflow(
                integrationInstanceId, Objects.requireNonNull(integrationInstanceConfigurationWorkflow.getId()));

        integrationInstanceWorkflowService.updateEnabled(integrationInstanceWorkflow.getId(), true);

        return new Subscriber(
            PlatformType.EMBEDDED, integrationInstanceId, workflowId, integrationWorkflow.getUuidAsString());
    }

    private long createProject() {
        Project project = new Project();

        project.setName("Project " + UUID.randomUUID());
        project.setUuid(UUID.randomUUID());
        project.setWorkspaceId(createWorkspace());

        project = projectService.create(project);

        return Objects.requireNonNull(project.getId());
    }

    private void createUnpublishedCopy() {
        long projectId = createProject();

        ProjectWorkflow projectWorkflow = projectWorkflowService.addWorkflow(
            projectId, 1, createWorkflow(orderPlacedId), UUID.randomUUID(), ProjectWorkflowType.WORKFLOW);

        ConnectedUserProjectWorkflow connectedUserProjectWorkflow = new ConnectedUserProjectWorkflow();

        connectedUserProjectWorkflow.setConnectedUserProjectId(createConnectedUserProject(projectId));
        connectedUserProjectWorkflow.setProjectWorkflowId(projectWorkflow.getId());

        connectedUserProjectWorkflowService.create(connectedUserProjectWorkflow);
    }

    private String createWorkflow(long... appEventIds) {
        List<Map<String, Object>> triggers = Arrays.stream(appEventIds)
            .mapToObj(appEventId -> Map.<String, Object>of(
                "name", appEventId == appEventIds[0] ? "trigger_1" : "trigger_2", "type", "appEvent/v1/newEvent",
                "parameters", Map.of("appEventId", appEventId)))
            .toList();

        String definition = JsonUtils.write(Map.of("label", "Workflow", "triggers", triggers, "tasks", List.of()));

        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        return Objects.requireNonNull(workflow.getId());
    }

    private long createWorkspace() {
        Long workspaceId = jdbcTemplate.queryForObject(
            """
                INSERT INTO workspace
                    (name, created_by, created_date, last_modified_by, last_modified_date, version)
                VALUES (?, 'system', NOW(), 'system', NOW(), 0)
                RETURNING id""",
            Long.class, "Workspace " + UUID.randomUUID());

        return Objects.requireNonNull(workspaceId);
    }

    private List<String> fire(Environment environment) {
        return appEventTriggerFacade.fireAppEvent(EXTERNAL_USER_ID, environment, "order.placed", KEY, PAYLOAD);
    }

    private List<Long> getJobIds(Subscriber subscriber) {
        PlatformType platformType = subscriber.platformType();

        return jdbcTemplate.queryForList(
            "SELECT job_id FROM principal_job WHERE principal_id = ? AND type = ?", Long.class,
            subscriber.principalId(), platformType.ordinal());
    }

    private Job getOnlyJob(Subscriber subscriber) {
        List<Long> jobIds = getJobIds(subscriber);

        assertThat(jobIds).hasSize(1);

        return jobService.getJob(jobIds.getFirst());
    }

    private record Subscriber(PlatformType platformType, long principalId, String workflowId, String workflowUuid) {
    }
}
