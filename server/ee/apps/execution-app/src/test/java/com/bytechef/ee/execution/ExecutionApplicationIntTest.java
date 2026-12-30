/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacadeImpl;
import com.bytechef.ee.embedded.workflow.execution.job.AppEventDispatchJob;
import com.bytechef.ee.platform.audit.job.AuditEventRetentionJob;
import com.bytechef.ee.platform.connection.remote.client.service.RemoteConnectionServiceClient;
import com.bytechef.ee.platform.external.invocation.log.domain.ExternalInvocationLog;
import com.bytechef.ee.platform.external.invocation.log.job.ExternalInvocationLogRetentionJob;
import com.bytechef.ee.platform.external.invocation.log.service.ExternalInvocationLogService;
import com.bytechef.ee.platform.openquestion.remote.grpc.OpenQuestionRemoteServiceGrpcServer;
import com.bytechef.message.broker.memory.MemoryMessageBroker;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.listener.OpenQuestionCloseListener;
import com.bytechef.platform.openquestion.monitor.OpenQuestionCleanupMonitor;
import com.bytechef.platform.openquestion.repository.OpenQuestionRepository;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.ratelimit.web.RequestLimitFilter;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.web.rest.model.JobBasicModel;
import com.bytechef.platform.workflow.execution.web.rest.model.JobModel;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import io.grpc.BindableService;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.audit.AuditEventRepository;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.env.Environment;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.util.SimpleMethodInvocation;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest
@Import({
    PostgreSQLContainerConfiguration.class, RedisContainerConfiguration.class
})
public class ExecutionApplicationIntTest {

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ObjectProvider<AuditEventRepository> auditEventRepositoryProvider;

    @Autowired
    private ObjectProvider<AuditEventRetentionJob> auditEventRetentionJobProvider;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ConversionService conversionService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Environment environment;

    @Autowired
    private JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;

    @Autowired
    private MemoryMessageBroker memoryMessageBroker;

    @Autowired
    private ObjectProvider<ExternalInvocationLogRetentionJob> externalInvocationLogRetentionJobProvider;

    @Autowired
    private ExternalInvocationRecorder externalInvocationRecorder;

    @Autowired
    private ExternalInvocationLogService externalInvocationLogService;

    @Autowired
    private ObjectProvider<OpenQuestionCleanupMonitor> openQuestionCleanupMonitorProvider;

    @Autowired
    private ObjectProvider<OpenQuestionCloseListener> openQuestionCloseListenerProvider;

    @Autowired
    private OpenQuestionRepository openQuestionRepository;

    @Autowired
    private ObjectProvider<OpenQuestionService> openQuestionServiceProvider;

    @Autowired
    private ObjectProvider<OpenQuestionRemoteServiceGrpcServer> openQuestionRemoteServiceGrpcServerProvider;

    @Test
    void testAppEventsAreDispatchedHere() {
        Map<String, AppEventDispatchFacade> appEventDispatchFacadeMap = applicationContext.getBeansOfType(
            AppEventDispatchFacade.class);

        Collection<AppEventDispatchFacade> appEventDispatchFacades = appEventDispatchFacadeMap.values();

        assertThat(appEventDispatchFacades).hasSize(1)
            .allSatisfy(appEventDispatchFacade -> assertThat(AopUtils.getTargetClass(appEventDispatchFacade))
                .isEqualTo(AppEventDispatchFacadeImpl.class));
        assertThat(applicationContext.getBeansOfType(AppEventDispatchJob.class)).hasSize(1);

        for (PlatformType platformType : List.of(PlatformType.AUTOMATION, PlatformType.EMBEDDED)) {
            assertThat(jobPrincipalAccessorRegistry.fetchJobPrincipalAccessor(platformType)).isPresent();
        }
    }

