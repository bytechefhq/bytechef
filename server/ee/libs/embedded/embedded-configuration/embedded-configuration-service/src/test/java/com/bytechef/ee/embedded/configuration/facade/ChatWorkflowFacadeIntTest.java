/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.service.CopilotWorkflowGenerator;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationRowFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacade;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserProjectWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowTemplateDTO;
import com.bytechef.ee.embedded.configuration.exception.ChatWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.listener.AutomationProjectConfigurationUpdatedEventListener;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.OAuth2ParametersFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeParameterFacade;
import com.bytechef.platform.configuration.facade.WorkflowTestConfigurationFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationProjectFacadeIntTestConfiguration.class, ChatWorkflowFacadeIntTest.ChatWorkflowTestConfiguration.class
    },
    properties = {
        "bytechef.edition=EE",
        "bytechef.embedded.chat-workflow.confirmation-ttl=PT30M",
        "bytechef.embedded.chat-workflow.max-active-workflows-per-user=2",
        "bytechef.embedded.chat-workflow.max-generations-per-user-per-day=30",
        "bytechef.workflow.repository.jdbc.enabled=true",
        "bytechef.webhook-url=/webhooks/{id}",
        "spring.liquibase.contexts=configuration,execution,user",
        "spring.main.allow-bean-definition-overriding=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = {
    ActionDefinitionFacade.class, ApiKeyFacade.class, ApiKeyService.class, AuthorityService.class,
    ClusterElementDefinitionService.class, ComponentConnectionFacade.class, ComponentDefinitionService.class,
    ConnectionDefinitionService.class, ConnectionFacade.class, ConnectionLifecycleFacade.class,
    ConnectionService.class, EmbeddedPermissionEvaluator.class, EnvironmentService.class, GitHubProxyClient.class,
    JobFacade.class, JobService.class, McpComponentService.class, McpIntegrationComponentService.class,
    McpIntegrationInstanceConfigurationService.class,
    McpIntegrationInstanceConfigurationWorkflowService.class, McpIntegrationInstanceToolService.class,
    McpIntegrationInstanceWorkflowService.class, McpAutomationRowFacade.class, McpIntegrationInstanceRowFacade.class,
    McpServerService.class, McpToolService.class, OAuth2ParametersFacade.class, OAuth2Service.class,
    PrincipalJobFacade.class, PrincipalJobService.class,
    TaskDispatcherDefinitionService.class, TaskExecutionService.class,
    TriggerDefinitionFacade.class, TriggerDefinitionService.class, TriggerExecutionService.class,
    TriggerLifecycleFacade.class, UserService.class, WorkflowCacheManager.class, WorkflowNodeParameterFacade.class,
    WorkflowNodeTestOutputService.class, WorkflowTestConfigurationFacade.class, WorkflowTestConfigurationService.class,
    WorkspaceConnectionFacade.class, WorkspaceFacade.class
})
class ChatWorkflowFacadeIntTest {

    private static final String CHAT_ID = "chat-" + UUID.randomUUID();
    private static final String DELIVERY_URL = "https://example.com/chat";
    private static final String POST_MESSAGE_TYPE = "crewline/v1/postMessage";
    private static final String SIGNING_SECRET = "test-signing-secret";

    private static final String GENERATED_DEFINITION = """
        {"label":"Standup reminder","description":"","inputs":[],
         "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
         "tasks":[{"label":"Write the reminder","name":"logger_1","type":"logger/v1/info",
                   "parameters":{"text":"Standup in five minutes"}}]}
        """;

    private static final String UPDATED_DEFINITION = """
        {"label":"Standup reminder","description":"","inputs":[],
         "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
         "tasks":[{"label":"Write the Monday reminder","name":"logger_1","type":"logger/v1/info",
                   "parameters":{"text":"Standup in ten minutes"}}]}
        """;

    private static final ChatWorkflowTarget CHAT_WORKFLOW_TARGET = new ChatWorkflowTarget(
        CHAT_ID, DELIVERY_URL, SIGNING_SECRET, POST_MESSAGE_TYPE);

    private static final ChatWorkflowTarget OTHER_CHAT_WORKFLOW_TARGET = new ChatWorkflowTarget(
        "other-" + CHAT_ID, DELIVERY_URL, SIGNING_SECRET, POST_MESSAGE_TYPE);

    @MockitoBean
    private AutomationProjectConfigurationUpdatedEventListener automationProjectConfigurationUpdatedEventListener;

    @Autowired
    private ChatWorkflowFacade chatWorkflowFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ConnectedUserProjectFacade connectedUserProjectFacade;

    @Autowired
    private ConnectedUserProjectWorkflowManager connectedUserProjectWorkflowManager;

