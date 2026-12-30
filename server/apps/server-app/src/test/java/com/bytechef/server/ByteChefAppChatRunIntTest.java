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
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppRunMetadata;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.util.WorkflowCallResults;
import com.bytechef.server.util.ScriptedModelServer;
import com.bytechef.server.util.ScriptedModelServer.ChatRequest;
import com.bytechef.server.util.ScriptedModelServer.Hold;
import com.bytechef.server.util.ScriptedModelServer.Message;
import com.bytechef.server.util.ScriptedModelServer.ToolCall;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.LongConsumer;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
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
    private static final String APP_USER_LOGIN = "ana@example.com";
    private static final String GET_TOOL_NAME = "HTTPCLIENT_GET";
    private static final Map<String, Object> NUMBERS = Map.of("firstNumber", 40, "secondNumber", 2);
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

    @Autowired
    private AiAgentFacade aiAgentFacade;

    @Autowired
    private AppAgentResolver appAgentResolver;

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
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private WebhookWorkflowExecutor webhookWorkflowExecutor;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    private long connectionId;
    private @Nullable Long projectDeploymentId;
    private long projectId;
    private ScriptedModelServer scriptedModelServer;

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

    private void awaitStatus(long jobId, Job.Status status) {
        await().atMost(TIMEOUT)
            .untilAsserted(() -> assertThat(getStatus(jobId)).isEqualTo(status));
    }

    private long countJobs() {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM job", Long.class));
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

    private String getAgentToolName(AiAgentDTO aiAgent) {
        AiAgent agent = aiAgent.agent();

        String name = agent.getName();

        return name.replace('-', '_');
    }

    private String getJobResumeId(long jobId) {
        Job job = jobService.getJob(jobId);

        return String.valueOf(job.getMetadata(MetadataConstants.JOB_RESUME_ID));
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

        return JobSuspends.isWaitingOnSuspend(job) &&
            Boolean.TRUE.equals(job.getMetadata(MetadataConstants.STREAMING_RESUME));
    }

    private @Nullable Object readReply(long jobId) {
        Optional<Object> output = WorkflowCallResults.fetchCallableResponseOutput(
            jobService.getJob(jobId), taskExecutionService, taskFileStorage);

        return output.map(outputValue -> ((Map<?, ?>) outputValue).get("message"))
            .orElse(null);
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

        AppPrincipal appPrincipal = new AppPrincipal(
            TenantContext.getCurrentTenantId(), 1L, 1L, Workspace.DEFAULT_WORKSPACE_ID, Environment.DEVELOPMENT,
            newAppUser());

        Map<String, Object> inputs = new HashMap<>(resolvedAgent.deploymentInputs());

        inputs.put(
            resolvedAgent.triggerName(),
            Map.of("attachments", List.of(), "conversationId", conversationId, "message", message));
        inputs.put(JobInputConstants.TRIGGER_NAME_INPUT, resolvedAgent.triggerName());

        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
            appPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_APP")));

        return SecurityUtils.runAs(
            authentication,
            () -> webhookWorkflowExecutor.executeStreamed(
                resolvedAgent.workflowId(), resolvedAgent.projectDeploymentId(), PlatformType.AUTOMATION, inputs,
                AppRunMetadata.of(appPrincipal), sseStreamBridge, jobCreatedCallback));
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

    private void stop(long jobId) {
        SecurityUtils.runAsSystem(() -> {
            if (!jobResumeFacade.cancelApproval(jobId) && !jobResumeFacade.cancelSuspendedJob(jobId)) {
                jobFacade.stopJob(jobId);
            }

            return null;
        });
    }

    private void updateSettings(AiAgentDTO aiAgent, Map<String, Object> settings) {
        AiAgent agent = aiAgent.agent();

        aiAgentFacade.updateAgentSettings(agent.getId(), settings);
    }

    private static AppUser newAppUser() {
        return new AppUser(1L, APP_USER_LOGIN);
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
}
