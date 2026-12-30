/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.jdbc.JdbcWorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.repository.jdbc.JdbcContextRepository;
import com.bytechef.atlas.execution.repository.jdbc.JdbcJobRepository;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.workflow.execution.remote.client.config.PlatformWorkflowExecutionRemoteClientIntTestConfiguration;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.PlatformWorkflowExecutionProtoMapper;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.TriggerDeliveryFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.GrpcRemoteExceptionHandler;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.file.storage.TriggerFileStorageImpl;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryJobFacadeImpl;
import com.bytechef.platform.workflow.execution.repository.PrincipalJobRepository;
import com.bytechef.platform.workflow.execution.repository.TriggerDeliveryRepository;
import com.bytechef.platform.workflow.execution.repository.TriggerExecutionRepository;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryServiceImpl;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import io.grpc.BindableService;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.server.exception.GrpcExceptionHandlerInterceptor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = PlatformWorkflowExecutionRemoteClientIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.repository.jdbc.enabled=true", "spring.quartz.auto-startup=false"
    })
@Import({
    PostgreSQLContainerConfiguration.class, RemoteTriggerDeliveryFacadeClientIntTest.TriggerDeliveryConfiguration.class,
    TriggerDeliveryFacadeImpl.class, TriggerDeliveryJobFacadeImpl.class, TriggerDeliveryServiceImpl.class
})
@RecordApplicationEvents
class RemoteTriggerDeliveryFacadeClientIntTest {

    private static final String DELIVERY_ID = "delivery-1";

