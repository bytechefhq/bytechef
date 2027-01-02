/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.task.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.converter.StringToWorkflowTaskConverter;
import com.bytechef.atlas.configuration.converter.WorkflowTaskToStringConverter;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.atlas.execution.repository.jdbc.converter.StringToWebhooksConverter;
import com.bytechef.atlas.execution.repository.jdbc.converter.WebhooksToStringConverter;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.PendingApproval;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacadeImpl;
import com.bytechef.automation.task.listener.ApprovalTaskCompletionListener;
import com.bytechef.automation.task.listener.ApprovalTaskExpiryListener;
import com.bytechef.automation.task.repository.ApprovalTaskRepository;
import com.bytechef.automation.task.security.ApprovalTaskRuleApprovalResolver;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.automation.task.service.ApprovalTaskServiceImpl;
import com.bytechef.commons.data.jdbc.converter.ExecutionErrorToStringConverter;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToExecutionErrorConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.StringToTypedValueConverter;
import com.bytechef.commons.data.jdbc.converter.TypedValueToStringConverter;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.ee.automation.task.remote.client.listener.RemoteApprovalTaskEventListener;
import com.bytechef.ee.automation.task.remote.grpc.ApprovalTaskEventRemoteServiceGrpcServer;
import com.bytechef.ee.automation.task.remote.grpc.ApprovalTaskFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.automation.task.remote.grpc.ApprovalTaskProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.GrpcRemoteExceptionHandler;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.repository.PrincipalJobRepository;
import com.bytechef.platform.workflow.execution.repository.converter.JobResumeIdToStringConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToJobResumeIdConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToWorkflowExecutionIdConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToWorkflowTriggerConverter;
import com.bytechef.platform.workflow.execution.repository.converter.WorkflowExecutionIdToStringConverter;
import com.bytechef.platform.workflow.execution.repository.converter.WorkflowTriggerToStringConverter;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.PrincipalJobServiceImpl;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.token.ApprovalTokensImpl;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.grpc.server.exception.GrpcExceptionHandlerInterceptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = RemoteApprovalTaskFacadeClientIntTest.RemoteApprovalTaskFacadeClientIntTestConfiguration.class)
class RemoteApprovalTaskFacadeClientIntTest {

    private static final String PUBLIC_URL = "https://example.com";

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApprovalTaskService approvalTaskService;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobService jobService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TransactionOperations transactionOperations;

    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final UserService userService = mock(UserService.class);

    private ManagedChannel managedChannel;
    private RemoteApprovalTaskEventListener remoteApprovalTaskEventListener;
    private RemoteApprovalTaskFacadeClient remoteApprovalTaskFacadeClient;
    private Server server;

    @BeforeEach
    void beforeEach() throws IOException {
        jdbcTemplate.update("DELETE FROM approval_task");
        jdbcTemplate.update("DELETE FROM principal_job");
        jdbcTemplate.update("DELETE FROM task_execution");
        jdbcTemplate.update("DELETE FROM job");

        insertUser(21L);

        ApprovalTaskFacadeImpl approvalTaskFacade = new ApprovalTaskFacadeImpl(
            mock(ApprovalTaskRuleApprovalResolver.class), approvalTaskService, approvalTokens,
            new JobPrincipalAccessorRegistry(List.of()), mock(JobResumeFacade.class), jobService,
            mock(PermissionService.class), principalJobService, projectDeploymentService, PUBLIC_URL,
            taskExecutionService, userService,
            mock(WorkflowService.class));

        String name = InProcessServerBuilder.generateName();

        server = InProcessServerBuilder.forName(name)
            .directExecutor()
            .addService(
                ServerInterceptors.intercept(
                    new ApprovalTaskFacadeRemoteServiceGrpcServer(
                        approvalTaskFacade, new ApprovalTaskProtoMapper(objectMapper)),
                    new GrpcExceptionHandlerInterceptor(new GrpcRemoteExceptionHandler())))
            .addService(
                new ApprovalTaskEventRemoteServiceGrpcServer(applicationEventPublisher, transactionOperations))
            .build()
            .start();

        managedChannel = InProcessChannelBuilder.forName(name)
            .directExecutor()
            .build();

        remoteApprovalTaskFacadeClient = new RemoteApprovalTaskFacadeClient(
            new FixedGrpcChannels(managedChannel), objectMapper);
        remoteApprovalTaskEventListener = new RemoteApprovalTaskEventListener(new FixedGrpcChannels(managedChannel));
    }

