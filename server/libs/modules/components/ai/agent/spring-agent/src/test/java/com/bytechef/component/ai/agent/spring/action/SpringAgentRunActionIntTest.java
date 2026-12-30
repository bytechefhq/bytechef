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

package com.bytechef.component.ai.agent.spring.action;

import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.SPRING_AGENT;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.RUN;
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
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.ai.agent.AiAgentComponentHandler;
import com.bytechef.component.ai.agent.spring.SpringAgentComponentHandler;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.test.config.ComponentTestIntConfiguration;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.worker.task.handler.AbstractTaskHandler;
import com.bytechef.task.dispatcher.suspend.SuspendTaskDispatcherPreSendProcessor;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import com.bytechef.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Tracer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.resolution.DelegatingToolCallbackResolver;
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
        ComponentTestIntConfiguration.class, SpringAgentRunActionIntTest.SpringAgentRunActionIntTestConfiguration.class
    },
    properties = {
        "bytechef.file-storage.provider=jdbc", "bytechef.public-url=http://localhost:9555",
        "bytechef.script.runners.graalvm.enabled=true", "bytechef.workflow.repository.classpath.enabled=true"
    })
class SpringAgentRunActionIntTest {

    private static final long ENVIRONMENT_ID = 0L;
    private static final long MODEL_CONNECTION_ID = 1L;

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

    private JobResumeFacade jobResumeFacade;
    private JobService jobService;
    private JobSyncExecutor jobSyncExecutor;
    private TaskExecutionService taskExecutionService;
    private TaskFileStorage taskFileStorage;

    @BeforeEach
    void beforeEach() {
        scriptedChatModel.reset();

        Connection connection = new Connection();

        connection.setComponentName("testModel");
        connection.setConnectionVersion(1);
        connection.setId(MODEL_CONNECTION_ID);
        connection.setParameters(Map.of());

        when(connectionService.getConnection(MODEL_CONNECTION_ID)).thenReturn(connection);

        doAnswer(invocation -> {
            dataStorageValues.put(getDataStorageEntryKey(invocation), invocation.getArgument(4));

            return null;
        }).when(dataStorage)
            .put(anyString(), any(), anyString(), anyString(), any(), anyLong(), any());

        when(dataStorage.fetch(anyString(), any(), anyString(), anyString(), anyLong(), any()))
            .thenAnswer(invocation -> Optional.ofNullable(dataStorageValues.get(getDataStorageEntryKey(invocation))));

        ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());
        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();
        TaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();
        Evaluator evaluator = SpelEvaluator.create();

        jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, objectMapper));
        taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);
        taskFileStorage = new TaskFileStorageImpl(new Base64FileStorageService());

        AsyncMessageBroker asyncMessageBroker = new AsyncMessageBroker(environment);

        ApplicationEventPublisher eventPublisher = createEventPublisher(asyncMessageBroker);

        List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors = List.of(
            new SuspendTaskDispatcherPreSendProcessor(eventPublisher, jobService, taskStateFacade, null),
            new ModelConnectionTaskDispatcherPreSendProcessor());

        JobFacade jobFacade = new JobFacadeImpl(
            eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);

        StaticListableBeanFactory approvalTokensBeanFactory = new StaticListableBeanFactory();

        approvalTokensBeanFactory.addBean("approvalTokens", approvalTokens);

        StaticListableBeanFactory meterRegistryBeanFactory = new StaticListableBeanFactory();

        jobResumeFacade = new JobResumeFacadeImpl(
            event -> {}, approvalTokensBeanFactory.getBeanProvider(ApprovalTokens.class), jobFacade, jobService,
            meterRegistryBeanFactory.getBeanProvider(MeterRegistry.class), TransactionOperations.withoutTransaction(),
            taskExecutionService, taskStateFacade, mock(TempFileStorage.class));

        jobSyncExecutor = new JobSyncExecutor(
            contextService, evaluator, event -> {}, new JobFacadeFactoryImpl(), jobService, -1, asyncMessageBroker,
            List.of(),
            List.of(
                (taskCompletionHandler, taskDispatcher) -> new SuspendTaskCompletionHandler(
                    contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage,
                    taskStateFacade)),
            List.of(), taskDispatcherPreSendProcessors, List.of(), taskExecutionService, taskExecutor,
            taskHandlerMap::get, taskFileStorage, -1, workflowService);
    }

    @Test
    void testParallelAgentsPauseTheJobOneAfterTheOther() {
        scriptedChatModel.answer("refund", prompt -> askForApproval(prompt, "refund"));
        scriptedChatModel.answer("fees", prompt -> askForApproval(prompt, "fees"));
        scriptedChatModel.answer("reply", prompt -> text("reply to " + lastText(prompt)));

        Job job = execute("springagent_v1_approval", Map.of());

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);

        String firstJobResumeId = getJobResumeId(job);

        assertThat(resume(job, true)).isEqualTo(JobResumeOutcome.OK);

        long jobId = Objects.requireNonNull(job.getId());

        awaitNextPause(jobId, firstJobResumeId);

        assertThat(scriptedChatModel.getRunCount("reply")).isZero();
        assertThat(resume(jobService.getJob(jobId), false)).isEqualTo(JobResumeOutcome.OK);

        String answer = awaitAnswer(jobId);

        assertThat(answer)
            .startsWith("reply to ")
            .contains("\"approved\":true", "\"approved\":false");
        assertThat(scriptedChatModel.getRunCount("reply")).isEqualTo(1);
    }

    @Test
    void testARetriedTaskGoesOnAfterTheFinishedAgent() {
        AtomicInteger editorCount = new AtomicInteger();

        scriptedChatModel.answer("writer", prompt -> text("a poem"));
        scriptedChatModel.answer("editor", prompt -> {
            if (editorCount.getAndIncrement() == 0) {
                throw new IllegalStateException("model is down");
            }

            return text("done: " + lastText(prompt));
        });

        Job job = execute("springagent_v1_retry", Map.of());

        assertThat(awaitAnswer(Objects.requireNonNull(job.getId()))).isEqualTo("done: Edit a poem");
        assertThat(scriptedChatModel.getRunCount("writer")).isEqualTo(1);
        assertThat(scriptedChatModel.getRunCount("editor")).isEqualTo(2);
    }

    @Test
    void testAnAgentCallsASpringAgentAsATool() {
        scriptedChatModel.answer("boss", prompt -> {
            if (getToolResponse(prompt) != null) {
                return text("boss heard " + getToolResponse(prompt));
            }

            return callTool("experts");
        });
        scriptedChatModel.answer("reader", prompt -> text("notes"));
        scriptedChatModel.answer("expert", prompt -> text("expert on " + lastText(prompt)));

        Job job = execute("springagent_v1_tool", Map.of("customer", "Ana"));

        assertThat(awaitAnswer(Objects.requireNonNull(job.getId()))).contains("expert on notes for Ana");
    }

    @Test
    void testAgentsOfToolsPauseTheJobOneAfterTheOther() {
        for (String side : List.of("left", "right")) {
            scriptedChatModel.answer(side + "Boss", prompt -> {
                String toolResponse = getToolResponse(prompt);

                return toolResponse == null ? callTool("cashiers") : text(side + " boss heard " + toolResponse);
            });
            scriptedChatModel.answer(side + "Reader", prompt -> text(side + " bill"));
            scriptedChatModel.answer(side + "Payer", prompt -> askForApproval(prompt, side + " payer"));
        }

        scriptedChatModel.answer("reply", prompt -> text("reply to " + lastText(prompt)));

        Job job = execute("springagent_v1_tool_approval", Map.of());

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);

        String firstJobResumeId = getJobResumeId(job);
        long jobId = Objects.requireNonNull(job.getId());

        assertThat(resume(job, true)).isEqualTo(JobResumeOutcome.OK);

        awaitNextPause(jobId, firstJobResumeId);

        assertThat(scriptedChatModel.getRunCount("reply")).isZero();
        assertThat(resume(jobService.getJob(jobId), false)).isEqualTo(JobResumeOutcome.OK);

        String answer = awaitAnswer(jobId);

        assertThat(answer).startsWith("reply to ")
            .contains("left boss heard", "left payer", "right boss heard", "right payer")
            .containsPattern("approved\\W+true")
            .containsPattern("approved\\W+false");

        for (String side : List.of("left", "right")) {
            assertThat(scriptedChatModel.getRunCount(side + "Reader")).isEqualTo(1);
            assertThat(scriptedChatModel.getRunCount(side + "Payer")).isEqualTo(2);
            assertThat(scriptedChatModel.getRunCount(side + "Boss")).isEqualTo(2);
        }
    }

    @Test
    void testOnlyTheAgentWithTheFileReadsIt() {
        scriptedChatModel.answer("reader", prompt -> text("ok"));
        scriptedChatModel.answer("writer", prompt -> text("ok"));

        FileEntry fileEntry = new Base64FileStorageService().storeFileContent("test", "note.txt", "buy milk");

        Job job = execute("springagent_v1_attachments", Map.of("note", fileEntry));

        awaitAnswer(Objects.requireNonNull(job.getId()));

        assertThat(scriptedChatModel.getLastText("reader")).contains("Read", "buy milk");
        assertThat(scriptedChatModel.getLastText("writer")).isEqualTo("Write");
    }

    @Test
    void testAScriptCallsAnAiAgentAndASpringAgent() {
        scriptedChatModel.answer("planner", prompt -> text("outline of " + lastText(prompt)));
        scriptedChatModel.answer("poet", prompt -> text("[" + lastText(prompt) + "]"));
        scriptedChatModel.answer("narrator", prompt -> text("[" + lastText(prompt) + "]"));
        scriptedChatModel.answer("editor", prompt -> text("edited " + lastText(prompt)));

        Job job = execute("springagent_v1_script", Map.of());

        assertThat(awaitAnswer(Objects.requireNonNull(job.getId()))).isEqualTo(
            "edited [Poem for outline of Plan autumn] + [Story for outline of Plan autumn]");
    }

    @Test
    void testAnAgentCalledFromAScriptCannotPauseTheRun() {
        scriptedChatModel.answer("cashier", prompt -> askForApproval(prompt, "cashier"));

        Job job = execute("springagent_v1_script_approval", Map.of());

        long jobId = Objects.requireNonNull(job.getId());

        await()
            .atMost(Duration.ofSeconds(20))
            .untilAsserted(() -> assertThat(jobService.getJob(jobId)
                .getStatus()).isEqualTo(Job.Status.FAILED));

        ExecutionError executionError = taskExecutionService.getJobTaskExecutions(jobId)
            .getFirst()
            .getError();

        assertThat(executionError.getMessage()).contains("called from code cannot pause the run");
        assertThat(scriptedChatModel.getRunCount("cashier")).isEqualTo(1);
    }

    private Job execute(String workflowName, Map<String, ?> inputs) {
        Base64.Encoder encoder = Base64.getEncoder();

        return jobSyncExecutor.execute(
            new JobParametersDTO(
                encoder.encodeToString(workflowName.getBytes(StandardCharsets.UTF_8)), inputs,
                Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true)),
            false);
    }

    private JobResumeOutcome resume(Job job, boolean approved) {
        return jobResumeFacade.resumeJob(getSignedResumeToken(job), Map.of("approved", approved));
    }

    private void awaitNextPause(long jobId, String previousJobResumeId) {
        await()
            .atMost(Duration.ofSeconds(20))
            .until(() -> {
                Job job = jobService.getJob(jobId);

                String jobResumeId = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);

                return job.getStatus() == Job.Status.WAITING && jobResumeId != null &&
                    !jobResumeId.equals(previousJobResumeId);
            });
    }

    private String awaitAnswer(long jobId) {
        await()
            .atMost(Duration.ofSeconds(20))
            .until(() -> {
                Job job = jobService.getJob(jobId);

                assertThat(job.getStatus()).isNotEqualTo(Job.Status.FAILED);

                return job.getStatus() == Job.Status.COMPLETED && job.getOutputs() != null;
            });

        Job job = jobService.getJob(jobId);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(Objects.requireNonNull(job.getOutputs()));

        return String.valueOf(outputs.get("answer"));
    }

    private static AssistantMessage askForApproval(Prompt prompt, String name) {
        String toolResponse = getToolResponse(prompt);

        return toolResponse == null ? callTool("requestApproval") : text(name + " " + toolResponse);
    }

    private static AssistantMessage callTool(String toolName) {
        return AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("call_" + toolName, "function", toolName, "{}")))
            .build();
    }

    private static AssistantMessage text(String text) {
        return new AssistantMessage(text);
    }

    private static @Nullable String getToolResponse(Prompt prompt) {
        List<Message> instructions = prompt.getInstructions();

        if (instructions.getLast() instanceof ToolResponseMessage toolResponseMessage) {
            List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();

            ToolResponseMessage.ToolResponse toolResponse = toolResponses.getFirst();

            return toolResponse.responseData();
        }

        return null;
    }

    private static String lastText(Prompt prompt) {
        List<Message> instructions = prompt.getInstructions();

        Message message = instructions.getLast();

        return Objects.requireNonNull(message.getText());
    }

    private void prepareResume(ResumeJobEvent resumeJobEvent) {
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

    private static class ModelConnectionTaskDispatcherPreSendProcessor implements TaskDispatcherPreSendProcessor {

        @Override
        public TaskExecution process(TaskExecution taskExecution) {
            taskExecution.putMetadata(MetadataConstants.CONNECTION_IDS,
                Map.of(
                    "model_1", MODEL_CONNECTION_ID, "model_2", MODEL_CONNECTION_ID, "model_3", MODEL_CONNECTION_ID));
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

    /**
     * Answers each agent by the system prompt it has in the test workflows.
     */
    static class ScriptedChatModel implements ChatModel {

        private final Map<String, Function<Prompt, AssistantMessage>> answers = new ConcurrentHashMap<>();
        private final Map<String, List<Prompt>> prompts = new ConcurrentHashMap<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            SystemMessage systemMessage = prompt.getSystemMessage();

            String agentName = Objects.requireNonNull(systemMessage.getText())
                .trim();

            List<Prompt> agentPrompts = prompts.computeIfAbsent(agentName, key -> new CopyOnWriteArrayList<>());

            agentPrompts.add(prompt);

            Function<Prompt, AssistantMessage> answer = Objects.requireNonNull(
                answers.get(agentName), () -> "No answer for " + agentName);

            return new ChatResponse(List.of(new Generation(answer.apply(prompt))));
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

        void answer(String agentName, Function<Prompt, AssistantMessage> answer) {
            answers.put(agentName, answer);
        }

        String getLastText(String agentName) {
            List<Prompt> agentPrompts = prompts.getOrDefault(agentName, List.of());

            return lastText(agentPrompts.getLast());
        }

        int getRunCount(String agentName) {
            List<Prompt> agentPrompts = prompts.getOrDefault(agentName, List.of());

            return agentPrompts.size();
        }

        void reset() {
            answers.clear();
            prompts.clear();
        }
    }

    @ComponentScan({
        "com.bytechef.component.ai.llm.facade", "com.bytechef.component.approval", "com.bytechef.component.script"
    })
    @TestConfiguration
    static class SpringAgentRunActionIntTestConfiguration {

        @Bean
        Evaluator evaluator() {
            return SpelEvaluator.create();
        }

        @Bean
        ScriptedChatModel scriptedChatModel() {
            return new ScriptedChatModel();
        }

        @Bean("aiAgent_v1_ComponentHandler")
        AiAgentComponentHandler aiAgentComponentHandler(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager) {

            return new AiAgentComponentHandler(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> toolCallingManager, List.of());
        }

        @Bean(SPRING_AGENT + "_v1_ComponentHandler")
        SpringAgentComponentHandler springAgentComponentHandler(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager, Evaluator evaluator) {

            return new SpringAgentComponentHandler(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> toolCallingManager, List.of(), evaluator);
        }

        @Bean(SPRING_AGENT + "/v1/" + RUN)
        TaskHandler<?> springAgentRunTaskHandler(ActionDefinitionFacade actionDefinitionFacade) {
            return new AbstractTaskHandler(SPRING_AGENT, 1, RUN, actionDefinitionFacade) {};
        }

        @Bean
        ComponentHandler testChannelComponentHandler() {
            ComponentDefinition componentDefinition = component("testChannel")
                .title("Test Channel")
                .clusterElements(
                    ComponentDsl.<ApprovalChannelFunction>clusterElement("approvalChannel")
                        .title("Test Channel")
                        .type(ApprovalChannelFunction.APPROVAL_CHANNELS)
                        .object(() -> (inputParameters, connectionParameters, formUrl, context) -> formUrl));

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