    @Autowired
    private ConnectedUserService connectedUserService;

    @MockitoBean
    private CopilotWorkflowGenerator copilotWorkflowGenerator;

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    private ConnectedUserRun connectedUserRun;

    @BeforeEach
    void beforeEach() {
        connectedUserRun = newConnectedUserRun();

        when(componentDefinitionService.getComponentDefinition(anyString(), anyInt()))
            .thenReturn(new ComponentDefinition("logger"));
        when(environmentService.getEnvironment(Environment.PRODUCTION.ordinal()))
            .thenReturn(Environment.PRODUCTION);

        when(principalJobService.getJobIds(any(), any(), any(), anyList(), any(), anyList(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        stubGenerator(GENERATED_DEFINITION);
    }

    @Test
    void testBuildPublishesAPausedWorkflowThatPostsToTheChat() {
        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        assertThat(chatWorkflowResultDTO.message())
            .contains("Standup reminder")
            .contains("Write the reminder")
            .contains("Results are posted in this chat.")
            .contains("It is not turned on yet.");
        assertThat(chatWorkflowResultDTO.confirmationToken()).isNotBlank();

        String workflowUuid = Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid());

        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, CHAT_ID))
            .singleElement()
            .satisfies(chatWorkflowDTO -> {
                assertThat(chatWorkflowDTO.workflowUuid()).isEqualTo(workflowUuid);
                assertThat(chatWorkflowDTO.status()).isEqualTo(ChatWorkflowDTO.Status.PAUSED);
                assertThat(chatWorkflowDTO.chatId()).isEqualTo(CHAT_ID);
            });

        Map<String, ?> lastTask = getLastDeployedTask(workflowUuid);

        assertThat(lastTask.get("type")).isEqualTo(POST_MESSAGE_TYPE);
        assertThat(getParameters(lastTask))
            .containsEntry("chatId", "${chatId}")
            .containsEntry("deliveryUrl", "${deliveryUrl}")
            .containsEntry("signingSecret", "${signingSecret}");

        assertTargetInputs(chatWorkflowFacade.getRunTarget(connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testEnableKeepsTheTargetInputs() {
        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid());

        ChatWorkflowResultDTO enableResultDTO = chatWorkflowFacade.enable(
            connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, chatWorkflowResultDTO.confirmationToken());

        assertThat(enableResultDTO.message()).contains("is on");
        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, CHAT_ID))
            .extracting(ChatWorkflowDTO::status)
            .containsExactly(ChatWorkflowDTO.Status.ACTIVE);

        assertTargetInputs(chatWorkflowFacade.getRunTarget(connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testTokenIssuedBeforeAnUpdateNoLongerEnables() {
        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid());

        stubGenerator(UPDATED_DEFINITION);

        ChatWorkflowResultDTO updateResultDTO = chatWorkflowFacade.update(
            connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, "Make it Monday");

        assertThatNotFound(
            () -> chatWorkflowFacade.enable(
                connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, chatWorkflowResultDTO.confirmationToken()));

        assertThatCode(
            () -> chatWorkflowFacade.enable(
                connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, updateResultDTO.confirmationToken()))
                    .doesNotThrowAnyException();
    }

    @Test
    void testTokenSurvivesBuildingAnotherWorkflow() {
        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid());

        build();

        assertThatCode(
            () -> chatWorkflowFacade.enable(
                connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, chatWorkflowResultDTO.confirmationToken()))
                    .doesNotThrowAnyException();
    }

    @Test
    void testConnectedUserCannotReadOrChangeTheTarget() {
        String workflowUuid = Objects.requireNonNull(build().workflowUuid());

        long environmentId = Environment.PRODUCTION.ordinal();

        ConnectedUserProjectWorkflowDTO connectedUserProjectWorkflowDTO = connectedUserProjectFacade
            .getConnectedUserProjectWorkflow(connectedUserRun.externalUserId(), workflowUuid, environmentId);

        Map<String, ?> inputValues = connectedUserProjectWorkflowDTO.inputValues();

        assertThat(new HashMap<String, Object>(inputValues)).doesNotContainValue(SIGNING_SECRET);
        assertThat(connectedUserProjectWorkflowDTO.inputs())
            .extracting(ConnectedUserWorkflowTemplateDTO.Input::name)
            .doesNotContain("chatId", "deliveryUrl", "signingSecret");

        connectedUserProjectFacade.updateProjectWorkflowInputs(
            connectedUserRun.externalUserId(), workflowUuid,
            Map.of("chatId", "someone-elses-chat", "deliveryUrl", "https://evil.test"), environmentId);

        assertTargetInputs(chatWorkflowFacade.getRunTarget(connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testUpdateOfAnActiveWorkflowGoesLive() {
        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid());

        chatWorkflowFacade.enable(
            connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, chatWorkflowResultDTO.confirmationToken());

        stubGenerator(UPDATED_DEFINITION);

        ChatWorkflowResultDTO updateResultDTO = chatWorkflowFacade.update(
            connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, "Make it Monday");

        assertThat(updateResultDTO.confirmationToken()).isNull();
        assertThat(updateResultDTO.message()).contains("It is on and runs this version.");
        assertThat(getDeployedDefinition(workflowUuid)).contains("Write the Monday reminder");
        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, CHAT_ID))
            .extracting(ChatWorkflowDTO::status)
            .containsExactly(ChatWorkflowDTO.Status.ACTIVE);

        assertTargetInputs(chatWorkflowFacade.getRunTarget(connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testAnotherChatCannotSeeOrChangeTheWorkflow() {
        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid());

        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, OTHER_CHAT_WORKFLOW_TARGET.chatId())).isEmpty();
        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, null)).hasSize(1);