    @AfterEach
    void afterEach() {
        managedChannel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void testAResumedJobCompletesItsApprovalTask() {
        String token =
            approvalTokens.toSignedToken(jobResumeId(saveJob(Job.Status.WAITING, null)), Duration.ofHours(1));

        ApprovalTask approvalTask = approvalTaskService.create(approvalTask(token));
        ApprovalTask otherApprovalTask = approvalTaskService.create(approvalTask(null));

        remoteApprovalTaskEventListener.onJobResumed(new JobResumedEvent(token));

        assertThat(getStatus(approvalTask)).isEqualTo(ApprovalTask.Status.COMPLETED);
        assertThat(getStatus(otherApprovalTask)).isEqualTo(ApprovalTask.Status.OPEN);
    }

    @Test
    void testAJobThatNoLongerWaitsExpiresItsApprovalTask() {
        long jobId = saveJob(Job.Status.FAILED, null);

        String closedJobResumeId = jobResumeId(jobId);

        ApprovalTask closedApprovalTask = approvalTaskService.create(
            approvalTask(approvalTokens.toSignedToken(closedJobResumeId, Duration.ofHours(1))));
        ApprovalTask laterApprovalTask = approvalTaskService.create(
            approvalTask(approvalTokens.toSignedToken(jobResumeId(jobId), Duration.ofHours(1))));

        remoteApprovalTaskEventListener.onJobApprovalClosed(
            new JobApprovalClosedEvent(jobId, Set.of(closedJobResumeId)));

        assertThat(getStatus(closedApprovalTask)).isEqualTo(ApprovalTask.Status.EXPIRED);
        assertThat(getStatus(laterApprovalTask)).isEqualTo(ApprovalTask.Status.OPEN);
    }

    @Test
    void testAnUnreachableConfigurationAppDoesNotFailTheResume() {
        server.shutdownNow();

        assertThatCode(() -> remoteApprovalTaskEventListener.onJobResumed(new JobResumedEvent("token")))
            .doesNotThrowAnyException();
    }

    @Test
    void testCreateApprovalTaskStoresItInTheEnvironmentOfItsRun() {
        long jobId = saveJob(Job.Status.WAITING, null);

        principalJobService.create(jobId, 7L, PlatformType.AUTOMATION);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);

        when(projectDeploymentService.getProjectDeployment(7L)).thenReturn(projectDeployment);

        ApprovalTask approvalTask = remoteApprovalTaskFacadeClient.createApprovalTask(
            approvalTask(approvalTokens.toSignedToken(jobResumeId(jobId), Duration.ofHours(1))));

        ApprovalTask storedApprovalTask = approvalTaskService.getApprovalTask(
            Objects.requireNonNull(approvalTask.getId()));

        assertThat(storedApprovalTask.getName()).isEqualTo("Approve the order");
        assertThat(storedApprovalTask.getEnvironment()).isEqualTo(Environment.PRODUCTION);
    }

    @Test
    void testCreateApprovalTaskWithAForgedTokenIsAnIllegalArgument() {
        assertThatThrownBy(() -> remoteApprovalTaskFacadeClient.createApprovalTask(approvalTask("forged")))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(approvalTaskService.countApprovalTasks()).isZero();
    }