    @Test
    void testAppEventDispatchGrpcServiceIsServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains(
            "bytechef.embedded.workflow.execution.remote.v1.AppEventDispatchRemoteService");
    }

    @Test
    void testApprovalLinksCanBeSigned() {
        assertThat(approvalTokens.toSignedTokenIfConfigured("resume-id")).isPresent();
    }

    @Test
    void testRequestLimitFilterIsRegistered() {
        FilterRegistrationBean<?> filterRegistrationBean = applicationContext.getBean(
            "requestLimitFilterRegistrationBean", FilterRegistrationBean.class);

        assertThat(filterRegistrationBean.getFilter()).isInstanceOf(RequestLimitFilter.class);
    }

    @Test
    void testAuditEventsAreStoredHere() {
        AuditEventRepository auditEventRepository = auditEventRepositoryProvider.getIfAvailable();

        assertThat(auditEventRepository).isNotNull();

        Class<?> auditEventRepositoryClass = AopUtils.getTargetClass(auditEventRepository);

        assertThat(auditEventRepositoryClass.getName()).isEqualTo(
            "com.bytechef.ee.platform.audit.repository.CustomAuditEventRepository");
    }

    @Test
    void testAuditGrpcServiceIsServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains("bytechef.platform.audit.remote.v1.AuditEventRemoteService");
    }

    @Test
    void testProjectWorkflowExecutionGrpcServiceIsServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains(
            "bytechef.automation.workflow.execution.remote.v1.ProjectWorkflowExecutionRemoteService");
    }

    @Test
    void testExternalInvocationLogGrpcServiceIsServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains(
            "bytechef.platform.external.invocation.log.remote.v1.ExternalInvocationLogRemoteService");
    }

    @Test
    void testAuditEventRetentionJobPurgesExpiredEvents() {
        AuditEventRetentionJob auditEventRetentionJob = auditEventRetentionJobProvider.getIfAvailable();

        assertThat(auditEventRetentionJob).isNotNull();

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.update(
            "INSERT INTO persistent_audit_event (principal, event_date, event_type) "
                + "VALUES ('retention-test', NOW() - INTERVAL '400 days', 'RETENTION_TEST')");

        auditEventRetentionJob.purgeExpiredEvents();

        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM persistent_audit_event WHERE event_type = 'RETENTION_TEST'", Integer.class))
                    .isZero();
    }

    @Test
    void testContextLoads() {
    }

    @Test
    void testSharedAndAppConfigurationLoad() {
        assertThat(environment.getProperty("spring.task.execution.thread-name-prefix"))
            .isEqualTo("execution-app-task-");
        assertThat(environment.getProperty("docs.documentation-url")).isEqualTo("https://docs.bytechef.io");
    }

    @Test
    void testDataStorageGrpcServiceIsServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains("bytechef.platform.data.storage.remote.v1.JdbcDataStorageRemoteService");
    }

    @Test
    void testExecutionGrpcServicesAreServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains(
            "bytechef.atlas.execution.remote.v1.ContextRemoteService",
            "bytechef.atlas.execution.remote.v1.CounterRemoteService",
            "bytechef.atlas.execution.remote.v1.JobFacadeRemoteService",
            "bytechef.atlas.execution.remote.v1.JobRemoteService",
            "bytechef.atlas.execution.remote.v1.TaskExecutionRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.ConnectionLifecycleFacadeRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.JobResumeFacadeRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.PrincipalJobFacadeRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.PrincipalJobRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.TaskStateRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.TriggerExecutionRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.TriggerLifecycleFacadeRemoteService",
            "bytechef.platform.workflow.execution.remote.v1.TriggerStateRemoteService");
        assertThat(serviceNames).doesNotContain(
            "bytechef.platform.configuration.remote.v1.WorkflowRemoteService",
            "bytechef.automation.configuration.remote.v1.ProjectRemoteService",
            "bytechef.platform.connection.remote.v1.ConnectionRemoteService",
            "bytechef.platform.component.remote.v1.ComponentDefinitionRemoteService",
            "bytechef.platform.workflow.task.dispatcher.remote.v1.TaskDispatcherDefinitionRemoteService",
            "bytechef.platform.scheduler.remote.v1.TriggerSchedulerRemoteService");
    }

    @Test
    void testConnectionServiceIsCalledRemotely() {
        assertThat(applicationContext.getBeansOfType(ConnectionService.class)
            .values())
                .singleElement()
                .isInstanceOf(RemoteConnectionServiceClient.class);
    }

    @Test
    void testJobConvertsToTheJobRestModels() {
        Job job = new Job(7L);

        job.setStatus(Job.Status.COMPLETED);
        job.setWorkflowId("workflow-id");

        JobModel jobModel = conversionService.convert(job, JobModel.class);

        assertThat(jobModel).isNotNull();
        assertThat(jobModel.getId()).isEqualTo("7");
        assertThat(jobModel.getStatus()).isEqualTo(JobModel.StatusEnum.COMPLETED);
        assertThat(jobModel.getWorkflowId()).isEqualTo("workflow-id");

        JobBasicModel jobBasicModel = conversionService.convert(job, JobBasicModel.class);

        assertThat(jobBasicModel).isNotNull();
        assertThat(jobBasicModel.getId()).isEqualTo("7");
        assertThat(jobBasicModel.getStatus()).isEqualTo(JobBasicModel.StatusEnum.COMPLETED);
        assertThat(jobBasicModel.getWorkflowId()).isEqualTo("workflow-id");
    }

    @Test
    void testJobEventsPublishedHereReachTheMessageBroker() throws Exception {
        CompletableFuture<Object> receivedMessage = new CompletableFuture<>();

        memoryMessageBroker.receive(TaskCoordinatorMessageRoute.JOB_START_EVENTS, receivedMessage::complete);

        applicationEventPublisher.publishEvent(new StartJobEvent(42L));

        Object message = receivedMessage.get(10, TimeUnit.SECONDS);

        assertThat(message).isInstanceOfSatisfying(
            StartJobEvent.class, startJobEvent -> assertThat(startJobEvent.getJobId()).isEqualTo(42L));
    }

    @Test
    void testIsTenantAdminResolvesInMethodSecurityExpressions() throws Throwable {
        MethodSecurityExpressionHandler methodSecurityExpressionHandler =
            applicationContext.getBean(MethodSecurityExpressionHandler.class);

        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated("admin", null, List.of());
        MethodInvocation methodInvocation =
            new SimpleMethodInvocation(new Object(), Object.class.getMethod("toString"));

        EvaluationContext evaluationContext = methodSecurityExpressionHandler.createEvaluationContext(
            () -> authentication, methodInvocation);
        Expression expression = methodSecurityExpressionHandler.getExpressionParser()
            .parseExpression("isTenantAdmin()");

        Boolean tenantAdmin = AutomationAuthorizationContext.callSkippingChecks(
            () -> expression.getValue(evaluationContext, Boolean.class));

        assertThat(tenantAdmin).isTrue();
    }

    @Test
    void testExternalInvocationLogRetentionJobPurgesTheExecutionDatabase() {
        ExternalInvocationLogRetentionJob externalInvocationLogRetentionJob =
            externalInvocationLogRetentionJobProvider.getIfAvailable();

        assertThat(externalInvocationLogRetentionJob).isNotNull();

        assertThatCode(externalInvocationLogRetentionJob::purgeExpiredLogs).doesNotThrowAnyException();

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM public.shedlock WHERE name = 'purgeExpiredExternalInvocationLogs'",
                Integer.class))
                    .isEqualTo(1);
    }

    @Test
    void testRecordedExternalInvocationIsWrittenToTheExecutionDatabase() {
        String toolName = "execution_app_recorder_" + System.nanoTime();

        String result = externalInvocationRecorder.record(
            ExternalInvocationEvent.builder(
                PlatformType.EMBEDDED, ExternalInvocationSource.MCP_SERVER, ExternalInvocationKind.COMPONENT, toolName),
            () -> "done");

        assertThat(result).isEqualTo("done");

        await().atMost(Duration.ofSeconds(10))
            .untilAsserted(() -> assertThat(
                externalInvocationLogService.getExternalInvocationLogs(
                    PlatformType.EMBEDDED, null, ExternalInvocationSource.MCP_SERVER, null, null, null, null, null,
                    null, null, 0))
                        .extracting(ExternalInvocationLog::getInvocationName, ExternalInvocationLog::getStatus)
                        .contains(tuple(toolName, ExternalInvocationStatus.SUCCESS)));
    }

    @Test
    void testOpenQuestionIsStoredWithItsCreatedDate() {
        OpenQuestionService openQuestionService = openQuestionServiceProvider.getObject();
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("slack");
        openQuestion.setConnectionId(1);
        openQuestion.setConversationId("C1");
        openQuestion.setExpiresAt(Instant.parse("2100-01-01T00:00:00Z"));
        openQuestion.setJobId(4);
        openQuestion.setMessageId("question1");
        openQuestion.setResumeId("resume1");

        OpenQuestion createdOpenQuestion = openQuestionService.create(openQuestion);

        Long openQuestionId = createdOpenQuestion.getId();

        try {
            assertThat(openQuestionService.getJobOpenQuestions(4))
                .filteredOn(jobOpenQuestion -> openQuestionId.equals(jobOpenQuestion.getId()))
                .singleElement()
                .extracting(OpenQuestion::getCreatedDate)
                .isNotNull();
        } finally {
            openQuestionRepository.deleteById(openQuestionId);
        }
    }

    @Test
    void testOpenQuestionsAreClosedAndDeletedHere() {
        OpenQuestionCleanupMonitor openQuestionCleanupMonitor = openQuestionCleanupMonitorProvider.getIfAvailable();

        assertThat(openQuestionCloseListenerProvider.getIfAvailable()).isNotNull();
        assertThat(openQuestionCleanupMonitor).isNotNull();

        assertThatCode(openQuestionCleanupMonitor::deleteExpiredOpenQuestions).doesNotThrowAnyException();

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM public.shedlock WHERE name = 'openQuestionCleanupMonitor'", Integer.class))
                    .isEqualTo(1);
    }

    @Test
    void testOpenQuestionsAreReachableFromTheOtherApps() {
        assertThat(openQuestionRemoteServiceGrpcServerProvider.getIfAvailable()).isNotNull();
    }
}