    private static final String WORKFLOW_DEFINITION = """
        {
          "label": "Process orders",
          "tasks": [
            {"name": "setValue", "type": "var/v1/set", "parameters": {"type": "STRING", "value": "x"}}
          ]
        }
        """;

    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, 1051L, "workflow-uuid", "trigger_1");

    @DynamicPropertySource
    static void approvalProperties(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add(
            "bytechef.approval.signed-token.secret",
            () -> EncodingUtils.base64EncodeToString("approval-token-of-the-integration-tests"));
    }

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private JdbcContextRepository contextRepository;

    @Autowired
    private JobPrincipalAccessor jobPrincipalAccessor;

    @Autowired
    private JdbcJobRepository jobRepository;

    @Autowired
    private JobService jobService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PrincipalJobRepository principalJobRepository;

    @Autowired
    private TriggerDeliveryFacade triggerDeliveryFacade;

    @Autowired
    private TriggerDeliveryRepository triggerDeliveryRepository;

    @Autowired
    private TriggerExecutionRepository triggerExecutionRepository;

    @Autowired
    private TriggerExecutionService triggerExecutionService;

    @Autowired
    private TriggerFileStorage triggerFileStorage;

    @Autowired
    private JdbcWorkflowRepository workflowRepository;

    @Autowired
    private WorkflowService workflowService;

    private final List<ManagedChannel> managedChannels = new ArrayList<>();
    private final List<Server> servers = new ArrayList<>();
    private RemoteTriggerDeliveryFacadeClient remoteTriggerDeliveryFacadeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        remoteTriggerDeliveryFacadeClient = createClient(
            new TriggerDeliveryFacadeRemoteServiceGrpcServer(
                triggerDeliveryFacade, new PlatformWorkflowExecutionProtoMapper(objectMapper)),
            Duration.ofSeconds(30), true);

        Workflow workflow = workflowService.create(
            WORKFLOW_DEFINITION, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        when(jobPrincipalAccessor.getWorkflowId(anyLong(), anyString())).thenReturn(workflow.getId());
        doReturn(Map.of())
            .when(jobPrincipalAccessor)
            .getInputMap(anyLong(), anyString());
        doReturn(Map.of())
            .when(jobPrincipalAccessor)
            .getMetadataMap(anyLong());
    }

    @AfterEach
    void afterEach() {
        for (ManagedChannel managedChannel : managedChannels) {
            managedChannel.shutdownNow();
        }

        for (Server server : servers) {
            server.shutdownNow();
        }

        triggerDeliveryRepository.deleteAll();
        triggerExecutionRepository.deleteAll();
        principalJobRepository.deleteAll();
        jobRepository.deleteAll();
        contextRepository.deleteAll();
        workflowRepository.deleteAll();
    }

    @Test
    void testCreateJobsCreatesOneRunPerItemAndNoneForARepeat() {
        TriggerExecution triggerExecution = createTriggerExecution(List.of(Map.of("id", 1), Map.of("id", 2)), false);

        assertThat(remoteTriggerDeliveryFacadeClient.createJobs(triggerExecution, DELIVERY_ID)).isTrue();

        TriggerExecution storedTriggerExecution = getStoredTriggerExecution(triggerExecution);

        assertThat(storedTriggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.COMPLETED);
        assertThat(storedTriggerExecution.getJobIds()).hasSize(2);
        assertThat(storedTriggerExecution.getJobIds())
            .<Object>extracting(jobId -> jobService.getJob(jobId)
                .getInputs()
                .get("trigger_1"))
            .containsExactlyInAnyOrder(Map.of("id", 1), Map.of("id", 2));
        assertThat(applicationEvents.stream(StartJobEvent.class))
            .extracting(StartJobEvent::getJobId)
            .containsExactlyInAnyOrderElementsOf(storedTriggerExecution.getJobIds());

        assertThat(remoteTriggerDeliveryFacadeClient.createJobs(triggerExecution, DELIVERY_ID)).isFalse();
        assertThat(jobRepository.count()).isEqualTo(2);
    }

    @Test
    void testCreateJobsOfABatchCreatesOneRun() {
        TriggerExecution triggerExecution = createTriggerExecution(List.of(Map.of("id", 1), Map.of("id", 2)), true);

        assertThat(remoteTriggerDeliveryFacadeClient.createJobs(triggerExecution, DELIVERY_ID)).isTrue();
        assertThat(jobRepository.count()).isEqualTo(1);
        assertThat(jobService.getJob(getStoredTriggerExecution(triggerExecution).getJobIds()
            .getFirst())
            .getInputs()
            .get("trigger_1")).isEqualTo(List.of(Map.of("id", 1), Map.of("id", 2)));
    }

    @Test
    void testFailTriggerExecutionStoresStatusErrorAndOutput() {
        TriggerExecution triggerExecution = createTriggerExecution(Map.of("id", 1), false);

        FileEntry outputFileEntry = Objects.requireNonNull(triggerExecution.getOutput());

        triggerExecution.setError(new ExecutionError("Bad payload", List.of("line 1")));
        triggerExecution.setStatus(TriggerExecution.Status.FAILED);

        assertThat(remoteTriggerDeliveryFacadeClient.failTriggerExecution(triggerExecution, DELIVERY_ID)).isTrue();

        TriggerExecution storedTriggerExecution = getStoredTriggerExecution(triggerExecution);

        assertThat(storedTriggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.FAILED);
        assertThat(storedTriggerExecution.getError()
            .getMessage()).isEqualTo("Bad payload");
        assertThat(storedTriggerExecution.getOutput()
            .getUrl()).isEqualTo(outputFileEntry.getUrl());
    }

    @Test
    void testFailTriggerExecutionAfterTheRunsWereCreatedChangesNothing() {
        TriggerExecution triggerExecution = createTriggerExecution(Map.of("id", 1), false);

        remoteTriggerDeliveryFacadeClient.createJobs(triggerExecution, DELIVERY_ID);

        triggerExecution.setError(new ExecutionError("Bad payload", List.of()));
        triggerExecution.setStatus(TriggerExecution.Status.FAILED);

        assertThat(remoteTriggerDeliveryFacadeClient.failTriggerExecution(triggerExecution, DELIVERY_ID)).isFalse();

        TriggerExecution storedTriggerExecution = getStoredTriggerExecution(triggerExecution);

        assertThat(storedTriggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.COMPLETED);
        assertThat(storedTriggerExecution.getError()).isNull();
        assertThat(storedTriggerExecution.getJobIds()).hasSize(1);
    }

    @Test
    void testFetchTriggerExecutionId() {
        TriggerExecution triggerExecution = createTriggerExecution(Map.of("id", 1), false);

        remoteTriggerDeliveryFacadeClient.createJobs(triggerExecution, DELIVERY_ID);

        assertThat(remoteTriggerDeliveryFacadeClient.fetchTriggerExecutionId(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .isEqualTo(OptionalLong.of(Objects.requireNonNull(triggerExecution.getId())));
        assertThat(remoteTriggerDeliveryFacadeClient.fetchTriggerExecutionId(WORKFLOW_EXECUTION_ID, "delivery-2"))
            .isEmpty();
    }

    @Test
    void testHasFailedJobs() {
        TriggerExecution triggerExecution = createTriggerExecution(Map.of("id", 1), false);

        remoteTriggerDeliveryFacadeClient.createJobs(triggerExecution, DELIVERY_ID);

        assertThat(remoteTriggerDeliveryFacadeClient.hasFailedJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isFalse();

        TriggerExecution storedTriggerExecution = getStoredTriggerExecution(triggerExecution);

        List<Long> jobIds = storedTriggerExecution.getJobIds();

        Job job = jobService.getJob(jobIds.getFirst());

        job.setStatus(Job.Status.FAILED);

        jobService.update(job);

        assertThat(remoteTriggerDeliveryFacadeClient.hasFailedJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isTrue();
        assertThat(remoteTriggerDeliveryFacadeClient.hasFailedJobs(WORKFLOW_EXECUTION_ID, "delivery-2")).isFalse();
    }

    @Test
    void testCreateJobsEndsAfterTheExecutionDeadline() throws IOException {
        CountDownLatch releaseLatch = new CountDownLatch(1);

        TriggerDeliveryFacade slowTriggerDeliveryFacade = mock(TriggerDeliveryFacade.class);

        when(slowTriggerDeliveryFacade.createJobs(any(), anyString()))
            .thenAnswer(invocation -> releaseLatch.await(30, TimeUnit.SECONDS));

        RemoteTriggerDeliveryFacadeClient slowRemoteTriggerDeliveryFacadeClient = createClient(
            new TriggerDeliveryFacadeRemoteServiceGrpcServer(
                slowTriggerDeliveryFacade, new PlatformWorkflowExecutionProtoMapper(objectMapper)),
            Duration.ofMillis(500), false);

        TriggerExecution triggerExecution = createTriggerExecution(Map.of("id", 1), false);

        try {
            assertThatThrownBy(
                () -> slowRemoteTriggerDeliveryFacadeClient.createJobs(triggerExecution, DELIVERY_ID))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(exception -> ((StatusRuntimeException) exception).getStatus()
                        .getCode())
                    .isEqualTo(Status.Code.DEADLINE_EXCEEDED);
        } finally {
            releaseLatch.countDown();
        }
    }

    private RemoteTriggerDeliveryFacadeClient createClient(
        BindableService bindableService, Duration executionDeadline, boolean direct) throws IOException {

        String name = InProcessServerBuilder.generateName();

        InProcessServerBuilder serverBuilder = InProcessServerBuilder.forName(name)
            .addService(
                ServerInterceptors.intercept(
                    bindableService, new GrpcExceptionHandlerInterceptor(new GrpcRemoteExceptionHandler())));
        InProcessChannelBuilder channelBuilder = InProcessChannelBuilder.forName(name);

        if (direct) {
            serverBuilder.directExecutor();
            channelBuilder.directExecutor();
        }

        Server server = serverBuilder.build();

        servers.add(server.start());

        ManagedChannel managedChannel = channelBuilder.build();

        managedChannels.add(managedChannel);

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Remote remote = applicationProperties.getRemote();

        ApplicationProperties.Remote.Grpc grpc = remote.getGrpc();

        grpc.setExecutionDeadline(executionDeadline);

        return new RemoteTriggerDeliveryFacadeClient(
            applicationProperties, new FixedGrpcChannels(managedChannel), objectMapper);
    }

    private TriggerExecution createTriggerExecution(Object output, boolean batch) {
        TriggerExecution triggerExecution = triggerExecutionService.create(
            TriggerExecution.builder()
                .status(TriggerExecution.Status.STARTED)
                .workflowExecutionId(WORKFLOW_EXECUTION_ID)
                .workflowTrigger(
                    new WorkflowTrigger(Map.of("name", "trigger_1", "type", "webhook/v1/autoRespondWithHTTP200")))
                .build());

        triggerExecution.setBatch(batch);
        triggerExecution.setOutput(
            triggerFileStorage.storeTriggerExecutionOutput(
                Objects.requireNonNull(triggerExecution.getId()), output));

        return triggerExecution;
    }

    private TriggerExecution getStoredTriggerExecution(TriggerExecution triggerExecution) {
        return triggerExecutionService.getTriggerExecution(Objects.requireNonNull(triggerExecution.getId()));
    }

    @TestConfiguration
    static class TriggerDeliveryConfiguration {

        @Bean
        JobPrincipalAccessor jobPrincipalAccessor() {
            JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);

            when(jobPrincipalAccessor.getType()).thenReturn(PlatformType.AUTOMATION);

            return jobPrincipalAccessor;
        }

        @Bean
        TriggerFileStorage triggerFileStorage() {
            return new TriggerFileStorageImpl(new Base64FileStorageService());
        }
    }
}
