/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.repository.IntegrationWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacadeImpl;
import com.bytechef.ee.embedded.workflow.execution.tool.config.EmbeddedWorkflowExecutionToolIntTestConfiguration;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowExecutionDetailInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowExecutionSummary;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowSubflowExecutionInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowTaskExecutionInfo;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ExecutionException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        EmbeddedWorkflowExecutionToolIntTestConfiguration.class, IntegrationWorkflowExecutionFacadeImpl.class,
        IntegrationWorkflowExecutionTools.class
    },
    properties = {
        "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true",
        "spring.liquibase.contexts=configuration,execution,user"
    })
@Import(PostgreSQLContainerConfiguration.class)
class IntegrationWorkflowExecutionToolsIntTest {

    private static final String LOOP_TYPE = "loop/v1";
    private static final Instant START_DATE = Instant.parse("2026-12-01T10:00:00Z");
    private static final String TASK_TYPE = "myComponent/v1/myAction";

    @MockitoBean
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private ContextService contextService;

    @Autowired
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Autowired
    private IntegrationInstanceService integrationInstanceService;

    @Autowired
    private IntegrationService integrationService;

    @Autowired
    private IntegrationWorkflowExecutionTools integrationWorkflowExecutionTools;

    @MockitoBean
    private IntegrationWorkflowFacade integrationWorkflowFacade;

    @Autowired
    private IntegrationWorkflowRepository integrationWorkflowRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobService jobService;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private PrincipalJobService principalJobService;