    @Test
    void testPendingApprovalsListOnlyRunsWaitingOnAnApprovalInTheRequestedEnvironment() {
        long developmentJobId = saveSuspendedJob(true);

        saveSuspendedJob(false);

        assertThat(remoteApprovalTaskFacadeClient.getPendingApprovals(null))
            .singleElement()
            .satisfies(pendingApproval -> {
                assertThat(pendingApproval.jobId()).isEqualTo(developmentJobId);
                assertThat(pendingApproval.formUrl()).startsWith(PUBLIC_URL + "/resume/");
            });
        assertThat(remoteApprovalTaskFacadeClient.getPendingApprovals(Environment.DEVELOPMENT.ordinal()))
            .extracting(PendingApproval::jobId)
            .containsExactly(developmentJobId);
        assertThat(remoteApprovalTaskFacadeClient.getPendingApprovals(Environment.PRODUCTION.ordinal())).isEmpty();
    }

    @Test
    void testCreateRespondentApprovalTasksCreatesThemOnTheServer() {
        long jobId = saveJob(Job.Status.STARTED, Map.of(MetadataConstants.STARTED_BY, "ana@example.com"));

        principalJobService.create(jobId, 7L, PlatformType.AUTOMATION);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);

        when(projectDeploymentService.getProjectDeployment(7L)).thenReturn(projectDeployment);

        User user = new User();

        user.setActivated(true);
        user.setEmail("ana@example.com");
        user.setId(21L);

        when(userService.fetchUserByLogin("ana@example.com")).thenReturn(Optional.of(user));
        when(userService.fetchUserByEmail("ana@example.com")).thenReturn(Optional.of(user));

        String token = approvalTokens.toSignedToken(jobResumeId(jobId), Duration.ofHours(1));

        assertThat(
            remoteApprovalTaskFacadeClient.createRespondentApprovalTasks(
                approvalTask(token), List.of("bob@example.com", "ana@example.com"), true))
                    .isEqualTo(RespondentApprovalTasks.NOT_NEEDED);
        assertThat(approvalTaskService.countApprovalTasks()).isZero();

