/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.ai.agent.action;

import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.tenant.constant.TenantConstants.CURRENT_TENANT_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.ai.agent.AiAgentComponentHandler;
import com.bytechef.component.ai.agent.tool.AgentToolSuspension;
import com.bytechef.component.ai.agent.tool.AgentToolSuspensionStorage;
import com.bytechef.component.ai.agent.tool.DeferredToolCallReplay;
import com.bytechef.component.ai.agent.tool.SuspendableToolCallingManager;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.workflow.WorkflowComponentHandler;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.definition.BaseProperty;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.test.config.ComponentTestIntConfiguration;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.ApprovalFormFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.platform.workflow.task.dispatcher.subflow.domain.SubflowEntry;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentBatchFailureListener;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentSubflowLaunchListener;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentSubflowResumeListener;
import com.bytechef.task.dispatcher.suspend.SuspendTaskDispatcherPreSendProcessor;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import com.bytechef.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Tracer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.awaitility.core.ConditionTimeoutException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.resolution.DelegatingToolCallbackResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.support.TransactionOperations;
import reactor.core.publisher.Flux;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        ComponentTestIntConfiguration.class,
        AiAgentChatActionIntTest.AiAgentChatActionIntTestConfiguration.class
    },
    properties = {
        "bytechef.file-storage.provider=jdbc", "bytechef.public-url=http://localhost:9555",
        "bytechef.workflow.repository.classpath.enabled=true"
    })
class AiAgentChatActionIntTest {

    private static final String APPROVAL_TOOL_NAME = "requestApproval";
    private static final List<String> DELIVERED_FORM_URLS = new CopyOnWriteArrayList<>();
    private static final long ENVIRONMENT_ID = 0L;
    private static final String FINAL_ANSWER = "The refund was approved and issued.";
    private static final String LONG_SUBFLOW_TOOL_CALL_ID = "call_long";
    private static final String LONG_SUBFLOW_WORKFLOW_ID = encodeWorkflowId("aiagent_v1_subflow_long");
    private static final int MAX_PARALLEL_AGENT_SUBFLOWS = 10;
    private static final AtomicInteger MAX_PARALLEL_AGENT_SUBFLOWS_OF_TEST = new AtomicInteger(
        MAX_PARALLEL_AGENT_SUBFLOWS);
    private static final int MAX_SUBFLOW_DEPTH = 3;
    private static final long MODEL_CONNECTION_ID = 1L;
    private static final String PARALLEL_SUBFLOWS_WORKFLOW_ID = encodeWorkflowId("aiagent_v1_parallel_subflows");
    private static final String QUESTION_WORKFLOW_ID = encodeWorkflowId("aiagent_v1_question");
    private static final String SHORT_SUBFLOW_TOOL_CALL_ID = "call_short";
    private static final String SHORT_SUBFLOW_WORKFLOW_ID = encodeWorkflowId("aiagent_v1_subflow_short");
    private static final Map<String, TaskHandler<?>> SUBFLOW_STEP_TASK_HANDLERS = Map.of(
        "testSubflowStep/v1/complete", taskExecution -> taskExecution.getParameters()
            .get("value"),
        "testSubflowStep/v1/suspend", AiAgentChatActionIntTest::suspendUntilResumed);
    private static final String WORKFLOW_ID = encodeWorkflowId("aiagent_v1_approval");

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private DataStorage dataStorage;

    @Autowired
    private Environment environment;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ScriptedChatModel scriptedChatModel;

    @Autowired
    private TaskExecutor taskExecutor;

    @Autowired
    private Map<String, TaskHandler<?>> taskHandlerMap;

    @Autowired
    private WorkflowService workflowService;

    private final ApprovalTokens approvalTokens = new SigningApprovalTokens();
    private final Map<String, Object> dataStorageValues = new ConcurrentHashMap<>();
    private final Map<String, Long> launchedSubflowJobIds = new ConcurrentHashMap<>();
    private final List<Long> resumedJobIds = new CopyOnWriteArrayList<>();

    private ApplicationEventPublisher eventPublisher;
    private JobFacade jobFacade;
    private JobService jobService;
    private JobSyncExecutor jobSyncExecutor;
    private JobResumeFacade jobResumeFacade;
    private TaskExecutionService taskExecutionService;
    private TaskFileStorage taskFileStorage;
    private TaskStateFacade taskStateFacade;

    @BeforeEach
    void beforeEach() {
        MAX_PARALLEL_AGENT_SUBFLOWS_OF_TEST.set(MAX_PARALLEL_AGENT_SUBFLOWS);

        DELIVERED_FORM_URLS.clear();

        scriptedChatModel.reset();

        Connection connection = new Connection();

        connection.setComponentName("testModel");
        connection.setConnectionVersion(1);
        connection.setId(MODEL_CONNECTION_ID);
        connection.setParameters(Map.of());

        when(connectionService.getConnection(MODEL_CONNECTION_ID)).thenReturn(connection);

        dataStorageValues.clear();

        doAnswer(invocation -> {
            dataStorageValues.put(getDataStorageEntryKey(invocation), invocation.getArgument(4));

            return null;
        }).when(dataStorage)
            .put(anyString(), any(), anyString(), anyString(), any(), anyLong(), any());

        when(dataStorage.fetch(anyString(), any(), anyString(), anyString(), anyLong(), any()))
            .thenAnswer(invocation -> Optional.ofNullable(dataStorageValues.get(getDataStorageEntryKey(invocation))));

        ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());
        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();
        taskStateFacade = new InMemoryTaskStateFacade();
        Evaluator evaluator = SpelEvaluator.create();

        jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, objectMapper));
        taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);
        taskFileStorage = new TaskFileStorageImpl(new Base64FileStorageService());

        AsyncMessageBroker asyncMessageBroker = new AsyncMessageBroker(environment);

        eventPublisher = createEventPublisher(asyncMessageBroker);

        List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors = List.of(
            new SuspendTaskDispatcherPreSendProcessor(eventPublisher, jobService, taskStateFacade, null),
            new ModelConnectionTaskDispatcherPreSendProcessor());

        jobFacade = new JobFacadeImpl(
            eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);

        StaticListableBeanFactory approvalTokensBeanFactory = new StaticListableBeanFactory();

        approvalTokensBeanFactory.addBean("approvalTokens", approvalTokens);

        StaticListableBeanFactory meterRegistryBeanFactory = new StaticListableBeanFactory();

        jobResumeFacade = new JobResumeFacadeImpl(
            event -> {}, approvalTokensBeanFactory.getBeanProvider(ApprovalTokens.class), jobFacade, jobService,
            meterRegistryBeanFactory.getBeanProvider(MeterRegistry.class), TransactionOperations.withoutTransaction(),
            taskExecutionService, taskStateFacade, mock(TempFileStorage.class));

        StaticListableBeanFactory jobResumeFacadeBeanFactory = new StaticListableBeanFactory();

        jobResumeFacadeBeanFactory.addBean("jobResumeFacade", jobResumeFacade);

        ObjectProvider<JobResumeFacade> jobResumeFacadeProvider = jobResumeFacadeBeanFactory.getBeanProvider(
            JobResumeFacade.class);

        ChildJobPrincipalFactory childJobPrincipalFactory = new LaunchRecordingChildJobPrincipalFactory(
            jobFacade, launchedSubflowJobIds);

        // The coordinator listeners that launch an agent's sub-workflows and resume the agent once they all ended.

        List<ApplicationEventListener> agentSubflowListeners = List.of(
            new AgentSubflowLaunchListener(
                eventPublisher, childJobPrincipalFactory, jobFacade, jobResumeFacadeProvider, jobService,
                MAX_SUBFLOW_DEPTH, taskExecutionService, taskFileStorage, taskStateFacade),
            new AgentBatchFailureListener(jobFacade, jobResumeFacadeProvider, jobService),
            new AgentSubflowResumeListener(eventPublisher, jobFacade, jobService, taskExecutionService,
                taskFileStorage));

        jobSyncExecutor = new JobSyncExecutor(
            contextService, evaluator, event -> {}, new JobFacadeFactoryImpl(), jobService, -1, asyncMessageBroker,
            agentSubflowListeners,
            List.of(
                (taskCompletionHandler, taskDispatcher) -> new SuspendTaskCompletionHandler(
                    contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage,
                    taskStateFacade)),
            List.of(), taskDispatcherPreSendProcessors, List.of(), taskExecutionService, taskExecutor,
            type -> SUBFLOW_STEP_TASK_HANDLERS.getOrDefault(type, taskHandlerMap.get(type)), taskFileStorage, -1,
            workflowService);
    }

    @Test
    void testApprovalSuspendsTheAgentAndResumeContinuesWithTheApproversAnswer() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        assertThat(suspendedJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(DELIVERED_FORM_URLS).hasSize(1);
        assertThat(scriptedChatModel.getPrompts()).hasSize(1);

        TaskExecution suspendedTaskExecution = getAgentTaskExecution(suspendedJob);

        Object suspendOutput = taskFileStorage.readTaskExecutionOutput(
            Objects.requireNonNull(suspendedTaskExecution.getOutput()));

        assertThat(suspendOutput.toString())
            .contains(AgentToolSuspensionStorage.DATA_STORAGE_KEY_CONTINUE_PARAMETER_KEY)
            .doesNotContain(AgentToolSuspension.CONTINUE_PARAMETER_KEY)
            .doesNotContain("call_1");
        assertThat(dataStorageValues).hasSize(1);
        assertThat(dataStorageValues.values()
            .toString()).contains("call_1");

        JobResumeOutcome jobResumeOutcome = jobResumeFacade.resumeJob(
            getSignedResumeToken(suspendedJob), Map.of("approved", true));

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.OK);

        Job completedJob = awaitJobStatus(Objects.requireNonNull(suspendedJob.getId()), Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(Objects.requireNonNull(completedJob.getOutputs()));

        assertThat(outputs)
            .extractingByKey("answer")
            .isEqualTo(FINAL_ANSWER);

        List<Prompt> prompts = scriptedChatModel.getPrompts();

        assertThat(prompts).hasSize(2);
        assertThat(getApprovalToolResponse(prompts.get(1))).isEqualTo("{\"approved\":true}");
    }

    @Test
    void testSuspendRecordsItsExpiryOnTheSuspendedTaskExecution() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        assertThat(suspendedJob.getStatus()).isEqualTo(Job.Status.WAITING);

        Long taskExecutionResumeId = MapUtils.getLong(
            suspendedJob.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        TaskExecution suspendedTaskExecution = taskExecutionService.getTaskExecution(
            Objects.requireNonNull(taskExecutionResumeId));

        assertThat(SuspendUtils.extractSuspendExpiresAt(suspendedTaskExecution.getMetadata()))
            .isAfter(Instant.now());
    }

    @Test
    void testApprovalFormShowsTheApprovalToolParametersNotTheAgentParameters() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        assertThat(suspendedJob.getStatus()).isEqualTo(Job.Status.WAITING);

        ApprovalFormFacadeImpl approvalFormFacade = new ApprovalFormFacadeImpl(
            new StaticListableBeanFactory().getBeanProvider(ApprovalTokens.class), jobService, taskExecutionService,
            taskStateFacade, TransactionOperations.withoutTransaction(),
            new StaticListableBeanFactory().getBeanProvider(UserService.class));

        Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(getJobResumeId(suspendedJob), null)
            .orElseThrow();

        assertThat(approvalForm)
            .doesNotContainKey("userPrompt")
            .extractingByKey("formTitle")
            .isEqualTo("Approve the refund of order 42");
    }

    @Test
    void testSuspendTimeoutResumesTheAgentWithNoResponse() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        assertThat(suspendedJob.getStatus()).isEqualTo(Job.Status.WAITING);

        long jobId = Objects.requireNonNull(suspendedJob.getId());

        eventPublisher.publishEvent(new ResumeJobEvent(jobId));

        Job completedJob = awaitJobStatus(jobId, Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(Objects.requireNonNull(completedJob.getOutputs()));

        assertThat(outputs)
            .extractingByKey("answer")
            .isEqualTo(FINAL_ANSWER);

        List<Prompt> prompts = scriptedChatModel.getPrompts();

        assertThat(prompts).hasSize(2);
        assertThat(getApprovalToolResponse(prompts.get(1))).contains("NO_RESPONSE");
    }

    @Test
    void testExpiredQuestionDoesNotGetTheAnswerOfAnEarlierQuestion() {
        scriptedChatModel.setToolCalls(
            List.of(
                new AssistantMessage.ToolCall("call_1", "function", APPROVAL_TOOL_NAME, "{}"),
                new AssistantMessage.ToolCall("call_2", "function", APPROVAL_TOOL_NAME, "{}")));

        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(QUESTION_WORKFLOW_ID), false);

        long jobId = Objects.requireNonNull(suspendedJob.getId());

        JobResumeOutcome answeredOutcome = jobResumeFacade.resumeJob(
            getJobResumeId(suspendedJob), Map.of("message", "Blue"));

        assertThat(answeredOutcome).isEqualTo(JobResumeOutcome.OK);

        Job suspendedAgainJob = awaitJobStatus(jobId, Job.Status.WAITING);

        JobResumeOutcome expiredOutcome = jobResumeFacade.resumeExpiredJob(getJobResumeId(suspendedAgainJob));

        assertThat(expiredOutcome).isEqualTo(JobResumeOutcome.OK);

        awaitJobStatus(jobId, Job.Status.COMPLETED);

        List<Prompt> prompts = scriptedChatModel.getPrompts();

        assertThat(prompts).hasSize(2);
        assertThat(getApprovalToolResponse(prompts.get(1)))
            .contains("NO_RESPONSE")
            .doesNotContain("Blue");
    }

    @Test
    void testExpiredApprovalFailsTheRunInsteadOfResumingTheAgent() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        assertThat(suspendedJob.getStatus()).isEqualTo(Job.Status.WAITING);

        String jobResumeId = getJobResumeId(suspendedJob);

        JobResumeOutcome jobResumeOutcome = jobResumeFacade.resumeExpiredJob(jobResumeId);

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.JOB_FAILED);

        Job failedJob = jobService.getJob(Objects.requireNonNull(suspendedJob.getId()));

        assertThat(failedJob.getStatus()).isEqualTo(Job.Status.FAILED);
        assertThat(failedJob.getError()
            .getMessage()).startsWith("The pending approval expired at ");
        assertThat(jobResumeFacade.resumeJob(jobResumeId, Map.of("approved", true)))
            .isEqualTo(JobResumeOutcome.GONE);
        assertThat(scriptedChatModel.getPrompts()).hasSize(1);
    }

    @Test
    void testExpiredSuspendDoesNotResumeTheAgentAgainAfterTheApprovalWasAnswered() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        String jobResumeId = getJobResumeId(suspendedJob);

        assertThat(jobResumeFacade.resumeJob(getSignedResumeToken(suspendedJob), Map.of("approved", true)))
            .isEqualTo(JobResumeOutcome.OK);

        long jobId = Objects.requireNonNull(suspendedJob.getId());

        awaitJobStatus(jobId, Job.Status.COMPLETED);

        assertThat(jobResumeFacade.resumeExpiredJob(jobResumeId)).isEqualTo(JobResumeOutcome.GONE);

        Job job = jobService.getJob(jobId);

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);
        assertThat(scriptedChatModel.getPrompts()).hasSize(2);
    }

    @Test
    void testResumeWithoutAnApprovedDecisionIsRejectedAndTheAgentKeepsWaiting() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        assertThat(suspendedJob.getStatus()).isEqualTo(Job.Status.WAITING);

        JobResumeOutcome jobResumeOutcome = jobResumeFacade.resumeJob(getSignedResumeToken(suspendedJob), Map.of());

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(jobService.getJob(Objects.requireNonNull(suspendedJob.getId()))
            .getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(scriptedChatModel.getPrompts()).hasSize(1);
    }

    @Test
    void testStreamingResumeOfAnApprovalIsNotAllowed() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        JobResumeOutcome jobStreamingResumeOutcome = jobResumeFacade.resumeJobStreaming(
            getSignedResumeToken(suspendedJob), Map.of("approved", true), jobId -> {});

        assertThat(jobStreamingResumeOutcome).isEqualTo(JobResumeOutcome.STREAMING_NOT_ALLOWED);
        assertThat(jobService.getJob(Objects.requireNonNull(suspendedJob.getId()))
            .getStatus()).isEqualTo(Job.Status.WAITING);
    }

    @Test
    void testStreamingResumeContinuesTheAgentAndTheResumeIdCannotBeUsedAgain() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(QUESTION_WORKFLOW_ID), false);

        assertThat(suspendedJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat((Boolean) suspendedJob.getMetadata(MetadataConstants.STREAMING_RESUME)).isTrue();

        String jobResumeId = getJobResumeId(suspendedJob);
        List<Long> registeredJobIds = new CopyOnWriteArrayList<>();

        JobResumeOutcome jobStreamingResumeOutcome = jobResumeFacade.resumeJobStreaming(
            jobResumeId, Map.of("message", "Blue"), registeredJobIds::add);

        assertThat(jobStreamingResumeOutcome).isEqualTo(JobResumeOutcome.OK);
        assertThat(registeredJobIds).containsExactly(suspendedJob.getId());

        Job completedJob = awaitJobStatus(Objects.requireNonNull(suspendedJob.getId()), Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(Objects.requireNonNull(completedJob.getOutputs()));

        assertThat(outputs)
            .extractingByKey("answer")
            .isEqualTo(FINAL_ANSWER);
        assertThat(getApprovalToolResponse(scriptedChatModel.getPrompts()
            .get(1))).contains("Blue");

        JobResumeOutcome repeatedJobResumeOutcome = jobResumeFacade.resumeJobStreaming(
            jobResumeId, Map.of("message", "Red"), registeredJobIds::add);

        assertThat(repeatedJobResumeOutcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(registeredJobIds).hasSize(1);
        assertThat(scriptedChatModel.getPrompts()).hasSize(2);
    }

    @Test
    void testRepeatedResumeOfAnAnsweredApprovalIsGoneWhileTheJobRuns() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        String jobResumeId = getSignedResumeToken(suspendedJob);

        assertThat(jobResumeFacade.resumeJob(jobResumeId, Map.of("approved", true))).isEqualTo(JobResumeOutcome.OK);
        assertThat(jobResumeFacade.resumeJob(jobResumeId, Map.of("approved", false)))
            .isEqualTo(JobResumeOutcome.GONE);

        awaitJobStatus(Objects.requireNonNull(suspendedJob.getId()), Job.Status.COMPLETED);

        assertThat(jobResumeFacade.resumeJob(jobResumeId, Map.of("approved", false)))
            .isEqualTo(JobResumeOutcome.GONE);

        List<Prompt> prompts = scriptedChatModel.getPrompts();

        assertThat(prompts).hasSize(2);
        assertThat(getApprovalToolResponse(prompts.get(1))).isEqualTo("{\"approved\":true}");
    }

    @Test
    void testShortAndLongSubflowInOneRoundResumeOnceWithBothResults() {
        scriptedChatModel.setToolCalls(
            List.of(
                new AssistantMessage.ToolCall(SHORT_SUBFLOW_TOOL_CALL_ID, "function", "callShortSubflow", "{}"),
                new AssistantMessage.ToolCall(LONG_SUBFLOW_TOOL_CALL_ID, "function", "callLongSubflow", "{}")));

        long agentJobId = jobFacade.createJob(createPausableJobParameters(PARALLEL_SUBFLOWS_WORKFLOW_ID));

        long shortSubflowJobId = awaitLaunchedSubflowJobId(SHORT_SUBFLOW_WORKFLOW_ID);
        long longSubflowJobId = awaitLaunchedSubflowJobId(LONG_SUBFLOW_WORKFLOW_ID);

        awaitJobStatus(shortSubflowJobId, Job.Status.COMPLETED);

        Job suspendedLongSubflowJob = awaitJobStatus(longSubflowJobId, Job.Status.WAITING);

        // The short sub-workflow has ended, but the agent waits for the whole batch of its round.

        assertThat(jobService.getJob(agentJobId)
            .getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(scriptedChatModel.getPrompts()).hasSize(1);
        assertThat(resumedJobIds).doesNotContain(agentJobId);

        assertThat(jobService.tryClaimResume(suspendedLongSubflowJob)).isTrue();

        jobFacade.resumeClaimedJob(
            longSubflowJobId,
            MapUtils.getRequiredLong(suspendedLongSubflowJob.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID),
            Map.of("approved", true));

        Job completedAgentJob = awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(
            Objects.requireNonNull(completedAgentJob.getOutputs()));

        assertThat(outputs)
            .extractingByKey("answer")
            .isEqualTo(FINAL_ANSWER);

        List<Prompt> prompts = scriptedChatModel.getPrompts();

        assertThat(prompts).hasSize(2);

        List<Message> resumedConversation = prompts.get(1)
            .getInstructions();

        List<String> toolCallIds = resumedConversation.stream()
            .filter(AssistantMessage.class::isInstance)
            .map(AssistantMessage.class::cast)
            .flatMap(assistantMessage -> assistantMessage.getToolCalls()
                .stream())
            .map(AssistantMessage.ToolCall::id)
            .toList();

        Map<String, String> toolResponsesById = resumedConversation.stream()
            .filter(ToolResponseMessage.class::isInstance)
            .map(ToolResponseMessage.class::cast)
            .flatMap(toolResponseMessage -> toolResponseMessage.getResponses()
                .stream())
            .collect(
                Collectors.toMap(
                    ToolResponseMessage.ToolResponse::id, ToolResponseMessage.ToolResponse::responseData));

        assertThat(toolCallIds).containsExactly(SHORT_SUBFLOW_TOOL_CALL_ID, LONG_SUBFLOW_TOOL_CALL_ID);
        assertThat(toolResponsesById).containsOnlyKeys(SHORT_SUBFLOW_TOOL_CALL_ID, LONG_SUBFLOW_TOOL_CALL_ID);
        assertThat(toolResponsesById.get(SHORT_SUBFLOW_TOOL_CALL_ID))
            .contains("\"status\":\"completed\"")
            .contains("order 42 is paid");
        assertThat(toolResponsesById.get(LONG_SUBFLOW_TOOL_CALL_ID))
            .contains("\"status\":\"completed\"")
            .contains("order 42 is refunded");
        assertThat(toolResponsesById.values()).noneMatch(ToolSuspension::isDeferredToolResult);

        assertThat(resumedJobIds)
            .as("the agent is resumed once for its whole batch")
            .containsOnlyOnce(agentJobId);
        assertThat(resumedJobIds).containsOnlyOnce(longSubflowJobId);
        assertThat(launchedSubflowJobIds).hasSize(2);
    }

    @Test
    void testAtACapOfOneTheSecondSubflowCallOfTheRoundIsReplayedAfterTheFirstFinishes() {
        MAX_PARALLEL_AGENT_SUBFLOWS_OF_TEST.set(1);

        scriptedChatModel.setToolCalls(
            List.of(
                new AssistantMessage.ToolCall(SHORT_SUBFLOW_TOOL_CALL_ID, "function", "callShortSubflow", "{}"),
                new AssistantMessage.ToolCall(LONG_SUBFLOW_TOOL_CALL_ID, "function", "callLongSubflow", "{}")));

        long agentJobId = jobFacade.createJob(createPausableJobParameters(PARALLEL_SUBFLOWS_WORKFLOW_ID));

        long shortSubflowJobId = awaitLaunchedSubflowJobId(SHORT_SUBFLOW_WORKFLOW_ID);

        awaitJobStatus(shortSubflowJobId, Job.Status.COMPLETED);

        // The long call was not executed in the first round; the agent issues it again once the short one finished.

        long longSubflowJobId = awaitLaunchedSubflowJobId(LONG_SUBFLOW_WORKFLOW_ID);

        Job suspendedLongSubflowJob = awaitJobStatus(longSubflowJobId, Job.Status.WAITING);

        assertThat(resumedJobIds).containsOnlyOnce(agentJobId);
        assertThat(jobService.getJob(agentJobId)
            .getStatus()).isEqualTo(Job.Status.WAITING);

        assertThat(jobService.tryClaimResume(suspendedLongSubflowJob)).isTrue();

        jobFacade.resumeClaimedJob(
            longSubflowJobId,
            MapUtils.getRequiredLong(suspendedLongSubflowJob.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID),
            Map.of("approved", true));

        Job completedAgentJob = awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        assertThat(taskFileStorage.readJobOutputs(Objects.requireNonNull(completedAgentJob.getOutputs())))
            .extractingByKey("answer")
            .isEqualTo(FINAL_ANSWER);

        List<Prompt> prompts = scriptedChatModel.getPrompts();

        Map<String, String> toolResponsesById = getToolResponsesById(prompts.getLast());

        assertThat(toolResponsesById.get(SHORT_SUBFLOW_TOOL_CALL_ID))
            .contains("\"status\":\"completed\"")
            .contains("order 42 is paid");
        assertThat(toolResponsesById.get(LONG_SUBFLOW_TOOL_CALL_ID))
            .isEqualTo(DeferredToolCallReplay.DEFERRED_TOOL_RESULT);
        assertThat(toolResponsesById.values())
            .filteredOn(toolResponse -> toolResponse.contains("order 42 is refunded"))
            .singleElement()
            .asString()
            .contains("\"status\":\"completed\"");
        assertThat(toolResponsesById.values()).noneMatch(
            toolResponse -> toolResponse.equals(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT));
        assertThat(resumedJobIds)
            .filteredOn(resumedJobId -> resumedJobId == agentJobId)
            .hasSize(2);
        assertThat(launchedSubflowJobIds).hasSize(2);
    }

    @Test
    void testAtACapOfTwoTheThirdSubflowCallOfTheRoundGetsTheOverCapError() {
        MAX_PARALLEL_AGENT_SUBFLOWS_OF_TEST.set(2);

        String overCapToolCallId = "call_short_again";

        scriptedChatModel.setToolCalls(
            List.of(
                new AssistantMessage.ToolCall(SHORT_SUBFLOW_TOOL_CALL_ID, "function", "callShortSubflow", "{}"),
                new AssistantMessage.ToolCall(LONG_SUBFLOW_TOOL_CALL_ID, "function", "callLongSubflow", "{}"),
                new AssistantMessage.ToolCall(overCapToolCallId, "function", "callShortSubflow", "{}")));

        long agentJobId = jobFacade.createJob(createPausableJobParameters(PARALLEL_SUBFLOWS_WORKFLOW_ID));

        long shortSubflowJobId = awaitLaunchedSubflowJobId(SHORT_SUBFLOW_WORKFLOW_ID);
        long longSubflowJobId = awaitLaunchedSubflowJobId(LONG_SUBFLOW_WORKFLOW_ID);

        awaitJobStatus(shortSubflowJobId, Job.Status.COMPLETED);

        Job suspendedLongSubflowJob = awaitJobStatus(longSubflowJobId, Job.Status.WAITING);

        assertThat(jobService.tryClaimResume(suspendedLongSubflowJob)).isTrue();

        jobFacade.resumeClaimedJob(
            longSubflowJobId,
            MapUtils.getRequiredLong(suspendedLongSubflowJob.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID),
            Map.of("approved", true));

        awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        List<Prompt> prompts = scriptedChatModel.getPrompts();

        assertThat(prompts).hasSize(2);

        Map<String, String> toolResponsesById = getToolResponsesById(prompts.get(1));

        assertThat(toolResponsesById).containsOnlyKeys(
            SHORT_SUBFLOW_TOOL_CALL_ID, LONG_SUBFLOW_TOOL_CALL_ID, overCapToolCallId);
        assertThat(toolResponsesById.get(SHORT_SUBFLOW_TOOL_CALL_ID)).contains("order 42 is paid");
        assertThat(toolResponsesById.get(LONG_SUBFLOW_TOOL_CALL_ID)).contains("order 42 is refunded");
        assertThat(toolResponsesById.get(overCapToolCallId))
            .contains("Error: at most 2 sub-workflow calls can run in parallel in one turn");
        assertThat(resumedJobIds).containsOnlyOnce(agentJobId);
        assertThat(launchedSubflowJobIds).hasSize(2);
    }

    private static Map<String, String> getToolResponsesById(Prompt prompt) {
        return prompt.getInstructions()
            .stream()
            .filter(ToolResponseMessage.class::isInstance)
            .map(ToolResponseMessage.class::cast)
            .flatMap(toolResponseMessage -> toolResponseMessage.getResponses()
                .stream())
            .collect(
                Collectors.toMap(
                    ToolResponseMessage.ToolResponse::id, ToolResponseMessage.ToolResponse::responseData));
    }

    private long awaitLaunchedSubflowJobId(String workflowId) {
        await()
            .atMost(Duration.ofSeconds(20))
            .pollInterval(Duration.ofMillis(50))
            .pollInSameThread()
            .until(() -> launchedSubflowJobIds.containsKey(workflowId));

        return launchedSubflowJobIds.get(workflowId);
    }

    private Job awaitJobStatus(long jobId, Job.Status status) {
        AtomicReference<Job> jobReference = new AtomicReference<>();

        try {
            await()
                .atMost(Duration.ofSeconds(20))
                .pollInterval(Duration.ofMillis(50))
                .pollInSameThread()
                .until(() -> {
                    Job job = jobService.getJob(jobId);

                    assertThat(job.getStatus()).isNotEqualTo(Job.Status.FAILED);

                    jobReference.set(job);

                    return job.getStatus() == status && (status != Job.Status.COMPLETED || job.getOutputs() != null);
                });

            return jobReference.get();
        } catch (ConditionTimeoutException conditionTimeoutException) {
            Job job = jobService.getJob(jobId);

            throw new AssertionError(
                "Job " + jobId + " did not reach status " + status + "; status=" + job.getStatus() + ", metadata=" +
                    job.getMetadata() + ", taskExecutions=" + taskExecutionService.getJobTaskExecutions(jobId)
                        .stream()
                        .map(taskExecution -> taskExecution.getStatus() + "/" + taskExecution.getMetadata())
                        .toList()
                    +
                    ", modelCalls=" + scriptedChatModel.getPrompts()
                        .size(),
                conditionTimeoutException);
        }
    }

    private void prepareResume(ResumeJobEvent resumeJobEvent) {
        resumedJobIds.add(resumeJobEvent.getJobId());

        Long taskExecutionId = resumeJobEvent.getTaskExecutionId();

        if (taskExecutionId == null) {
            taskExecutionId = SuspendedJobs.getSuspendedTaskExecutionId(
                jobService.getJob(resumeJobEvent.getJobId()));
        }

        if (taskExecutionId != null) {
            clearTransientStateLikeADatabaseReload(taskExecutionId);
        }
    }

    private void clearTransientStateLikeADatabaseReload(long taskExecutionId) {
        TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

        taskExecution.setHandled(false);

        taskExecutionService.update(taskExecution);
    }

    private TaskExecution getAgentTaskExecution(Job job) {
        List<TaskExecution> taskExecutions = taskExecutionService.getJobTaskExecutions(
            Objects.requireNonNull(job.getId()));

        return taskExecutions.getFirst();
    }

    private static String getApprovalToolResponse(Prompt prompt) {
        List<Message> instructions = prompt.getInstructions();

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) instructions.getLast();

        List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();

        ToolResponseMessage.ToolResponse toolResponse = toolResponses.getFirst();

        assertThat(toolResponse.name()).isEqualTo(APPROVAL_TOOL_NAME);

        return toolResponse.responseData();
    }

    @Test
    void testUnsignedResumeIdCannotResolveAnApproval() {
        Job suspendedJob = jobSyncExecutor.execute(createPausableJobParameters(WORKFLOW_ID), false);

        JobResumeOutcome jobResumeOutcome = jobResumeFacade.resumeJob(
            getJobResumeId(suspendedJob), Map.of("approved", true));

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(jobService.getJob(Objects.requireNonNull(suspendedJob.getId()))
            .getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(scriptedChatModel.getPrompts()).hasSize(1);
    }

    private static JobParametersDTO createPausableJobParameters(String workflowId) {
        return createPausableJobParameters(new JobParametersDTO(workflowId, Map.of()));
    }

    /**
     * The executor stops a run that waits unless it is pausable, and these tests resume the runs they start.
     */
    private static JobParametersDTO createPausableJobParameters(JobParametersDTO jobParametersDTO) {
        Map<String, Object> metadata = new HashMap<>(jobParametersDTO.getMetadata());

        metadata.put(MetadataConstants.PAUSABLE_TEST_RUN, true);

        return new JobParametersDTO(jobParametersDTO.getWorkflowId(), jobParametersDTO.getInputs(), metadata);
    }

    private String getSignedResumeToken(Job job) {
        return approvalTokens.toSignedToken(getJobResumeId(job), Duration.ofHours(1));
    }

    private static String getJobResumeId(Job job) {
        String jobResumeId = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        assertThat(jobResumeId).isNotNull();
        assertThat(JobResumeId.parse(jobResumeId)
            .getJobId()).isEqualTo(job.getId());

        return jobResumeId;
    }

    private static String getDataStorageEntryKey(InvocationOnMock invocation) {
        return invocation.getArgument(0) + "/" + invocation.getArgument(1) + "/" + invocation.getArgument(2) + "/" +
            invocation.getArgument(3);
    }

    private static String encodeWorkflowId(String workflowName) {
        return Base64.getEncoder()
            .encodeToString(workflowName.getBytes(StandardCharsets.UTF_8));
    }

    private static Object suspendUntilResumed(TaskExecution taskExecution) {
        Object resumeData = taskExecution.getMetadata()
            .get(MetadataConstants.RESUME_DATA);

        if (resumeData != null) {
            return resumeData;
        }

        return new ActionContext.Suspend(
            Map.of(), Instant.now()
                .plus(Duration.ofDays(1)));
    }

    private ApplicationEventPublisher createEventPublisher(AsyncMessageBroker asyncMessageBroker) {
        return event -> {
            if (event instanceof ResumeJobEvent resumeJobEvent) {
                prepareResume(resumeJobEvent);
            }

            MessageEvent<?> messageEvent = (MessageEvent<?>) event;

            messageEvent.putMetadata(CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            asyncMessageBroker.send(messageEvent.getRoute(), messageEvent);
        };
    }

    /**
     * Starts each sub-workflow of an agent as its own job, as the principal-linked jobs of production are, and records
     * the job id by the sub-workflow's workflow id.
     */
    private static final class LaunchRecordingChildJobPrincipalFactory implements ChildJobPrincipalFactory {

        private final JobFacade jobFacade;
        private final Map<String, Long> launchedSubflowJobIds;

        private LaunchRecordingChildJobPrincipalFactory(JobFacade jobFacade, Map<String, Long> launchedSubflowJobIds) {
            this.jobFacade = jobFacade;
            this.launchedSubflowJobIds = launchedSubflowJobIds;
        }

        @Override
        public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
            return jobFacade.createJob(jobParametersDTO);
        }

        @Override
        public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
            long subflowJobId = jobFacade.createJob(createPausableJobParameters(jobParametersDTO));

            launchedSubflowJobIds.put(jobParametersDTO.getWorkflowId(), subflowJobId);

            return subflowJobId;
        }
    }

    private static class ModelConnectionTaskDispatcherPreSendProcessor implements TaskDispatcherPreSendProcessor {

        @Override
        public TaskExecution process(TaskExecution taskExecution) {
            taskExecution.putMetadata(MetadataConstants.CONNECTION_IDS, Map.of("model_1", MODEL_CONNECTION_ID));
            taskExecution.putMetadata(MetadataConstants.ENVIRONMENT_ID, ENVIRONMENT_ID);
            taskExecution.putMetadata(MetadataConstants.TYPE, PlatformType.AUTOMATION);

            return taskExecution;
        }

        @Override
        public boolean canProcess(TaskExecution taskExecution) {
            return true;
        }
    }

    private static final class SigningApprovalTokens implements ApprovalTokens {

        private static final String PREFIX = "v1.0.";

        @Override
        public String toSignedToken(String innerToken, Duration ttl) {
            return PREFIX + innerToken + ".signature";
        }

        @Override
        public Optional<String> toSignedTokenIfConfigured(String innerToken) {
            return Optional.of(toSignedToken(innerToken, Duration.ZERO));
        }

        @Override
        public Optional<String> toSignedTokenIfConfigured(String innerToken, Duration ttl) {
            return Optional.of(toSignedToken(innerToken, ttl));
        }

        @Override
        public Optional<String> parseSignedToken(String token) {
            if (!looksLikeSignedToken(token)) {
                return Optional.empty();
            }

            return Optional.of(token.substring(PREFIX.length(), token.lastIndexOf('.')));
        }

        @Override
        public Optional<String> parseSignedTokenIgnoringExpiry(String token) {
            return parseSignedToken(token);
        }

        @Override
        public Optional<String> toShortToken(String token) {
            return Optional.empty();
        }

        @Override
        public Optional<String> parseShortToken(String shortToken) {
            return Optional.empty();
        }

        @Override
        public boolean looksLikeSignedToken(String token) {
            return token.startsWith(PREFIX) && token.endsWith(".signature");
        }

        @Override
        public boolean isSignedTokenRequired() {
            return false;
        }
    }

    static class ScriptedChatModel implements ChatModel {

        private static final List<AssistantMessage.ToolCall> APPROVAL_TOOL_CALLS = List.of(
            new AssistantMessage.ToolCall("call_1", "function", APPROVAL_TOOL_NAME, "{}"));

        private final List<Prompt> prompts = new CopyOnWriteArrayList<>();
        private final AtomicReference<List<AssistantMessage.ToolCall>> toolCalls = new AtomicReference<>(
            APPROVAL_TOOL_CALLS);

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);

            List<Message> instructions = prompt.getInstructions();

            if (instructions.getLast() instanceof ToolResponseMessage) {
                return new ChatResponse(List.of(new Generation(new AssistantMessage(FINAL_ANSWER))));
            }

            AssistantMessage assistantMessage = AssistantMessage.builder()
                .content("")
                .toolCalls(toolCalls.get())
                .build();

            return new ChatResponse(List.of(new Generation(assistantMessage)));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.just(call(prompt));
        }

        @Override
        public ToolCallingChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        List<Prompt> getPrompts() {
            return List.copyOf(prompts);
        }

        void reset() {
            prompts.clear();
            toolCalls.set(APPROVAL_TOOL_CALLS);
        }

        /**
         * Sets the tool calls the model asks for in its first round.
         */
        void setToolCalls(List<AssistantMessage.ToolCall> toolCalls) {
            this.toolCalls.set(List.copyOf(toolCalls));
        }
    }

    @ComponentScan({
        "com.bytechef.component.ai.agent.action", "com.bytechef.component.ai.llm.facade",
        "com.bytechef.component.ai.agent.task", "com.bytechef.component.approval"
    })
    @TestConfiguration
    static class AiAgentChatActionIntTestConfiguration {

        @Bean
        AiAgentComponentHandler aiAgentComponentHandler(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager) {

            return new AiAgentComponentHandler(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> toolCallingManager, List.of());
        }

        @Bean
        Evaluator evaluator() {
            return SpelEvaluator.create();
        }

        @Bean
        JobService jobService() {
            return mock(JobService.class);
        }

        @Bean
        ScriptedChatModel scriptedChatModel() {
            return new ScriptedChatModel();
        }

        @Bean
        ComponentHandler testChannelComponentHandler() {
            ComponentDefinition componentDefinition = component("testChannel")
                .title("Test Channel")
                .clusterElements(
                    ComponentDsl.<ApprovalChannelFunction>clusterElement("approvalChannel")
                        .title("Test Channel")
                        .type(ApprovalChannelFunction.APPROVAL_CHANNELS)
                        .object(
                            () -> (inputParameters, connectionParameters, formUrl, context) -> DELIVERED_FORM_URLS.add(
                                formUrl)));

            return () -> componentDefinition;
        }

        @Bean
        ComponentHandler testModelComponentHandler(ScriptedChatModel scriptedChatModel) {
            ComponentDefinition componentDefinition = component("testModel")
                .title("Test Model")
                .clusterElements(
                    ComponentDsl.<ModelFunction>clusterElement("model")
                        .title("Model")
                        .type(ModelFunction.MODEL)
                        .object(
                            () -> (
                                inputParameters, connectionParameters,
                                responseFormatRequired) -> scriptedChatModel));

            return () -> componentDefinition;
        }

        @Bean
        ComponentHandler testQuestionComponentHandler() {
            ComponentDefinition componentDefinition = component("testQuestion")
                .title("Test Question")
                .clusterElements(
                    ComponentDsl.<MultipleConnectionsToolFunction>clusterElement("askQuestion")
                        .title("Ask Question")
                        .description("Asks the user a question and waits for the answer.")
                        .type(BaseToolFunction.TOOLS)
                        .object(() -> (
                            inputParameters, connectionParameters, extensions, componentConnections, context) -> {

                            ClusterElementContextAware clusterElementContextAware =
                                (ClusterElementContextAware) context;

                            ActionContext actionContext = clusterElementContextAware.toActionContext(
                                "testQuestion", 1, "askQuestion", null);

                            actionContext.suspend(
                                new ActionContext.Suspend(
                                    Map.of(MetadataConstants.STREAMING_RESUME, true),
                                    Instant.now()
                                        .plus(Duration.ofDays(1))));

                            return ToolSuspension.suspendedToolResult(actionContext);
                        }));

            return () -> componentDefinition;
        }

        /**
         * The workflow component, whose Call Workflow tool suspends the agent for a sub-workflow; a tool's workflow
         * uuid names the {@code aiagent_v1_subflow_<uuid>} test workflow.
         */
        @Bean
        ComponentHandler workflowComponentHandler() {
            SubflowDataSource subflowDataSource = new SubflowDataSource() {

                @Override
                public BaseProperty.@Nullable BaseValueProperty<?> getSubWorkflowInputSchema(String workflowUuid) {
                    return null;
                }

                @Override
                public BaseProperty.@Nullable BaseValueProperty<?> getSubWorkflowOutputSchema(String workflowUuid) {
                    return null;
                }

                @Override
                public List<SubflowEntry> getSubWorkflows(
                    PlatformType platformType, String triggerName, String search) {

                    return List.of();
                }
            };

            SubflowResolver subflowResolver = (workflowUuid, triggerName, editorEnvironment) -> new Subflow(
                encodeWorkflowId("aiagent_v1_subflow_" + workflowUuid), triggerName);

            SubflowSyncExecutor subflowSyncExecutor = new SubflowSyncExecutor() {

                @Override
                public @Nullable Object execute(
                    String workflowUuid, String triggerName, Map<String, ?> inputs, boolean editorEnvironment,
                    @Nullable Long callerJobId, @Nullable Long environmentId) {

                    throw new UnsupportedOperationException("The agent's sub-workflows run as their own jobs");
                }

                @Override
                public boolean isSyncJob(long jobId) {
                    return false;
                }

                @Override
                public int getMaxParallelAgentSubflows() {
                    return MAX_PARALLEL_AGENT_SUBFLOWS_OF_TEST.get();
                }
            };

            return new WorkflowComponentHandler(
                subflowDataSource, subflowResolver, subflowSyncExecutor, mock(SubflowAiAgentDataSource.class));
        }

        @Bean
        @Primary
        Tracer noopTracer() {
            return Tracer.NOOP;
        }

        @Bean
        ToolCallingManager toolCallingManager() {
            return DefaultToolCallingManager.builder()
                .toolCallbackResolver(new DelegatingToolCallbackResolver(List.of()))
                .build();
        }
    }
}
