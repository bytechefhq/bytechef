/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.config;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.repository.IntegrationWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration.RecordingMessageBroker;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.jdbc.JdbcTestUtils;

/**
 * Creates integration workflows with App Event triggers, and reads what was recorded for them.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppEventDispatchIntTestFixture {

    public static final Map<String, Object> INPUTS = Map.of("region", "eu");

    private final AppEventDispatchFacade appEventDispatchFacade;
    private final ConnectedUserService connectedUserService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;
    private final IntegrationInstanceService integrationInstanceService;
    private final IntegrationService integrationService;
    private final IntegrationWorkflowRepository integrationWorkflowRepository;
    private final JdbcTemplate jdbcTemplate;
    private final RecordingMessageBroker recordingMessageBroker;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AppEventDispatchIntTestFixture(
        AppEventDispatchFacade appEventDispatchFacade, ConnectedUserService connectedUserService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
        IntegrationInstanceService integrationInstanceService, IntegrationService integrationService,
        IntegrationWorkflowRepository integrationWorkflowRepository, JdbcTemplate jdbcTemplate,
        RecordingMessageBroker recordingMessageBroker, WorkflowService workflowService) {

        this.appEventDispatchFacade = appEventDispatchFacade;
        this.connectedUserService = connectedUserService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceConfigurationWorkflowService = integrationInstanceConfigurationWorkflowService;
        this.integrationInstanceService = integrationInstanceService;
        this.integrationService = integrationService;
        this.integrationWorkflowRepository = integrationWorkflowRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.recordingMessageBroker = recordingMessageBroker;
        this.workflowService = workflowService;
    }

    public void clear() {
        JdbcTestUtils.deleteFromTables(
            jdbcTemplate, "app_event_dispatch", "app_event_request", "trigger_execution_job", "trigger_execution",
            "principal_job", "context", "task_execution", "job", "integration_instance_workflow",
            "integration_instance",
            "integration_instance_configuration_workflow", "integration_instance_configuration",
            "integration_workflow", "integration_version", "integration", "connected_user", "workflow");

        recordingMessageBroker.clear();
    }

    public int countRows(String tableName) {
        return JdbcTestUtils.countRowsInTable(jdbcTemplate, tableName);
    }

    public WorkflowExecutionId createSubscriber() {
        List<WorkflowExecutionId> workflowExecutionIds = createSubscribers("trigger_1");

        return workflowExecutionIds.getFirst();
    }

    public WorkflowExecutionId createSubscriberOfEvent(long appEventId) {
        List<WorkflowExecutionId> workflowExecutionIds = createSubscribers(appEventId, List.of(), "trigger_1");

        return workflowExecutionIds.getFirst();
    }

    /**
     * Creates a workflow whose only task reads the customer name and the order id from the payload.
     */
    public WorkflowExecutionId createSubscriberWithTask() {
        Map<String, Object> task = Map.of(
            "name", "task_1", "type", "test/v1/noop", "parameters",
            Map.of("customerName", "=trigger_1.customer.name", "orderId", "=trigger_1.orderId"));

        List<WorkflowExecutionId> workflowExecutionIds = createSubscribers(1, List.of(task), "trigger_1");

        return workflowExecutionIds.getFirst();
    }

    /**
     * Creates one workflow of one integration instance, with one App Event trigger for each name.
     */
    public List<WorkflowExecutionId> createSubscribers(String... triggerNames) {
        return createSubscribers(1, List.of(), triggerNames);
    }

    private List<WorkflowExecutionId> createSubscribers(
        long appEventId, List<Map<String, Object>> tasks, String... triggerNames) {

        List<Map<String, Object>> triggers = Arrays.stream(triggerNames)
            .map(triggerName -> Map.<String, Object>of(
                "name", triggerName, "type", "appEvent/v1/newEvent", "parameters",
                Map.of("appEventId", appEventId, "region", "=region")))
            .toList();

        String definition = JsonUtils.write(
            Map.of(
                "label", "Workflow", "inputs", List.of(Map.of("name", "region", "type", "string")), "triggers",
                triggers, "tasks", tasks));

        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        String workflowId = Objects.requireNonNull(workflow.getId());

        Integration integration = new Integration();

        integration.setComponentName("slack");
        integration.setName("Slack " + UUID.randomUUID());

        integration = integrationService.create(integration);

        long integrationId = Objects.requireNonNull(integration.getId());

        UUID workflowUuid = UUID.randomUUID();

        integrationWorkflowRepository.save(new IntegrationWorkflow(integrationId, 1, workflowId, workflowUuid));

        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(integrationId, workflowId);

        ConnectedUser connectedUser = connectedUserService.createConnectedUser(
            "user-" + UUID.randomUUID(), Environment.DEVELOPMENT);

        IntegrationInstance integrationInstance = integrationInstanceService.create(
            connectedUser.getId(), 1L, integrationInstanceConfigurationId);

        long integrationInstanceId = Objects.requireNonNull(integrationInstance.getId());

        return Arrays.stream(triggerNames)
            .map(triggerName -> WorkflowExecutionId.of(
                PlatformType.EMBEDDED, integrationInstanceId, workflowUuid.toString(), triggerName))
            .toList();
    }

    /**
     * Sends all requests at the same moment, each from its own thread.
     */
    public List<AppEventDispatchResultDTO> dispatchConcurrently(
        List<AppEventDispatchRequestDTO> appEventDispatchRequestDTOs) throws Exception {

        CyclicBarrier cyclicBarrier = new CyclicBarrier(appEventDispatchRequestDTOs.size());

        try (ExecutorService executorService = Executors.newFixedThreadPool(appEventDispatchRequestDTOs.size())) {
            List<Future<AppEventDispatchResultDTO>> futures = new ArrayList<>();

            for (AppEventDispatchRequestDTO appEventDispatchRequestDTO : appEventDispatchRequestDTOs) {
                futures.add(executorService.submit(() -> {
                    cyclicBarrier.await(30, TimeUnit.SECONDS);

                    return appEventDispatchFacade.dispatch(appEventDispatchRequestDTO);
                }));
            }

            List<AppEventDispatchResultDTO> appEventDispatchResultDTOs = new ArrayList<>();

            for (Future<AppEventDispatchResultDTO> future : futures) {
                appEventDispatchResultDTOs.add(future.get(60, TimeUnit.SECONDS));
            }

            return appEventDispatchResultDTOs;
        }
    }

    public List<Long> getJobIds(WorkflowExecutionId workflowExecutionId) {
        return jdbcTemplate.queryForList(
            "SELECT job_id FROM principal_job WHERE principal_id = ? AND type = ? ORDER BY job_id", Long.class,
            workflowExecutionId.getJobPrincipalId(), PlatformType.EMBEDDED.ordinal());
    }

    public long getOnlyJobId(WorkflowExecutionId workflowExecutionId) {
        List<Long> jobIds = getJobIds(workflowExecutionId);

        if (jobIds.size() != 1) {
            throw new AssertionError("Expected one job but found " + jobIds);
        }

        return jobIds.getFirst();
    }

    private long createIntegrationInstanceConfiguration(long integrationId, String workflowId) {
        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(Environment.DEVELOPMENT);
        integrationInstanceConfiguration.setIntegrationId(integrationId);
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("Configuration " + UUID.randomUUID());

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        long integrationInstanceConfigurationId = Objects.requireNonNull(integrationInstanceConfiguration.getId());

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setEnabled(true);
        integrationInstanceConfigurationWorkflow.setInputs(INPUTS);
        integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
        integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

        integrationInstanceConfigurationWorkflowService.create(integrationInstanceConfigurationWorkflow);

        return integrationInstanceConfigurationId;
    }
}