        assertThat(
            remoteApprovalTaskFacadeClient.createRespondentApprovalTasks(
                approvalTask(token), List.of("bob@example.com", "ana@example.com"), false))
                    .isEqualTo(RespondentApprovalTasks.CREATED);
        assertThat(approvalTaskService.getApprovalTasks()).singleElement()
            .satisfies(approvalTask -> {
                assertThat(approvalTask.getAssigneeId()).isEqualTo(21L);
                assertThat(approvalTask.getEnvironment()).isEqualTo(Environment.PRODUCTION);
                assertThat(approvalTask.getJobResumeId()).isEqualTo(token);
                assertThat(approvalTask.getName()).isEqualTo("Approve the order");
            });
    }

    @Test
    void testCreateRespondentApprovalTasksPassesAnInvalidTokenOn() {
        assertThatThrownBy(
            () -> remoteApprovalTaskFacadeClient.createRespondentApprovalTasks(
                approvalTask("forged"), List.of("ana@example.com"), true))
                    .isInstanceOf(IllegalArgumentException.class);

        assertThat(approvalTaskService.countApprovalTasks()).isZero();
    }

    private void insertUser(long id) {
        jdbcTemplate.update(
            """
                INSERT INTO "user"
                    (id, login, password_hash, email, activated, uuid, created_by, created_date, last_modified_by,
                     last_modified_date)
                VALUES (?, ?, 'n/a', ?, true, gen_random_uuid(), 'test', now(), 'test', now())
                ON CONFLICT (id) DO NOTHING
                """,
            id, "user-" + id, "user-" + id + "@example.com");
    }

    private long saveJob(Job.Status status, Map<String, Object> metadata) {
        Job job = new Job();

        job.setStatus(status);
        job.setWorkflowId("demo:1234");

        if (metadata != null) {
            job.setMetadata(metadata);
        }

        job = jobRepository.save(job);

        return Objects.requireNonNull(job.getId());
    }

    private long saveSuspendedJob(boolean approvalResume) {
        long jobId = saveJob(Job.Status.WAITING, null);

        Job job = jobService.getJob(jobId);

        job.setMetadata(
            Map.of(
                MetadataConstants.APPROVAL_RESUME, approvalResume, MetadataConstants.JOB_RESUME_ID,
                jobResumeId(jobId)));

        jobRepository.save(job);

        return jobId;
    }

    private static ApprovalTask approvalTask(String jobResumeId) {
        ApprovalTask approvalTask = new ApprovalTask();

        approvalTask.setJobResumeId(jobResumeId);
        approvalTask.setName("Approve the order");

        return approvalTask;
    }

    private ApprovalTask.Status getStatus(ApprovalTask approvalTask) {
        return approvalTaskService.getApprovalTask(Objects.requireNonNull(approvalTask.getId()))
            .getStatus();
    }

    private static String jobResumeId(long jobId) {
        JobResumeId jobResumeId = JobResumeId.of(TenantContext.DEFAULT_TENANT_ID, jobId);

        return jobResumeId.toString();
    }

    @EnableAutoConfiguration
    @Import({
        ApprovalTaskCompletionListener.class, ApprovalTaskExpiryListener.class, JacksonConfiguration.class,
        LiquibaseConfiguration.class, PostgreSQLContainerConfiguration.class
    })
    @Configuration
    static class RemoteApprovalTaskFacadeClientIntTestConfiguration {

        private static final String SIGNING_SECRET = "approval-token-secret-key-0001!!";

        @Bean
        ApprovalTaskService approvalTaskService(ApprovalTaskRepository approvalTaskRepository) {
            return new ApprovalTaskServiceImpl(approvalTaskRepository);
        }

        @Bean
        ApprovalTokens approvalTokens() {
            byte[] secret = SIGNING_SECRET.getBytes(StandardCharsets.UTF_8);

            return new ApprovalTokensImpl(
                Clock.systemUTC(), EncodingUtils.base64EncodeToString(secret), List.of(), Duration.ofDays(1),
                Duration.ofMinutes(1), false);
        }

        @Bean
        JobService jobService(JobRepository jobRepository) {
            return new JobServiceImpl(jobRepository);
        }

        @Bean
        PrincipalJobService principalJobService(
            ApplicationEventPublisher eventPublisher, PrincipalJobRepository principalJobRepository) {

            return new PrincipalJobServiceImpl(eventPublisher, principalJobRepository);
        }

        @Bean
        TaskExecutionService taskExecutionService(TaskExecutionRepository taskExecutionRepository) {
            return new TaskExecutionServiceImpl(taskExecutionRepository);
        }

        @Bean
        TenantService tenantService() {
            TenantService tenantService = mock(TenantService.class);

            when(tenantService.getTenantIds()).thenReturn(List.of(TenantContext.DEFAULT_TENANT_ID));

            return tenantService;
        }

        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class RemoteApprovalTaskFacadeClientIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            @Autowired
            private ObjectMapper objectMapper;

            @Override
            protected List<?> userConverters() {
                return Arrays.asList(
                    new ExecutionErrorToStringConverter(objectMapper),
                    new FileEntryToStringConverter(objectMapper),
                    new JobResumeIdToStringConverter(),
                    new MapWrapperToStringConverter(objectMapper),
                    new StringToExecutionErrorConverter(objectMapper),
                    new StringToFileEntryConverter(objectMapper),
                    new StringToJobResumeIdConverter(),
                    new StringToMapWrapperConverter(objectMapper),
                    new StringToTypedValueConverter(objectMapper),
                    new StringToWebhooksConverter(objectMapper),
                    new StringToWorkflowExecutionIdConverter(),
                    new StringToWorkflowTaskConverter(objectMapper),
                    new StringToWorkflowTriggerConverter(objectMapper),
                    new TypedValueToStringConverter(objectMapper),
                    new WebhooksToStringConverter(objectMapper),
                    new WorkflowExecutionIdToStringConverter(),
                    new WorkflowTaskToStringConverter(objectMapper),
                    new WorkflowTriggerToStringConverter(objectMapper));
            }
        }
    }
}