    @MockitoBean
    private TaskDispatcherDefinitionService taskDispatcherDefinitionService;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getTitle()).thenReturn("Title");
        when(componentDefinition.getIcon()).thenReturn("icon");
        when(componentDefinitionService.hasComponentDefinition(anyString(), any()))
            .thenReturn(true);
        when(componentDefinitionService.getComponentDefinition(anyString(), any()))
            .thenReturn(componentDefinition);
        when(permissionService.hasResourceScope(any(), eq("Job"), eq("EXECUTION_DETAILS_VIEW")))
            .thenReturn(true);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("UPDATE job SET parent_task_execution_id = NULL");
        jdbcTemplate.update("DELETE FROM principal_job");
        jdbcTemplate.update("DELETE FROM context");
        jdbcTemplate.update("DELETE FROM task_execution");
        jdbcTemplate.update("DELETE FROM job");
        jdbcTemplate.update("DELETE FROM integration_instance");
        jdbcTemplate.update("DELETE FROM integration_instance_configuration");
        jdbcTemplate.update("DELETE FROM integration_workflow");
        jdbcTemplate.update("DELETE FROM integration_version");
        jdbcTemplate.update("DELETE FROM integration");
        jdbcTemplate.update("DELETE FROM connected_user");
        jdbcTemplate.update("DELETE FROM workflow");
    }

    @Test
    void testGetIntegrationWorkflowExecutionLoadsTaskInputAndOutput() {
        Job job = createRootJob();

        createTaskExecution(job, null, TASK_TYPE, 0, null, Map.of("name", "Ada"));

        IntegrationWorkflowExecutionDetailInfo detailInfo =
            integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(
                Objects.requireNonNull(job.getId()), toolContext(Environment.DEVELOPMENT));

        assertThat(detailInfo.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionInfo -> {
                assertThat(taskExecutionInfo.name()).isEqualTo("Greet the user");
                assertThat(taskExecutionInfo.input()).isEqualTo(Map.of("greeting", "Hello Ada"));
                assertThat(taskExecutionInfo.output()).isEqualTo("output-value");
                assertThat(taskExecutionInfo.startDate()).isEqualTo(START_DATE);
            });
    }

    @Test
    void testGetIntegrationWorkflowExecutionIncludesFailedTaskInsideLoopIteration() {
        Job job = createRootJob();

        TaskExecution loopTaskExecution = createTaskExecution(job, null, LOOP_TYPE, 0, null, Map.of());

        createTaskExecution(job, loopTaskExecution.getId(), TASK_TYPE, 0, null, Map.of("name", "Ada"));
        createTaskExecution(
            job, loopTaskExecution.getId(), TASK_TYPE, 0, new ExecutionError("Loop item failed", List.of()),
            Map.of("name", "Grace"));

        IntegrationWorkflowExecutionDetailInfo detailInfo =
            integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(
                Objects.requireNonNull(job.getId()), toolContext(Environment.DEVELOPMENT));

        IntegrationWorkflowTaskExecutionInfo loopTaskExecutionInfo = detailInfo.taskExecutions()
            .getFirst();

        assertThat(loopTaskExecutionInfo.iterations()).hasSize(2);

        IntegrationWorkflowTaskExecutionInfo failedTaskExecutionInfo = loopTaskExecutionInfo.iterations()
            .get(1)
            .getFirst();

        assertThat(failedTaskExecutionInfo.status()).isEqualTo(TaskExecution.Status.FAILED.name());
        assertThat(failedTaskExecutionInfo.error()).isEqualTo("Loop item failed");
        assertThat(failedTaskExecutionInfo.input()).isEqualTo(Map.of("greeting", "Hello Grace"));
    }

    @Test
    void testGetIntegrationWorkflowExecutionIncludesFailedTaskInsideSubflow() {
        Job job = createRootJob();

        TaskExecution parentTaskExecution = createTaskExecution(job, null, TASK_TYPE, 0, null, Map.of("name", "Ada"));

        Job childJob = new Job();

        childJob.setError(new ExecutionError("Subflow failed", List.of()));
        childJob.setParentTaskExecutionId(parentTaskExecution.getId());
        childJob.setStatus(Job.Status.FAILED);
        childJob.setWorkflowId("subflow-workflow");

        childJob = jobService.update(childJob);

        createTaskExecution(
            childJob, null, TASK_TYPE, 0, new ExecutionError("Subflow task failed", List.of()),
            Map.of("name", "Linus"));

        IntegrationWorkflowExecutionDetailInfo detailInfo =
            integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(
                Objects.requireNonNull(job.getId()), toolContext(Environment.DEVELOPMENT));

        IntegrationWorkflowSubflowExecutionInfo subflowExecutionInfo = Objects.requireNonNull(
            detailInfo.taskExecutions()
                .getFirst()
                .subflow());

        assertThat(subflowExecutionInfo.id()).isEqualTo(childJob.getId());
        assertThat(subflowExecutionInfo.status()).isEqualTo(Job.Status.FAILED.name());
        assertThat(subflowExecutionInfo.error()).isEqualTo("Subflow failed");
        assertThat(subflowExecutionInfo.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionInfo -> {
                assertThat(taskExecutionInfo.error()).isEqualTo("Subflow task failed");
                assertThat(taskExecutionInfo.input()).isEqualTo(Map.of("greeting", "Hello Linus"));
                assertThat(taskExecutionInfo.output()).isEqualTo("output-value");
            });
    }

    @Test
    void testGetIntegrationWorkflowExecutionFlagsATaskWhoseDataCouldNotBeLoaded() {
        Job job = createRootJob();

        createTaskExecution(job, null, TASK_TYPE, 0, null, null);

        IntegrationWorkflowExecutionDetailInfo detailInfo =
            integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(
                Objects.requireNonNull(job.getId()), toolContext(Environment.DEVELOPMENT));

        assertThat(detailInfo.id()).isEqualTo(job.getId());
        assertThat(detailInfo.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionInfo -> {
                assertThat(taskExecutionInfo.dataUnavailable()).isTrue();
                assertThat(taskExecutionInfo.input()).isNull();
                assertThat(taskExecutionInfo.output()).isNull();
            });
    }

    @Test
    void testGetIntegrationWorkflowExecutionReturnsACrossIntegrationSubflowRunOfTheCurrentEnvironment() {
        Job job = createRootJob();

        Job childJob = createCrossIntegrationSubflowJob(job);

        long childJobId = Objects.requireNonNull(childJob.getId());

        IntegrationWorkflowExecutionDetailInfo detailInfo =
            integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(
                childJobId, toolContext(Environment.DEVELOPMENT));

        assertThat(detailInfo.id()).isEqualTo(childJobId);
        assertThat(detailInfo.integrationInstanceId()).isNull();
        assertThat(detailInfo.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionInfo -> assertThat(taskExecutionInfo.error()).isEqualTo("Subflow task failed"));

        ToolContext toolContext = toolContext(Environment.PRODUCTION);

        assertThatThrownBy(
            () -> integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(childJobId, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Workflow execution " + childJobId + " not found in the current environment");
    }

    @Test
    void testGetIntegrationWorkflowExecutionRefusesARunOfAnotherEnvironment() {
        Job job = createRootJob();

        long jobId = Objects.requireNonNull(job.getId());

        ToolContext toolContext = toolContext(Environment.PRODUCTION);

        assertThatThrownBy(
            () -> integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(jobId, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Workflow execution " + jobId + " not found in the current environment");
    }

    @Test
    void testGetIntegrationWorkflowExecutionRefusesWithoutAnEnvironment() {
        Job job = createRootJob();

        long jobId = Objects.requireNonNull(job.getId());

        ToolContext toolContext = new ToolContext(Map.of());

        assertThatThrownBy(
            () -> integrationWorkflowExecutionTools.getIntegrationWorkflowExecution(jobId, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("No environment is selected");
    }

    @Test
    void testListIntegrationWorkflowExecutionsReturnsOnlyRunsOfTheCurrentEnvironment() {
        Job job = createRootJob();

        long jobId = Objects.requireNonNull(job.getId());
        String workflowId = job.getWorkflowId();

        assertThat(
            integrationWorkflowExecutionTools.listIntegrationWorkflowExecutions(
                null, null, null, workflowId, toolContext(Environment.DEVELOPMENT)))
                    .extracting(IntegrationWorkflowExecutionSummary::id)
                    .containsExactly(jobId);

        assertThat(
            integrationWorkflowExecutionTools.listIntegrationWorkflowExecutions(
                null, null, null, workflowId, toolContext(Environment.PRODUCTION)))
                    .isEmpty();
    }

    @Test
    void testListIntegrationWorkflowExecutionsRejectsAnUnknownStatus() {
        createRootJob();

        ToolContext toolContext = toolContext(Environment.DEVELOPMENT);

        assertThatThrownBy(
            () -> integrationWorkflowExecutionTools.listIntegrationWorkflowExecutions(
                "DONE", null, null, null, toolContext))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageContaining("Unknown jobStatus 'DONE'");
    }

    private Job createCrossIntegrationSubflowJob(Job job) {
        TaskExecution parentTaskExecution = createTaskExecution(job, null, TASK_TYPE, 0, null, Map.of("name", "Ada"));

        Integration subflowIntegration = createIntegration();

        Job childJob = new Job();

        childJob.setParentTaskExecutionId(parentTaskExecution.getId());
        childJob.setStatus(Job.Status.FAILED);
        childJob.setWorkflowId(createIntegrationWorkflow(subflowIntegration));

        childJob = jobService.update(childJob);

        createTaskExecution(
            childJob, null, TASK_TYPE, 0, new ExecutionError("Subflow task failed", List.of()),
            Map.of("name", "Linus"));

        return childJob;
    }

    private Integration createIntegration() {
        Integration integration = new Integration();

        integration.setComponentName("slack");
        integration.setName("Slack " + UUID.randomUUID());

        return integrationService.create(integration);
    }

    private String createIntegrationWorkflow(Integration integration) {
        Workflow workflow = workflowService.create(
            "{\"label\": \"Workflow\", \"tasks\": []}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        String workflowId = Objects.requireNonNull(workflow.getId());

        integrationWorkflowRepository.save(
            new IntegrationWorkflow(Objects.requireNonNull(integration.getId()), 1, workflowId, UUID.randomUUID()));

        return workflowId;
    }

    private Job createRootJob() {
        Integration integration = createIntegration();

        String workflowId = createIntegrationWorkflow(integration);

        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(Environment.DEVELOPMENT);
        integrationInstanceConfiguration.setIntegrationId(integration.getId());
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("Configuration " + UUID.randomUUID());

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        long connectedUserId = Objects.requireNonNull(
            connectedUserService.createConnectedUser("user-1", Environment.DEVELOPMENT)
                .getId());

        IntegrationInstance integrationInstance = integrationInstanceService.create(
            connectedUserId, 1L, Objects.requireNonNull(integrationInstanceConfiguration.getId()));

        Job job = new Job();

        job.setStatus(Job.Status.FAILED);
        job.setWorkflowId(workflowId);

        job = jobService.update(job);

        principalJobService.create(
            Objects.requireNonNull(job.getId()), Objects.requireNonNull(integrationInstance.getId()),
            PlatformType.EMBEDDED);

        return job;
    }

    private TaskExecution createTaskExecution(
        Job job, @Nullable Long parentId, String type, int taskNumber, @Nullable ExecutionError error,
        @Nullable Map<String, ?> context) {

        long jobId = Objects.requireNonNull(job.getId());

        FileEntry outputFileEntry = taskFileStorage.storeTaskExecutionOutput(jobId, 0L, "output-value");

        TaskExecution taskExecution = taskExecutionService.create(
            TaskExecution.builder()
                .error(error)
                .jobId(jobId)
                .output(outputFileEntry)
                .parentId(parentId)
                .startDate(START_DATE)
                .status(error == null ? TaskExecution.Status.COMPLETED : TaskExecution.Status.FAILED)
                .taskNumber(taskNumber)
                .workflowTask(
                    new WorkflowTask(
                        Map.of(
                            "label", "Greet the user", "name", "myAction_1", "type", type, "parameters",
                            Map.of("greeting", "='Hello ' + name"))))
                .build());

        if (context != null) {
            long taskExecutionId = Objects.requireNonNull(taskExecution.getId());

            contextService.push(
                taskExecutionId, Context.Classname.TASK_EXECUTION,
                taskFileStorage.storeContextValue(taskExecutionId, Context.Classname.TASK_EXECUTION, context));
        }

        return taskExecution;
    }

    private static ToolContext toolContext(Environment environment) {
        return new ToolContext(
            Map.of(ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, (long) environment.ordinal()));
    }
}