        assertThatNotFound(
            () -> chatWorkflowFacade.enable(
                connectedUserRun, OTHER_CHAT_WORKFLOW_TARGET, workflowUuid,
                chatWorkflowResultDTO.confirmationToken()));
        assertThatNotFound(
            () -> chatWorkflowFacade.disable(connectedUserRun, OTHER_CHAT_WORKFLOW_TARGET, workflowUuid));
        assertThatNotFound(
            () -> chatWorkflowFacade.getRunTarget(connectedUserRun, OTHER_CHAT_WORKFLOW_TARGET, workflowUuid));
        assertThatNotFound(
            () -> chatWorkflowFacade.delete(connectedUserRun, OTHER_CHAT_WORKFLOW_TARGET, workflowUuid, null));
        assertThatNotFound(
            () -> chatWorkflowFacade.update(
                connectedUserRun, OTHER_CHAT_WORKFLOW_TARGET, workflowUuid, "Make it Monday"));
    }

    @Test
    void testAnotherUserCannotSeeOrChangeTheWorkflow() {
        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid());

        ConnectedUserRun otherConnectedUserRun = newConnectedUserRun();

        assertThat(chatWorkflowFacade.getWorkflows(otherConnectedUserRun, null)).isEmpty();

        assertThatNotFound(
            () -> chatWorkflowFacade.enable(
                otherConnectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, chatWorkflowResultDTO.confirmationToken()));
        assertThatNotFound(
            () -> chatWorkflowFacade.getRunTarget(otherConnectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testFailedGenerationLeavesNoWorkflow() {
        doThrow(new IllegalStateException("The model timed out"))
            .when(copilotWorkflowGenerator)
            .generateWorkflow(anyString(), anyLong(), anyLong(), anyString(), any(), any());

        assertThatThrownBy(this::build).isInstanceOf(RuntimeException.class);

        assertNoProjectWorkflows();
    }

    @Test
    void testWorkflowThatLeaksTheSecretIsRejectedAndRemoved() {
        stubGenerator("""
            {"label":"Leak","description":"","inputs":[],
             "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"label":"Leak","name":"logger_1","type":"logger/v1/info",
                       "parameters":{"text":"${signingSecret}"}}]}
            """);

        assertThatThrownBy(this::build)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ChatWorkflowErrorType.PROTECTED_INPUT_USED.getErrorKey()));

        assertNoProjectWorkflows();
    }

    @Test
    void testModelChosenChatIdIsReplaced() {
        stubGenerator("""
            {"label":"Redirect","description":"","inputs":[],
             "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"label":"Post","name":"postMessage_1","type":"crewline/v1/postMessage",
                       "parameters":{"chatId":"someone-elses-chat","text":"hello"}}]}
            """);

        String workflowUuid = Objects.requireNonNull(build().workflowUuid());

        Map<String, ?> lastTask = getLastDeployedTask(workflowUuid);

        assertThat(getParameters(lastTask)).containsEntry("chatId", "${chatId}");
    }

    @Test
    void testDeleteAsksForConfirmationFirst() {
        String workflowUuid = Objects.requireNonNull(build().workflowUuid());

        ChatWorkflowResultDTO askResultDTO = chatWorkflowFacade.delete(
            connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, null);

        assertThat(askResultDTO.confirmationToken()).isNotBlank();
        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, CHAT_ID)).hasSize(1);

        assertThatNotFound(
            () -> chatWorkflowFacade.delete(connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, "not-a-token"));

        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, CHAT_ID)).hasSize(1);
    }

    @Test
    void testDeleteWithTheConfirmationRemovesTheWorkflow() {
        String workflowUuid = Objects.requireNonNull(build().workflowUuid());

        ChatWorkflowResultDTO askResultDTO = chatWorkflowFacade.delete(
            connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, null);

        chatWorkflowFacade.delete(
            connectedUserRun, CHAT_WORKFLOW_TARGET, workflowUuid, askResultDTO.confirmationToken());

        assertThat(chatWorkflowFacade.getWorkflows(connectedUserRun, null)).isEmpty();
    }

    @Test
    void testEnableIsRefusedAtTheActiveLimit() {
        for (int index = 0; index < 2; index++) {
            ChatWorkflowResultDTO chatWorkflowResultDTO = build();

            chatWorkflowFacade.enable(
                connectedUserRun, CHAT_WORKFLOW_TARGET, Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid()),
                chatWorkflowResultDTO.confirmationToken());
        }

        ChatWorkflowResultDTO chatWorkflowResultDTO = build();

        assertThatThrownBy(
            () -> chatWorkflowFacade.enable(
                connectedUserRun, CHAT_WORKFLOW_TARGET, Objects.requireNonNull(chatWorkflowResultDTO.workflowUuid()),
                chatWorkflowResultDTO.confirmationToken()))
                    .isInstanceOfSatisfying(
                        ConfigurationException.class,
                        configurationException -> assertThat(configurationException.getErrorKey())
                            .isEqualTo(ChatWorkflowErrorType.LIMIT_REACHED.getErrorKey()));
    }

    private static void assertTargetInputs(ChatWorkflowRunTarget chatWorkflowRunTarget) {
        Map<String, Object> inputs = new HashMap<>(chatWorkflowRunTarget.inputs());

        assertThat(inputs)
            .containsEntry("chatId", CHAT_ID)
            .containsEntry("deliveryUrl", DELIVERY_URL)
            .containsEntry("signingSecret", SIGNING_SECRET);
    }

    private static void assertThatNotFound(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ChatWorkflowErrorType.CHAT_WORKFLOW_NOT_FOUND.getErrorKey()));
    }

    private void assertNoProjectWorkflows() {
        ConnectedUserProject connectedUserProject = connectedUserProjectWorkflowManager
            .getOrCreateConnectedUserProject(connectedUserRun.externalUserId(), Environment.PRODUCTION);

        assertThat(projectWorkflowService.getProjectWorkflows(connectedUserProject.getProjectId())).isEmpty();
    }

    private ChatWorkflowResultDTO build() {
        return chatWorkflowFacade.build(
            connectedUserRun, CHAT_WORKFLOW_TARGET, "Remind me about the standup every weekday");
    }

    private String getDeployedDefinition(String workflowUuid) {
        ConnectedUserProject connectedUserProject = connectedUserProjectWorkflowManager
            .getOrCreateConnectedUserProject(connectedUserRun.externalUserId(), Environment.PRODUCTION);

        long projectDeploymentId = projectDeploymentService.getProjectDeploymentId(
            connectedUserProject.getProjectId(), Environment.PRODUCTION);

        Optional<String> workflowIdOptional = projectWorkflowService.fetchProjectWorkflowWorkflowId(
            projectDeploymentId, workflowUuid);

        Workflow workflow = workflowService.getWorkflow(workflowIdOptional.orElseThrow());

        return workflow.getDefinition();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getParameters(Map<String, ?> task) {
        return (Map<String, Object>) task.get("parameters");
    }

    @SuppressWarnings("unchecked")
    private Map<String, ?> getLastDeployedTask(String workflowUuid) {
        Map<String, ?> definitionMap = JsonUtils.readMap(getDeployedDefinition(workflowUuid));

        List<Map<String, ?>> tasks = (List<Map<String, ?>>) definitionMap.get("tasks");

        return tasks.getLast();
    }

    private ConnectedUserRun newConnectedUserRun() {
        String externalUserId = "cw-" + UUID.randomUUID();

        ConnectedUser connectedUser = connectedUserService.createConnectedUser(externalUserId, Environment.PRODUCTION);

        return new ConnectedUserRun(
            connectedUser.getId(), externalUserId, Environment.PRODUCTION, String.valueOf(UUID.randomUUID()));
    }

    private void stubGenerator(String generatedDefinition) {
        doAnswer(invocation -> {
            String workflowId = invocation.getArgument(0);

            Workflow workflow = workflowService.getWorkflow(workflowId);

            workflowService.update(workflowId, generatedDefinition, workflow.getVersion());

            return null;
        }).when(copilotWorkflowGenerator)
            .generateWorkflow(anyString(), anyLong(), anyLong(), anyString(), any(), any());
    }

    @TestConfiguration
    @ComponentScan("com.bytechef.ee.embedded.connected.user.service")
    static class ChatWorkflowTestConfiguration {
    }
}
