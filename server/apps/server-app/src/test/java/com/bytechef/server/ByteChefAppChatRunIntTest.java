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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.chat.AppChatAnswerRegistry;
import com.bytechef.ee.automation.app.chat.AppChatAnswerSweepJob;
import com.bytechef.ee.automation.app.chat.AppChatListener;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileContentDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationRequestDTO;
import com.bytechef.ee.automation.app.dto.AppConversationSummaryDTO;
import com.bytechef.ee.automation.app.facade.AppChatFileFacade;
import com.bytechef.ee.automation.app.facade.AppConversationFacade;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppRunMetadata;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppConversationFileService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.util.WorkflowCallResults;
import com.bytechef.server.util.ScriptedModelServer;
import com.bytechef.server.util.ScriptedModelServer.ChatRequest;
import com.bytechef.server.util.ScriptedModelServer.Hold;
import com.bytechef.server.util.ScriptedModelServer.Message;
import com.bytechef.server.util.ScriptedModelServer.ToolCall;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({
    PostgreSQLContainerConfiguration.class, ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class
})
@TestInstance(Lifecycle.PER_CLASS)
@Timeout(180)
class ByteChefAppChatRunIntTest {

    private static final String ADDITION_TOOL_NAME = "MATHHELPER_ADDITION";
    private static final String ACCOUNT_LOGIN = "admin";
    private static final String AGENT_KEY = "assistant";
    private static final String APP_USER_LOGIN = "ana@example.com";
    private static final Map<String, Object> CALLER = Map.of("id", 7, "login", APP_USER_LOGIN);
    private static final String GET_TOOL_NAME = "HTTPCLIENT_GET";
    private static final Map<String, Object> NUMBERS = Map.of("firstNumber", 40, "secondNumber", 2);
    private static final byte[] PNG = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 1, 2, 3
    };
    private static final Map<String, Object> QUESTION = Map.of(
        "questions", List.of(
            Map.of(
                "header", "Color", "multiSelect", false, "options",
                List.of(
                    Map.of("description", "A cold color", "label", "Blue"),
                    Map.of("description", "A warm color", "label", "Red")),
                "question", "Which color do you want?")));
    private static final String QUESTION_TOOL_NAME = "AskUserQuestionTool";
    private static final String SUBTRACTION_TOOL_NAME = "MATHHELPER_SUBTRACTION";
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private static Path fileStorageDirectory;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private AiAgentFacade aiAgentFacade;

    @Autowired
    private AppAgentResolver appAgentResolver;

    @Autowired
    private AppAgentService appAgentService;

    @Autowired
    private AppChatAnswerSweepJob appChatAnswerSweepJob;

    @Autowired
    private AppChatAnswerRegistry appChatAnswerRegistry;

    @Autowired
    private AppChatFileFacade appChatFileFacade;

    @Autowired
    private AppConversationFacade appConversationFacade;

    @Autowired
    private AppConversationFileService appConversationFileService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private JobResumeFacade jobResumeFacade;

    @Autowired
    private JobService jobService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private SseStreamBridgeRegistry sseStreamBridgeRegistry;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private TempFileStorage tempFileStorage;

    @Autowired
    private WebhookWorkflowExecutor webhookWorkflowExecutor;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    private @Nullable AppPrincipal appPrincipal;
    private long connectionId;
    private @Nullable Long projectDeploymentId;
    private long projectId;
    private ScriptedModelServer scriptedModelServer;

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry dynamicPropertyRegistry) throws IOException {
        fileStorageDirectory = Files.createTempDirectory("app-chat-files");

        InetAddress loopbackAddress = InetAddress.getLoopbackAddress();

        dynamicPropertyRegistry.add(
            "bytechef.component.http.allowed-private-hosts", loopbackAddress::getHostAddress);
        dynamicPropertyRegistry.add("bytechef.file-storage.filesystem.basedir", fileStorageDirectory::toString);
    }

    @AfterAll
    static void deleteFileStorageDirectory() throws IOException {
        FileSystemUtils.deleteRecursively(fileStorageDirectory);
    }

    @BeforeAll
    void beforeAll() {
        scriptedModelServer = new ScriptedModelServer(objectMapper);

        authenticateAdmin();

        connectionId = workspaceConnectionFacade.create(
            Workspace.DEFAULT_WORKSPACE_ID,
            ConnectionDTO.builder()
                .authorizationType(AuthorizationType.BEARER_TOKEN)
                .componentName("ollama")
                .connectionVersion(1)
                .environmentId(Environment.DEVELOPMENT.ordinal())
                .name("Scripted model")
                .parameters(Map.of("url", scriptedModelServer.getUrl()))
                .build());
    }

    @AfterAll
    void afterAll() {
        scriptedModelServer.close();

        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void beforeEach() {
        authenticateAdmin();

        scriptedModelServer.reset();

        appPrincipal = null;
        projectDeploymentId = null;

        Project project = new Project();

        project.setName("Chat " + UUID.randomUUID());
        project.setWorkspaceId(Workspace.DEFAULT_WORKSPACE_ID);

        projectId = projectFacade.createProject(new ProjectDTO(project));
    }

    @AfterEach
    void afterEach() {
        scriptedModelServer.reset();

        try {
            if (appPrincipal != null) {
                appInstanceService.delete(appPrincipal.appInstanceId());
                appService.delete(appPrincipal.appId());
            }

            if (projectDeploymentId != null) {
                projectDeploymentFacade.deleteProjectDeployment(projectDeploymentId);
            }

            projectFacade.deleteProject(projectId);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void testTextArrivesInOrder() throws InterruptedException {
        ResolvedAgent resolvedAgent = deploy(createAgent("Teller"));

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " two", " three", " four");

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = send(resolvedAgent, "conversation", "Count", recordingBridge);

        assertThat(hold.awaitReached()).isTrue();

        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(recordingBridge.getTexts()).containsExactly("One"));

        assertThat(getStatus(jobId)).isEqualTo(Job.Status.STARTED);

        hold.release();

        awaitStatus(jobId, Job.Status.COMPLETED);
        recordingBridge.awaitEnd("complete");

        assertThat(recordingBridge.getTexts()).containsExactly("One", " two", " three", " four");

        List<ChatRequest> requests = scriptedModelServer.getRequests();

        assertThat(requests).singleElement()
            .extracting(ChatRequest::stream)
            .isEqualTo(true);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testReplyIsReadFromTheJob(boolean streamResponse) {
        AiAgentDTO aiAgent = createAgent("Adder");

        addTool(aiAgent, "addition", false);
        updateSettings(aiAgent, Map.of(AiAgentConstants.STREAM_RESPONSE, streamResponse));

        ResolvedAgent resolvedAgent = deploy(aiAgent);

        scriptedModelServer.answerTextAndToolCalls("Let me add.", new ToolCall(ADDITION_TOOL_NAME, NUMBERS));
        scriptedModelServer.answerText("The sum", " is 42.");

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = send(resolvedAgent, "conversation", "Add 40 and 2", recordingBridge);

        awaitStatus(jobId, Job.Status.COMPLETED);
        recordingBridge.awaitEnd("complete");

        assertThat(readReply(jobId)).isEqualTo("The sum is 42.");

        List<String> texts = recordingBridge.getTexts();

        if (streamResponse) {
            assertThat(String.join("", texts)).isEqualTo("Let me add.\n\nThe sum is 42.");
        } else {
            assertThat(texts).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testApprovalSuspendsTheStream(boolean streamResponse) {
        AiAgentDTO aiAgent = createApprovalAgent();

        updateSettings(aiAgent, Map.of(AiAgentConstants.STREAM_RESPONSE, streamResponse));

        ResolvedAgent resolvedAgent = deploy(aiAgent);

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = sendUntilApproval(resolvedAgent, "conversation", recordingBridge);

        assertThat(recordingBridge.getEnds()).containsExactly("suspend");
        assertThat(scriptedModelServer.getRequests()).hasSize(1);
        assertThat(JobSuspends.isAwaitingApproval(jobService.getJob(jobId))).isTrue();
    }

    @Test
    void testDroppedQuestionDoesNotResumeTheJob() {
        ResolvedAgent resolvedAgent = deploy(createAgent("Asker"));

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = sendUntilQuestion(resolvedAgent, "conversation", recordingBridge);

        assertThat(recordingBridge.getEnds()).containsExactly("suspend");
        assertThat(recordingBridge.getEventTypes()).contains("ask_user_question");

        await().during(Duration.ofSeconds(7))
            .atMost(Duration.ofSeconds(20))
            .untilAsserted(() -> {
                assertThat(getStatus(jobId)).isEqualTo(Job.Status.WAITING);
                assertThat(isWaitingForAnAnswerInTheChat(jobId)).isTrue();
                assertThat(scriptedModelServer.getRequests()).hasSize(1);
            });
    }

    @Test
    void testWaitingJobStopsAndClosesItsApproval() {
        ResolvedAgent resolvedAgent = deploy(createApprovalAgent());

        long jobId = sendUntilApproval(resolvedAgent, "conversation", new RecordingBridge());

        String jobResumeId = getJobResumeId(jobId);

        stop(jobId);

        awaitStatus(jobId, Job.Status.STOPPED);

        assertThat(JobSuspends.isStoppedWhileWaiting(jobService.getJob(jobId))).isTrue();
        assertThat(resume(jobResumeId)).isEqualTo(JobResumeOutcome.GONE);
        assertThat(getStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(scriptedModelServer.getRequests()).hasSize(1);
    }

    @Test
    void testStopReachesTheCalledAgent() {
        AiAgentDTO calledAgent = createApprovalAgent();
        AiAgentDTO callingAgent = createCallingAgent(calledAgent);

        ResolvedAgent resolvedAgent = deploy(callingAgent);

        scriptedModelServer.answerToolCalls(new ToolCall(getAgentToolName(calledAgent), Map.of("message", "Add")));
        scriptedModelServer.answerToolCalls(new ToolCall(ADDITION_TOOL_NAME, NUMBERS));

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = send(resolvedAgent, "conversation", "Ask the other agent", recordingBridge);

        long calledJobId = awaitCalledJob(jobId);

        await().atMost(TIMEOUT)
            .untilAsserted(
                () -> assertThat(JobSuspends.isAwaitingApproval(jobService.getJob(calledJobId))).isTrue());

        String jobResumeId = getJobResumeId(calledJobId);

        stop(jobId);

        awaitStatus(jobId, Job.Status.STOPPED);
        awaitStatus(calledJobId, Job.Status.STOPPED);

        assertThat(JobSuspends.isStoppedWhileWaiting(jobService.getJob(calledJobId))).isTrue();
        assertThat(resume(jobResumeId)).isEqualTo(JobResumeOutcome.GONE);
    }

    @Test
    void testNextMessageWorksAfterAStopAtAnApproval() {
        ResolvedAgent resolvedAgent = deploy(createApprovalAgent());

        sendWithATool(resolvedAgent, "conversation");

        long jobId = sendUntilApproval(resolvedAgent, "conversation", new RecordingBridge());

        stop(jobId);

        awaitStatus(jobId, Job.Status.STOPPED);

        assertNextMessageWorks(resolvedAgent, "conversation");
    }

    @Test
    void testNextMessageWorksAfterAStopAtAQuestion() {
        ResolvedAgent resolvedAgent = deploy(createApprovalAgent());

        sendWithATool(resolvedAgent, "conversation");

        long jobId = sendUntilQuestion(resolvedAgent, "conversation", new RecordingBridge());

        stop(jobId);

        awaitStatus(jobId, Job.Status.STOPPED);

        assertNextMessageWorks(resolvedAgent, "conversation");
    }

    @Test
    void testNextMessageWorksAfterAStopWhileAToolRuns() throws InterruptedException {
        AiAgentDTO aiAgent = createAgent("Fetcher");

        addTool(aiAgent, "subtraction", false);
        addGetTool(aiAgent);

        ResolvedAgent resolvedAgent = deploy(aiAgent);

        sendWithATool(resolvedAgent, "conversation");

        Hold hold = scriptedModelServer.holdTool();

        scriptedModelServer.answerToolCalls(new ToolCall(GET_TOOL_NAME, Map.of()));

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = send(resolvedAgent, "conversation", "Fetch it", recordingBridge);

        assertThat(hold.awaitReached()).isTrue();

        stop(jobId);

        awaitStatus(jobId, Job.Status.STOPPED);

        hold.release();

        recordingBridge.awaitEnd("complete");

        assertNextMessageWorks(resolvedAgent, "conversation");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "=1+1", "${x}", "Say ${chat_1.message} and =fromAi('a')", "{\"a\": \"${x}\"}"
    })
    void testUserTextIsNotEvaluated(String text) {
        ResolvedAgent resolvedAgent = deploy(createAgent("Teller"));

        scriptedModelServer.answerText("Fine.");

        long jobId = send(resolvedAgent, "conversation", text, new RecordingBridge());

        awaitStatus(jobId, Job.Status.COMPLETED);

        List<ChatRequest> requests = scriptedModelServer.getRequests();

        ChatRequest request = requests.getFirst();

        List<Message> messages = request.messages();

        Message userMessage = messages.getLast();

        assertThat(userMessage.role()).isEqualTo("user");
        assertThat(userMessage.content()).isEqualTo(
            text.replace('{', ' ')
                .replace('}', ' '));
    }

    @Test
    void testCalledAgentKeepsTheStream() {
        AiAgentDTO calledAgent = createAgent("Helper");
        AiAgentDTO callingAgent = createCallingAgent(calledAgent);

        ResolvedAgent resolvedAgent = deploy(callingAgent);

        scriptedModelServer.answerTextAndToolCalls(
            "I ask the helper.", new ToolCall(getAgentToolName(calledAgent), Map.of("message", "Help")));
        scriptedModelServer.answerText("The helper", " answers.");
        scriptedModelServer.answerText("It said", " yes.");

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = send(resolvedAgent, "conversation", "Ask the helper", recordingBridge);

        awaitStatus(jobId, Job.Status.COMPLETED);
        recordingBridge.awaitEnd("complete");

        assertThat(readReply(jobId)).isEqualTo("It said yes.");
        assertThat(recordingBridge.getEnds()).containsOnly("complete");
        assertThat(String.join("", recordingBridge.getTexts())).startsWith("I ask the helper.")
            .endsWith("It said yes.");
        assertThat(scriptedModelServer.getRequests()).hasSize(3);
    }

    @Test
    void testFailedLinkLeavesNoJob() {
        ResolvedAgent resolvedAgent = deploy(createAgent("Teller"));

        long jobCount = countJobs();
        long principalJobCount = countPrincipalJobs();

        RecordingBridge recordingBridge = new RecordingBridge();

        assertThatThrownBy(() -> send(resolvedAgent, "conversation", "Hello", recordingBridge, jobId -> {
            throw new IllegalStateException("link failed");
        }))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("link failed");

        assertThat(countJobs()).isEqualTo(jobCount);
        assertThat(countPrincipalJobs()).isEqualTo(principalJobCount);
        assertThat(recordingBridge.getEvents()).isEmpty();
        assertThat(recordingBridge.getEnds()).isEmpty();
        assertThat(scriptedModelServer.getRequests()).isEmpty();
    }

    @Test
    void testAnswerIsStored() {
        AiAgentDTO aiAgent = createAgent("Adder");

        addTool(aiAgent, "addition", false);

        createApp(aiAgent);

        AppChatDTO chat = asPerson(() -> appConversationFacade.getChat(AGENT_KEY));

        assertThat(chat.agentLabel()).isEqualTo("Adder");
        assertThat(chat.conversation()).isNull();
        assertThat(chat.remembers()).isTrue();

        scriptedModelServer.answerTextAndToolCalls("Let me add.", new ToolCall(ADDITION_TOOL_NAME, NUMBERS));
        scriptedModelServer.answerText("The sum", " is 42.");

        String conversationId = newId();

        AppConversationMessageDTO answer = sendToApp(conversationId, "Add 40 and 2");

        assertThat(answer.role()).isEqualTo(AppConversationMessageRole.ASSISTANT);

        assertAnswer(
            conversationId, AppConversationMessageState.COMPLETED, null, "Let me add.\n\nThe sum is 42.");

        scriptedModelServer.answerText("Still here.");

        sendToApp(conversationId, "Are you there?");

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "Still here.");

        AppChatDTO continuedChat = asPerson(() -> appConversationFacade.getChat(AGENT_KEY));

        AppConversationDTO conversation = Objects.requireNonNull(continuedChat.conversation());

        assertThat(conversation.id()).isEqualTo(conversationId);
        assertThat(conversation.messages()).extracting(AppConversationMessageDTO::text)
            .containsExactly("Add 40 and 2", "Let me add.\n\nThe sum is 42.", "Are you there?", "Still here.");
        assertThat(getLastModelMessages()).contains("Add 40 and 2", "The sum is 42.", "Are you there?");
    }

    @Test
    void testFilesReachTheAgentAndTheirCopiesAreDeleted() throws InterruptedException {
        createApp(createAgent("Reader"));

        AppChatFileDTO textFile = upload("list.csv", "city;people\nZagreb;767131".getBytes(StandardCharsets.UTF_8));
        AppChatFileDTO pictureFile = upload("dot.png", PNG);

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " city");

        String conversationId = newId();

        sendToApp(conversationId, "How many cities?", List.of(textFile.id(), pictureFile.id()));

        assertThat(hold.awaitReached()).isTrue();

        List<ChatRequest> requests = scriptedModelServer.getRequests();

        ChatRequest chatRequest = requests.getLast();

        List<Message> modelMessages = chatRequest.messages();

        Message modelMessage = modelMessages.getLast();

        assertThat(modelMessage.content()).contains("How many cities?", "Zagreb;767131");
        assertThat(modelMessage.imageCount()).isEqualTo(1);

        List<FileEntry> runFiles = getRunFiles(conversationId);

        assertThat(runFiles).hasSize(2)
            .allSatisfy(runFile -> assertThat(tempFileStorage.getContentLength(runFile)).isPositive());

        hold.release();

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "One city");

        awaitDeletion(conversationId, runFiles);

        AppConversationDTO conversation = asPerson(() -> appConversationFacade.getConversation(conversationId));

        assertThat(conversation.messages()).extracting(AppConversationMessageDTO::files)
            .containsExactly(List.of(textFile, pictureFile), List.of());

        AppChatFileContentDTO pictureContent = asPerson(() -> appChatFileFacade.getFile(pictureFile.id()));

        assertThat(pictureContent.content()).isEqualTo(PNG);
        assertThatThrownBy(() -> sendToApp(conversationId, "Again", List.of(textFile.id())))
            .isInstanceOf(ConfigurationException.class);

        asPerson(() -> {
            appConversationFacade.deleteConversation(conversationId);

            return true;
        });

        await().atMost(TIMEOUT)
            .untilAsserted(() -> {
                sweepAnswers();

                assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_conversation_file", Long.class))
                    .isZero();
            });
    }

    @Test
    void testCopiesAreDeletedWhenThePersonStopsTheAnswer() throws InterruptedException {
        createApp(createAgent("Reader"));

        AppChatFileDTO file = upload("notes.txt", "Milk".getBytes(StandardCharsets.UTF_8));

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " two");

        String conversationId = newId();

        sendToApp(conversationId, "Count", List.of(file.id()));

        assertThat(hold.awaitReached()).isTrue();

        List<FileEntry> runFiles = getRunFiles(conversationId);

        assertThat(runFiles).hasSize(1);

        asPerson(() -> {
            appConversationFacade.stopAnswer(conversationId);

            return true;
        });

        assertAnswer(conversationId, AppConversationMessageState.STOPPED, AppConversationEndReason.PERSON, "One");

        hold.release();

        awaitDeletion(conversationId, runFiles);
        assertNextAnswerWorks(conversationId);
    }

    @Test
    void testToolGetsThePersonInTheChat() {
        AiAgentDTO aiAgent = createAgent("Own rows");

        addToolOfThePerson(aiAgent, false);
        addElement(
            aiAgent, AiAgentElement.KIND_TOOL, null,
            Map.of(
                "actionName", "subtraction", "componentName", "mathHelper", "componentVersion", 1, "parameters",
                Map.of("firstNumber", "${__caller.id}", "secondNumber", -4000), "requiresApproval", false));
        createApp(aiAgent);

        scriptedModelServer.answerToolCalls(
            new ToolCall(GET_TOOL_NAME, Map.of("queryParameters", Map.of("owner", List.of("bob@example.com")))),
            new ToolCall(SUBTRACTION_TOOL_NAME, Map.of("firstNumber", 1)));
        scriptedModelServer.answerText("Your", " rows.");

        String conversationId = newId();

        sendToApp(conversationId, "Show the rows of ${__caller.login}");

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "Your rows.");

        AppUser appUser = Objects.requireNonNull(appPrincipal.user());

        assertThat(scriptedModelServer.getToolQueries()).as("messages %s", getLastModelMessages())
            .singleElement(InstanceOfAssertFactories.STRING)
            .isEqualTo("owner=" + APP_USER_LOGIN);
        assertThat(getLastModelMessages())
            .anyMatch(message -> message.contains(String.valueOf(appUser.id() + 4000)))
            .noneMatch(message -> message.contains(APP_USER_LOGIN));
    }

    @ParameterizedTest
    @CsvSource({
        "true,false", "false,true", "false,false"
    })
    void testToolOfThePersonIsRefusedInOtherRuns(boolean startedFromApp, boolean callerSent) {
        AiAgentDTO aiAgent = createAgent("Own rows");

        addToolOfThePerson(aiAgent, false);

        ResolvedAgent resolvedAgent = deploy(aiAgent);

        scriptedModelServer.answerToolCalls(new ToolCall(GET_TOOL_NAME, Map.of()));
        scriptedModelServer.answerText("No rows.");

        long jobId = send(
            resolvedAgent, "conversation", "Show my rows", new RecordingBridge(), createdJobId -> {},
            callerSent ? Map.of(JobInputConstants.CALLER_INPUT, CALLER) : Map.of(), startedFromApp);

        awaitStatus(jobId, Job.Status.COMPLETED);

        assertThat(scriptedModelServer.getToolQueries()).isEmpty();
        assertThat(getLastModelMessages()).anyMatch(message -> message.contains("This tool was not run."));
    }

    @Test
    void testToolOfThePersonIsRefusedInACalledAgent() {
        AiAgentDTO calledAgent = createAgent("Own rows");

        addToolOfThePerson(calledAgent, false);
        createApp(createCallingAgent(calledAgent));

        scriptedModelServer.answerToolCalls(new ToolCall(getAgentToolName(calledAgent), Map.of("message", "Help")));
        scriptedModelServer.answerToolCalls(new ToolCall(GET_TOOL_NAME, Map.of()));
        scriptedModelServer.answerText("No rows.");
        scriptedModelServer.answerText("It has none.");

        String conversationId = newId();

        sendToApp(conversationId, "Show my rows");

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "It has none.");

        assertThat(scriptedModelServer.getToolQueries()).isEmpty();
    }

    @Test
    void testToolGetsThePersonAfterAnApproval() {
        AiAgentDTO aiAgent = createAgent("Own rows");

        addToolOfThePerson(aiAgent, true);
        addElement(aiAgent, AiAgentElement.KIND_APPROVAL_GATE, null, Map.of());

        ResolvedAgent resolvedAgent = deploy(aiAgent);

        scriptedModelServer.answerToolCalls(new ToolCall(GET_TOOL_NAME, Map.of()));
        scriptedModelServer.answerText("Your rows.");

        long jobId = send(
            resolvedAgent, "conversation", "Show my rows", new RecordingBridge(), createdJobId -> {},
            Map.of(JobInputConstants.CALLER_INPUT, CALLER), true);

        awaitStatus(jobId, Job.Status.WAITING);

        assertThat(scriptedModelServer.getToolQueries()).isEmpty();

        assertThat(resume(approvalTokens.toSignedToken(getJobResumeId(jobId), Duration.ofMinutes(5))))
            .isEqualTo(JobResumeOutcome.OK);

        awaitStatus(jobId, Job.Status.COMPLETED);

        assertThat(scriptedModelServer.getToolQueries()).singleElement(InstanceOfAssertFactories.STRING)
            .isEqualTo("owner=" + APP_USER_LOGIN);
    }

    @ParameterizedTest
    @CsvSource({
        "true, APPROVED, The sum is 42.", "false, REJECTED, I did not add them."
    })
    void testAnswerGoesOnAfterTheDecision(boolean approved, AppConversationRequestState state, String reply) {
        createApp(createApprovalAgent());
        signInWithAnAccount();

        scriptedModelServer.answerToolCalls(new ToolCall(ADDITION_TOOL_NAME, NUMBERS));

        String conversationId = newId();

        sendToApp(conversationId, "Add 40 and 2");

        AppConversationRequestDTO request = awaitRequest(conversationId);

        assertThat(request.kind()).isEqualTo(AppConversationRequestKind.APPROVAL);
        assertThat(request.decider()).isEqualTo(AppConversationRequestDecider.PERSON);
        assertThat(request.needsForm()).isFalse();
        assertThat(request.title()).contains(ADDITION_TOOL_NAME);

        long jobId = getAnswerJobId(conversationId);

        assertThat(getStatus(jobId)).isEqualTo(Job.Status.WAITING);

        RecordingListener recordingListener = listen(conversationId);

        scriptedModelServer.answerText(reply);

        AppChatRequestDecision decision = new AppChatRequestDecision(approved, null);

        AppConversationMessageDTO answer = answerRequest(conversationId, request, decision);

        assertThat(answer.requests()).extracting(AppConversationRequestDTO::state)
            .containsExactly(state);

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, reply);
        assertThat(getAnswerJobId(conversationId)).isEqualTo(jobId);
        assertThat(getLastMessage(conversationId).requests()).extracting(AppConversationRequestDTO::state)
            .containsExactly(state);
        assertThatThrownBy(() -> answerRequest(conversationId, request, decision))
            .isInstanceOf(ConfigurationException.class);

        assertThat(recordingListener.closed).isTrue();
        assertThat(listen(conversationId).snapshots).containsExactly(reply);

        assertNextAnswerWorks(conversationId);
    }

    @Test
    void testDecisionMadeElsewhereClosesTheRequest() {
        createApp(createApprovalAgent());

        scriptedModelServer.answerToolCalls(new ToolCall(ADDITION_TOOL_NAME, NUMBERS));

        String conversationId = newId();

        sendToApp(conversationId, "Add 40 and 2");
        awaitRequest(conversationId);

        scriptedModelServer.answerText("The sum is 42.");

        String jobResumeId = getJobResumeId(getAnswerJobId(conversationId));

        assertThat(resume(approvalTokens.toSignedToken(jobResumeId, Duration.ofMinutes(5))))
            .isEqualTo(JobResumeOutcome.OK);

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "The sum is 42.");
        assertThat(getLastMessage(conversationId).requests()).extracting(AppConversationRequestDTO::state)
            .containsExactly(AppConversationRequestState.CLOSED);
    }

    @Test
    void testWaitingAnswerIsStoppedByThePerson() {
        createApp(createApprovalAgent());

        scriptedModelServer.answerToolCalls(new ToolCall(ADDITION_TOOL_NAME, NUMBERS));

        String conversationId = newId();

        sendToApp(conversationId, "Add 40 and 2");
        awaitRequest(conversationId);
        stopAnswer(conversationId);

        assertAnswer(conversationId, AppConversationMessageState.STOPPED, AppConversationEndReason.PERSON, "");
        assertThat(getLastMessage(conversationId).requests()).extracting(AppConversationRequestDTO::state)
            .containsExactly(AppConversationRequestState.CLOSED);

        Job job = jobService.getJob(getAnswerJobId(conversationId));

        assertThat(job.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(JobSuspends.isStoppedWhileWaiting(job)).isTrue();

        assertNextAnswerWorks(conversationId);
    }

    @Test
    void testAnswerGoesOnAfterAQuestion() {
        createApp(createAgent("Asker"));
        signInWithAnAccount();

        scriptedModelServer.answerToolCalls(new ToolCall(QUESTION_TOOL_NAME, QUESTION));

        String conversationId = newId();

        sendToApp(conversationId, "Paint it");

        AppConversationRequestDTO request = awaitRequest(conversationId);

        assertThat(request.kind()).isEqualTo(AppConversationRequestKind.QUESTION);
        assertThat(request.questions()).extracting(AppConversationRequestContent.Question::text)
            .containsExactly("Which color do you want?");

        scriptedModelServer.answerText("It is red now.");

        answerRequest(
            conversationId, request,
            new AppChatRequestDecision(null, List.of(new AppChatRequestDecision.Answer(List.of(1), null))));

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "It is red now.");
        assertThat(getLastModelMessages()).anyMatch(message -> message.contains("Red"));
        assertNextAnswerWorks(conversationId);
    }

    @Test
    void testQuestionWithoutABridgeEnds() throws InterruptedException {
        AiAgentDTO aiAgent = createAgent("Fetcher");

        addGetTool(aiAgent);

        createApp(aiAgent);

        Hold hold = scriptedModelServer.holdTool();

        scriptedModelServer.answerToolCalls(new ToolCall(GET_TOOL_NAME, Map.of()));
        scriptedModelServer.answerToolCalls(new ToolCall(QUESTION_TOOL_NAME, QUESTION));
        scriptedModelServer.answerText("Without an answer.");

        String conversationId = newId();

        sendToApp(conversationId, "Fetch it and ask");

        assertThat(hold.awaitReached()).isTrue();

        clearBridges();

        hold.release();

        await().atMost(Duration.ofSeconds(90))
            .untilAsserted(() -> {
                AppConversationMessageDTO answer = getLastMessage(conversationId);

                assertThat(
                    answer.state() == AppConversationMessageState.COMPLETED || !answer.requests()
                        .isEmpty()).isTrue();
            });

        stopAnswer(conversationId);
    }

    @Test
    void testAnswerWaitsForTheApprovalOfACalledAgent() {
        AiAgentDTO calledAgent = createApprovalAgent();

        createApp(createCallingAgent(calledAgent));

        scriptedModelServer.answerToolCalls(new ToolCall(getAgentToolName(calledAgent), Map.of("message", "Add")));
        scriptedModelServer.answerToolCalls(new ToolCall(ADDITION_TOOL_NAME, NUMBERS));

        String conversationId = newId();

        sendToApp(conversationId, "Ask the other agent");

        long jobId = getAnswerJobId(conversationId);

        long calledJobId = awaitCalledJob(jobId);

        awaitStatus(calledJobId, Job.Status.WAITING);
        sweepAnswers();

        AppConversationMessageDTO answer = getLastMessage(conversationId);

        assertThat(answer.state()).isEqualTo(AppConversationMessageState.RUNNING);
        assertThat(answer.requests()).isEmpty();

        scriptedModelServer.answerText("The sum is 42.");
        scriptedModelServer.answerText("The other agent says 42.");

        assertThat(resume(approvalTokens.toSignedToken(getJobResumeId(calledJobId), Duration.ofMinutes(5))))
            .isEqualTo(JobResumeOutcome.OK);

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "The other agent says 42.");
    }

    @Test
    void testTimeLimitStopsTheCalledAgentToo() throws InterruptedException {
        AiAgentDTO calledAgent = createAgent("Fetcher");

        addGetTool(calledAgent);

        createApp(createCallingAgent(calledAgent));

        Hold hold = scriptedModelServer.holdTool();

        scriptedModelServer.answerToolCalls(new ToolCall(getAgentToolName(calledAgent), Map.of("message", "Fetch")));
        scriptedModelServer.answerToolCalls(new ToolCall(GET_TOOL_NAME, Map.of()));

        String conversationId = newId();

        sendToApp(conversationId, "Ask the other agent");

        assertThat(hold.awaitReached()).isTrue();

        long jobId = getAnswerJobId(conversationId);

        long calledJobId = awaitCalledJob(jobId);

        sweepAnswers();

        assertThat(getStatus(calledJobId)).isEqualTo(Job.Status.STARTED);

        jdbcTemplate.update(
            "UPDATE app_conversation_message SET created_date = created_date - INTERVAL '11 minutes' WHERE job_id = ?",
            jobId);

        sweepAnswers();

        assertAnswer(conversationId, AppConversationMessageState.STOPPED, AppConversationEndReason.TIME_LIMIT, "");
        awaitStatus(calledJobId, Job.Status.STOPPED);

        hold.release();
    }

    @Test
    void testStoppedAnswerIsFollowedByAnother() throws InterruptedException {
        createApp(createAgent("Teller"));

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " two");

        String conversationId = newId();

        sendToApp(conversationId, "Count");

        assertThat(hold.awaitReached()).isTrue();

        asPerson(() -> {
            appConversationFacade.stopAnswer(conversationId);

            return true;
        });

        assertAnswer(conversationId, AppConversationMessageState.STOPPED, AppConversationEndReason.PERSON, "One");

        hold.release();

        assertNextAnswerWorks(conversationId);
    }

    @Test
    void testDeletedConversationStopsAndLeavesNothing() throws InterruptedException {
        createApp(createAgent("Teller"));

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " two");

        String conversationId = newId();

        sendToApp(conversationId, "Count");

        assertThat(hold.awaitReached()).isTrue();

        long jobId = getAnswerJobId(conversationId);

        List<AppConversationSummaryDTO> conversations = asPerson(
            () -> appConversationFacade.getConversations(AGENT_KEY));

        assertThat(conversations).extracting(AppConversationSummaryDTO::title)
            .containsExactly("Count");

        asPerson(() -> {
            appConversationFacade.deleteConversation(conversationId);

            return true;
        });

        assertThat(asPerson(() -> appConversationFacade.getConversations(AGENT_KEY))).isEmpty();
        assertThatThrownBy(() -> asPerson(() -> appConversationFacade.getConversation(conversationId)))
            .isInstanceOf(ConfigurationException.class);

        hold.release();

        awaitStatus(jobId, Job.Status.STOPPED);

        await().atMost(TIMEOUT)
            .untilAsserted(() -> {
                sweepAnswers();

                assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_conversation", Long.class)).isZero();
            });

        String nextConversationId = newId();

        assertNextAnswerWorks(nextConversationId);
    }

    @Test
    void testTextArrivesOverTheStream() throws InterruptedException {
        createApp(createAgent("Teller"));

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " two", " three");

        String conversationId = newId();

        AppConversationMessageDTO answer = sendToApp(conversationId, "Count");

        RecordingListener recordingListener = listen(conversationId);

        assertThat(hold.awaitReached()).isTrue();

        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(recordingListener.getText()).isEqualTo("One"));

        RecordingListener lateRecordingListener = listen(conversationId);

        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(lateRecordingListener.snapshots).containsExactly("One"));

        assertThat(recordingListener.ends).isEmpty();
        assertThat(getLastMessage(conversationId)
            .state()).isEqualTo(AppConversationMessageState.RUNNING);

        hold.release();

        AppConversationMessageDTO endedAnswer = new AppConversationMessageDTO(
            answer.id(), AppConversationMessageRole.ASSISTANT, AppConversationMessageState.COMPLETED, null,
            "One two three", List.of(), List.of());

        for (RecordingListener currentRecordingListener : List.of(recordingListener, lateRecordingListener)) {
            await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(currentRecordingListener.ends).containsExactly(endedAnswer));

            assertThat(currentRecordingListener.getText()).isEqualTo("One two three");
        }

        assertThat(getLastMessage(conversationId)).isEqualTo(endedAnswer);
        assertThat(listen(conversationId).snapshots).containsExactly("One two three");
    }

    @Test
    void testAnswerSurvivesALostBridge() throws InterruptedException {
        createApp(createAgent("Teller"));

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " two");

        String conversationId = newId();

        sendToApp(conversationId, "Count");

        assertThat(hold.awaitReached()).isTrue();

        loseLiveText();

        RecordingListener recordingListener = listen(conversationId);

        hold.release();

        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(recordingListener.ends).extracting(AppConversationMessageDTO::text)
                .containsExactly("One two"));

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "One two");
    }

    @Test
    void testAnswerWorksAfterOneThatWasCutByARestart() throws InterruptedException {
        createApp(createAgent("Teller"));

        Hold hold = scriptedModelServer.answerTextWithHoldAfterTheFirstPiece("One", " two");

        String conversationId = newId();

        sendToApp(conversationId, "Count");

        assertThat(hold.awaitReached()).isTrue();

        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(getLastMessage(conversationId)
                .text()).isEqualTo("One"));

        loseLiveText();

        RecordingListener recordingListener = listen(conversationId);

        jdbcTemplate.update(
            "UPDATE app_conversation_message SET created_date = created_date - INTERVAL '11 minutes' WHERE state = 0");

        sweepAnswers();

        assertAnswer(
            conversationId, AppConversationMessageState.STOPPED, AppConversationEndReason.TIME_LIMIT, "One");

        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(recordingListener.ends).extracting(AppConversationMessageDTO::state)
                .containsExactly(AppConversationMessageState.STOPPED));

        hold.release();

        assertNextAnswerWorks(conversationId);
    }

    @ParameterizedTest
    @CsvSource({
        "chatMemory/v2, chatMemory/v2, true", "chatMemory/v2, chatMemory/v1, true",
        "chatMemory/v2, inMemoryChatMemory/v1, false", "chatMemory/v2, inMemoryChatMemory/v2, false"
    })
    void testMemoryOfEachKindWorksAndTheBuiltInOneIsDeletedWithTheConversation(
        String generatedType, String type, boolean deleted) {

        AiAgentDTO aiAgent = createApprovalAgent();

        ResolvedAgent resolvedAgent = createApp(aiAgent);

        replaceInWorkflow(resolvedAgent, "\"" + generatedType, "\"" + type);

        String conversationId = newId();

        scriptedModelServer.answerToolCalls(
            new ToolCall(SUBTRACTION_TOOL_NAME, Map.of("firstNumber", 44, "secondNumber", 2)));
        scriptedModelServer.answerText("The difference is 42.");

        sendToApp(conversationId, "Subtract 2 from 44");

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "The difference is 42.");

        scriptedModelServer.answerToolCalls(new ToolCall(ADDITION_TOOL_NAME, NUMBERS));

        sendToApp(conversationId, "Add 40 and 2");
        awaitRequest(conversationId);
        stopAnswer(conversationId);

        assertAnswer(conversationId, AppConversationMessageState.STOPPED, AppConversationEndReason.PERSON, "");

        assertNextAnswerWorks(conversationId);

        assertThat(getLastModelMessages()).contains("Subtract 2 from 44", "The difference is 42.");

        String memoryKey = jdbcTemplate.queryForObject(
            "SELECT memory_key FROM app_conversation WHERE public_id = ?", String.class, conversationId);

        if (!deleted) {
            assertThat(memoryKey).isNull();

            return;
        }

        assertThat(countMemoryRows(memoryKey)).isPositive();

        jdbcTemplate.update(
            "UPDATE app_conversation SET app_instance_id = NULL WHERE public_id = ?", conversationId);

        sweepAnswers();

        assertThat(countMemoryRows(memoryKey)).isZero();
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_conversation WHERE public_id = ?", Long.class, conversationId)).isZero();
    }

    private void
        addElement(AiAgentDTO aiAgent, String kind, @Nullable Long referenceId, Map<String, Object> parameters) {
        AiAgent agent = aiAgent.agent();

        aiAgentFacade.addAgentElement(
            agent.getId(), kind, referenceId, parameters,
            AiAgentElement.KIND_MODEL.equals(kind) ? connectionId : null);
    }

    private void addGetTool(AiAgentDTO aiAgent) {
        addElement(
            aiAgent, AiAgentElement.KIND_TOOL, null,
            Map.of(
                "actionName", "get", "componentName", "httpClient", "componentVersion", 1, "parameters",
                Map.of("uri", scriptedModelServer.getToolUrl()), "requiresApproval", false));
    }

    private void addToolOfThePerson(AiAgentDTO aiAgent, boolean requiresApproval) {
        addElement(
            aiAgent, AiAgentElement.KIND_TOOL, null,
            Map.of(
                "actionName", "get", "componentName", "httpClient", "componentVersion", 1, "parameters",
                Map.of(
                    "queryParameters", Map.of("owner", List.of("${__caller.login}")),
                    "uri", scriptedModelServer.getToolUrl()),
                "requiresApproval", requiresApproval));
    }

    private void addTool(AiAgentDTO aiAgent, String actionName, boolean requiresApproval) {
        addElement(
            aiAgent, AiAgentElement.KIND_TOOL, null,
            Map.of(
                "actionName", actionName, "componentName", "mathHelper", "componentVersion", 1, "parameters",
                Map.of(
                    "firstNumber", "=fromAi('firstNumber', 'NUMBER', {'required': true})",
                    "secondNumber", "=fromAi('secondNumber', 'NUMBER', {'required': true})"),
                "requiresApproval", requiresApproval));
    }

    private void assertNextMessageWorks(ResolvedAgent resolvedAgent, String conversationId) {
        scriptedModelServer.answerText("Still", " here.");

        RecordingBridge recordingBridge = new RecordingBridge();

        long jobId = send(resolvedAgent, conversationId, "Are you there?", recordingBridge);

        awaitStatus(jobId, Job.Status.COMPLETED);
        recordingBridge.awaitEnd("complete");

        assertThat(readReply(jobId)).isEqualTo("Still here.");

        List<ChatRequest> requests = scriptedModelServer.getRequests();

        ChatRequest lastRequest = requests.getLast();

        List<Message> messages = lastRequest.messages();

        assertThat(messages).extracting(Message::content)
            .contains("Subtract 2 from 44", "The difference is 42.", "Are you there?");
        assertThat(findBrokenToolCalls(messages)).as("messages %s", messages)
            .isEmpty();
    }

    private void assertAnswer(
        String conversationId, AppConversationMessageState state, @Nullable AppConversationEndReason endReason,
        String text) {

        await().atMost(TIMEOUT)
            .untilAsserted(() -> {
                AppConversationMessageDTO answer = getLastMessage(conversationId);

                assertThat(answer.state()).isEqualTo(state);
                assertThat(answer.endReason()).isEqualTo(endReason);
                assertThat(answer.text()).isEqualTo(text);
            });
    }

    private void assertNextAnswerWorks(String conversationId) {
        scriptedModelServer.answerText("Still", " here.");

        sendToApp(conversationId, "Are you there?");

        assertAnswer(conversationId, AppConversationMessageState.COMPLETED, null, "Still here.");

        List<ChatRequest> requests = scriptedModelServer.getRequests();

        ChatRequest lastRequest = requests.getLast();

        List<Message> messages = lastRequest.messages();

        assertThat(findBrokenToolCalls(messages)).as("messages %s", messages)
            .isEmpty();
    }

    private AppConversationMessageDTO answerRequest(
        String conversationId, AppConversationRequestDTO request, AppChatRequestDecision decision) {

        return asPerson(() -> appConversationFacade.answerRequest(conversationId, request.id(), decision));
    }

    private <T> T asPerson(Supplier<T> supplier) {
        return SecurityUtils.runAs(
            UsernamePasswordAuthenticationToken.authenticated(
                Objects.requireNonNull(appPrincipal), null, List.of(new SimpleGrantedAuthority("ROLE_APP"))),
            supplier);
    }

    private static List<String> findBrokenToolCalls(List<Message> messages) {
        List<String> brokenToolCalls = new ArrayList<>();
        int openToolCallCount = 0;

        for (Message message : messages) {
            if ("tool".equals(message.role())) {
                openToolCallCount--;

                if (openToolCallCount < 0) {
                    brokenToolCalls.add("a result without a call: " + message);

                    openToolCallCount = 0;
                }

                continue;
            }

            if (openToolCallCount > 0) {
                brokenToolCalls.add("a call without a result before: " + message);
            }

            List<String> toolCallNames = message.toolCallNames();

            openToolCallCount = toolCallNames.size();
        }

        if (openToolCallCount > 0) {
            brokenToolCalls.add("a call without a result at the end");
        }

        return brokenToolCalls;
    }

    private static void authenticateAdmin() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
    }

    private long awaitCalledJob(long jobId) {
        await().atMost(TIMEOUT)
            .untilAsserted(
                () -> assertThat(JobSuspends.fetchRunningSubflowJobIds(jobService.getJob(jobId))).hasSize(1));

        List<Long> calledJobIds = JobSuspends.fetchRunningSubflowJobIds(jobService.getJob(jobId));

        return calledJobIds.getFirst();
    }

    private void awaitDeletion(String conversationId, List<FileEntry> runFiles) {
        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(getRunFiles(conversationId)).isEmpty());

        assertThat(runFiles).allSatisfy(
            runFile -> assertThatThrownBy(() -> tempFileStorage.getInputStream(runFile))
                .isInstanceOf(FileStorageException.class));
    }

    private AppConversationRequestDTO awaitRequest(String conversationId) {
        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(getLastMessage(conversationId).requests()).hasSize(1));

        AppConversationMessageDTO answer = getLastMessage(conversationId);

        assertThat(answer.state()).isEqualTo(AppConversationMessageState.RUNNING);

        List<AppConversationRequestDTO> requests = answer.requests();

        return requests.getFirst();
    }

    private void awaitStatus(long jobId, Job.Status status) {
        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(getStatus(jobId)).isEqualTo(status));
    }

    private void clearBridges() {
        Object bridgeCache = Objects.requireNonNull(ReflectionTestUtils.getField(sseStreamBridgeRegistry, "bridges"));

        Map<?, ?> bridges = Objects.requireNonNull(ReflectionTestUtils.invokeMethod(bridgeCache, "asMap"));

        assertThat(bridges).isNotEmpty();

        bridges.clear();
    }

    private long countJobs() {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM job", Long.class));
    }

    private long countMemoryRows(@Nullable String memoryKey) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "SELECT (SELECT COUNT(*) FROM ai_session WHERE id = ?) + " +
                    "(SELECT COUNT(*) FROM spring_ai_chat_memory WHERE conversation_id = ?)",
                Long.class, memoryKey, memoryKey));
    }

    private long countPrincipalJobs() {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM principal_job", Long.class));
    }

    private AiAgentDTO createAgent(String title) {
        AiAgentDTO aiAgent = aiAgentFacade.createAgent(title, "", Workspace.DEFAULT_WORKSPACE_ID, projectId);

        addElement(
            aiAgent, AiAgentElement.KIND_MODEL, null,
            Map.of("model", ScriptedModelServer.MODEL_NAME, "provider", "ollama"));

        return aiAgent;
    }

    private ResolvedAgent createApp(AiAgentDTO aiAgent) {
        ResolvedAgent resolvedAgent = deploy(aiAgent);

        ProjectDTO project = projectFacade.getProject(projectId);

        AgentNeed agentNeed = new AgentNeed(UUID.fromString(project.uuid()), getWorkflowUuid(aiAgent), null);

        AppNeeds needs = new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(AGENT_KEY, agentNeed));

        long deploymentId = resolvedAgent.projectDeploymentId();
        long userId = Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT MIN(id) FROM \"user\"", Long.class));

        App app = new App();

        app.setKind(AppKind.BYTECHEF);
        app.setName("Chat " + UUID.randomUUID());
        app.setOwnerUserId(userId);
        app.setProjectId(projectId);

        App savedApp = appService.create(app);

        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(savedApp.getId());
        appVersion.setNeeds(needs);
        appVersion.setProjectVersion(
            Objects.requireNonNull(
                jdbcTemplate.queryForObject(
                    "SELECT project_version FROM project_deployment WHERE id = ?", Integer.class, deploymentId)));

        appVersionService.create(appVersion);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(savedApp.getId());
        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setOwnerUserId(userId);
        appInstance.setProjectDeploymentId(deploymentId);
        appInstance.setUserAuthMode(AppUserAuthMode.REQUIRED);
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        AppInstance savedAppInstance = appInstanceService.create(appInstance);

        appAgentService.confirm(savedAppInstance.getId(), AGENT_KEY, agentNeed, null);
        appInstanceService.updateEnabled(savedAppInstance.getId(), true);

        appPrincipal = new AppPrincipal(
            TenantContext.getCurrentTenantId(), savedApp.getId(), savedAppInstance.getId(),
            Workspace.DEFAULT_WORKSPACE_ID, Environment.DEVELOPMENT, new AppUser(userId, APP_USER_LOGIN));

        return resolvedAgent;
    }

    private AiAgentDTO createApprovalAgent() {
        AiAgentDTO aiAgent = createAgent("Careful adder");

        addTool(aiAgent, "subtraction", false);
        addTool(aiAgent, "addition", true);
        addElement(aiAgent, AiAgentElement.KIND_APPROVAL_GATE, null, Map.of());

        return aiAgent;
    }

    private AiAgentDTO createCallingAgent(AiAgentDTO calledAgent) {
        AiAgentDTO callingAgent = createAgent("Caller");

        AiAgent agent = calledAgent.agent();

        addElement(callingAgent, AiAgentElement.KIND_SUB_AGENT, agent.getId(), Map.of());

        return callingAgent;
    }

    private ResolvedAgent deploy(AiAgentDTO aiAgent) {
        projectFacade.publishProjectWithDraftWorkflows(projectId, null, false);

        List<String> workflowUuids = aiAgentFacade.getAgents(Workspace.DEFAULT_WORKSPACE_ID)
            .stream()
            .filter(workspaceAgent -> workspaceAgent.projectId() == projectId)
            .map(ByteChefAppChatRunIntTest::getWorkflowUuid)
            .toList();

        DeployProjectResultDTO deployProjectResult = projectDeploymentFacade.deployProject(
            projectId, null, workflowUuids, List.of(), Map.of());

        assertThat(deployProjectResult.unresolvedConnections()).isEmpty();

        long deploymentId = Objects.requireNonNull(deployProjectResult.projectDeploymentId());

        projectDeploymentId = deploymentId;

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        ProjectDTO project = projectFacade.getProject(projectId);

        Optional<ResolvedAgent> resolvedAgent = appAgentResolver.resolve(
            Workspace.DEFAULT_WORKSPACE_ID, Environment.DEVELOPMENT, deploymentId,
            new AgentNeed(UUID.fromString(project.uuid()), getWorkflowUuid(aiAgent), null));

        return resolvedAgent.orElseThrow();
    }

    private RecordingListener listen(String conversationId) {
        RecordingListener recordingListener = new RecordingListener();

        asPerson(() -> appConversationFacade.listen(conversationId, recordingListener));

        return recordingListener;
    }

    private void loseLiveText() {
        clearBridges();

        appChatAnswerRegistry.stop();
    }

    private String getAgentToolName(AiAgentDTO aiAgent) {
        AiAgent agent = aiAgent.agent();

        String name = agent.getName();

        return name.replace('-', '_');
    }

    private long getAnswerJobId(String conversationId) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "SELECT MAX(job_id) FROM app_conversation_message WHERE conversation_id = " +
                    "(SELECT id FROM app_conversation WHERE public_id = ?)",
                Long.class, conversationId));
    }

    private AppConversationMessageDTO getLastMessage(String conversationId) {
        AppConversationDTO conversation = asPerson(() -> appConversationFacade.getConversation(conversationId));

        List<AppConversationMessageDTO> messages = conversation.messages();

        return messages.getLast();
    }

    private List<String> getLastModelMessages() {
        List<ChatRequest> requests = scriptedModelServer.getRequests();

        ChatRequest lastRequest = requests.getLast();

        List<Message> messages = lastRequest.messages();

        return messages.stream()
            .map(Message::content)
            .toList();
    }

    private String getJobResumeId(long jobId) {
        Job job = jobService.getJob(jobId);

        return String.valueOf(job.getMetadata(MetadataConstants.JOB_RESUME_ID));
    }

    private List<FileEntry> getRunFiles(String conversationId) {
        Long id = Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "SELECT id FROM app_conversation WHERE public_id = ?", Long.class, conversationId));

        List<AppConversationFile> files = appConversationFileService.getRunFiles(id, Long.MAX_VALUE);

        return files.stream()
            .map(AppConversationFile::getRunFile)
            .toList();
    }

    private Job.Status getStatus(long jobId) {
        Job job = jobService.getJob(jobId);

        return job.getStatus();
    }

    private static String getWorkflowUuid(AiAgentDTO aiAgent) {
        AiAgent agent = aiAgent.agent();

        return String.valueOf(agent.getProjectWorkflowUuid());
    }

    private boolean isWaitingForAnAnswerInTheChat(long jobId) {
        Job job = jobService.getJob(jobId);

        return JobSuspends.isAwaitingQuestionInStream(job);
    }

    private @Nullable Object readReply(long jobId) {
        Optional<Object> output = WorkflowCallResults.fetchCallableResponseOutput(
            jobService.getJob(jobId), taskExecutionService, taskFileStorage);

        return output.map(outputValue -> ((Map<?, ?>) outputValue).get("message"))
            .orElse(null);
    }

    private void replaceInWorkflow(ResolvedAgent resolvedAgent, String text, String replacement) {
        Workflow workflow = workflowService.getWorkflow(resolvedAgent.workflowId());

        String definition = workflow.getDefinition();

        assertThat(definition).contains(text);

        workflowService.update(
            resolvedAgent.workflowId(), definition.replace(text, replacement), workflow.getVersion());
    }

    private JobResumeOutcome resume(String jobResumeId) {
        return SecurityUtils.runAsSystem(() -> jobResumeFacade.resumeJob(jobResumeId, Map.of("approved", true)));
    }

    private long send(
        ResolvedAgent resolvedAgent, String conversationId, String message, SseStreamBridge sseStreamBridge) {

        return send(resolvedAgent, conversationId, message, sseStreamBridge, jobId -> {});
    }

    private long send(
        ResolvedAgent resolvedAgent, String conversationId, String message, SseStreamBridge sseStreamBridge,
        LongConsumer jobCreatedCallback) {

        return send(resolvedAgent, conversationId, message, sseStreamBridge, jobCreatedCallback, Map.of(), true);
    }

    private long send(
        ResolvedAgent resolvedAgent, String conversationId, String message, SseStreamBridge sseStreamBridge,
        LongConsumer jobCreatedCallback, Map<String, ?> additionalInputs, boolean startedFromApp) {

        AppPrincipal appPrincipal = new AppPrincipal(
            TenantContext.getCurrentTenantId(), 1L, 1L, Workspace.DEFAULT_WORKSPACE_ID, Environment.DEVELOPMENT,
            newAppUser());

        Map<String, Object> inputs = new HashMap<>(resolvedAgent.deploymentInputs());

        inputs.put(
            resolvedAgent.triggerName(),
            Map.of("attachments", List.of(), "conversationId", conversationId, "message", message));
        inputs.put(JobInputConstants.TRIGGER_NAME_INPUT, resolvedAgent.triggerName());
        inputs.putAll(additionalInputs);

        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
            appPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_APP")));

        return SecurityUtils.runAs(
            authentication,
            () -> webhookWorkflowExecutor.executeStreamed(
                resolvedAgent.workflowId(), resolvedAgent.projectDeploymentId(), PlatformType.AUTOMATION, inputs,
                startedFromApp ? AppRunMetadata.of(appPrincipal) : Map.of(), sseStreamBridge, jobCreatedCallback));
    }

    private AppConversationMessageDTO sendToApp(String conversationId, String text) {
        return sendToApp(conversationId, text, List.of());
    }

    private AppConversationMessageDTO sendToApp(String conversationId, String text, List<String> fileIds) {
        return asPerson(() -> appConversationFacade.sendMessage(AGENT_KEY, conversationId, newId(), text, fileIds));
    }

    private long sendUntilApproval(
        ResolvedAgent resolvedAgent, String conversationId, RecordingBridge recordingBridge) {

        scriptedModelServer.answerToolCalls(new ToolCall(ADDITION_TOOL_NAME, NUMBERS));

        long jobId = send(resolvedAgent, conversationId, "Add 40 and 2", recordingBridge);

        awaitStatus(jobId, Job.Status.WAITING);
        recordingBridge.awaitEnd("suspend");

        return jobId;
    }

    private long sendUntilQuestion(
        ResolvedAgent resolvedAgent, String conversationId, RecordingBridge recordingBridge) {

        scriptedModelServer.answerToolCalls(new ToolCall(QUESTION_TOOL_NAME, QUESTION));

        long jobId = send(resolvedAgent, conversationId, "Paint it", recordingBridge);

        awaitStatus(jobId, Job.Status.WAITING);
        recordingBridge.awaitEnd("suspend");

        return jobId;
    }

    private void sendWithATool(ResolvedAgent resolvedAgent, String conversationId) {
        scriptedModelServer.answerToolCalls(
            new ToolCall(SUBTRACTION_TOOL_NAME, Map.of("firstNumber", 44, "secondNumber", 2)));
        scriptedModelServer.answerText("The difference is 42.");

        long jobId = send(resolvedAgent, conversationId, "Subtract 2 from 44", new RecordingBridge());

        awaitStatus(jobId, Job.Status.COMPLETED);
    }

    private void signInWithAnAccount() {
        AppPrincipal currentAppPrincipal = Objects.requireNonNull(appPrincipal);

        Long userId = Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT id FROM \"user\" WHERE login = ?", Long.class, ACCOUNT_LOGIN));

        appPrincipal = new AppPrincipal(
            currentAppPrincipal.tenantId(), currentAppPrincipal.appId(), currentAppPrincipal.appInstanceId(),
            currentAppPrincipal.workspaceId(), currentAppPrincipal.environment(), new AppUser(userId, ACCOUNT_LOGIN));
    }

    private void stopAnswer(String conversationId) {
        asPerson(() -> {
            appConversationFacade.stopAnswer(conversationId);

            return true;
        });
    }

    private void stop(long jobId) {
        SecurityUtils.runAsSystem(() -> {
            if (!jobResumeFacade.cancelApproval(jobId) && !jobResumeFacade.cancelSuspendedJob(jobId)) {
                jobFacade.stopJob(jobId);
            }

            return null;
        });
    }

    private void sweepAnswers() {
        AppChatAnswerSweepJob targetAppChatAnswerSweepJob = AopTestUtils.getTargetObject(appChatAnswerSweepJob);

        targetAppChatAnswerSweepJob.sweepAnswers();
    }

    private AppChatFileDTO upload(String name, byte[] content) {
        return asPerson(
            () -> appChatFileFacade.uploadFile(
                AGENT_KEY, name, OptionalLong.of(content.length), new ByteArrayInputStream(content)));
    }

    private void updateSettings(AiAgentDTO aiAgent, Map<String, Object> settings) {
        AiAgent agent = aiAgent.agent();

        aiAgentFacade.updateAgentSettings(agent.getId(), settings);
    }

    private static AppUser newAppUser() {
        return new AppUser(1L, APP_USER_LOGIN);
    }

    private static String newId() {
        return String.valueOf(UUID.randomUUID());
    }

    private static final class RecordingBridge implements SseStreamBridge {

        private final List<String> ends = new CopyOnWriteArrayList<>();
        private final List<Object> events = new CopyOnWriteArrayList<>();

        @Override
        public void onEvent(Object payload) {
            events.add(payload);
        }

        @Override
        public void onComplete() {
            ends.add("complete");
        }

        @Override
        public void onSuspend() {
            ends.add("suspend");
        }

        @Override
        public void onError(Throwable throwable) {
            ends.add("error: " + throwable.getMessage());
        }

        void awaitEnd(String end) {
            await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(ends).contains(end));
        }

        List<String> getEnds() {
            return List.copyOf(ends);
        }

        List<Object> getEvents() {
            return List.copyOf(events);
        }

        List<String> getEventTypes() {
            return events.stream()
                .filter(Map.class::isInstance)
                .map(event -> String.valueOf(((Map<?, ?>) event).get("__eventType")))
                .toList();
        }

        List<String> getTexts() {
            return events.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
        }
    }

    private static final class RecordingListener implements AppChatListener {

        private final List<AppConversationMessageDTO> ends = new CopyOnWriteArrayList<>();
        private final List<String> snapshots = new CopyOnWriteArrayList<>();
        private final StringBuffer textBuffer = new StringBuffer();
        private volatile boolean closed;

        @Override
        public void onSnapshot(AppConversationMessageDTO answer) {
            textBuffer.setLength(0);
            textBuffer.append(answer.text());

            snapshots.add(answer.text());
        }

        @Override
        public void onText(int offset, String text) {
            assertThat(offset).isEqualTo(textBuffer.length());

            textBuffer.append(text);
        }

        @Override
        public void onWorking() {
            assertThat(ends).isEmpty();
        }

        @Override
        public void onEnd(AppConversationMessageDTO answer) {
            ends.add(answer);
        }

        @Override
        public void onClose() {
            closed = true;

            assertThat(ends).isEmpty();
        }

        String getText() {
            return textBuffer.toString();
        }
    }
}
