/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.event.BaseEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.TextMessageContentEvent;
import com.agui.core.event.ToolCallArgsEvent;
import com.agui.core.event.ToolCallResultEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.agent.CopilotChatClientResolver;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.Attachment;
import com.bytechef.ee.ai.hub.config.AiHubAgentFixtures;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.config.ToolSearchAdvisorConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacadeImpl;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.tool.UserRequestForwardingToolCallback;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.ee.ai.hub.web.rest.AiHubApiController;
import com.bytechef.ee.platform.ai.guardrails.engine.GuardrailsMetrics;
import com.bytechef.ee.platform.ai.guardrails.engine.GuardrailsPolicy;
import com.bytechef.ee.platform.ai.guardrails.engine.WorkspaceGuardrailsImpl;
import com.bytechef.platform.ai.guardrails.CatalogGuardedChatModel;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolverImpl;
import com.bytechef.platform.ai.provider.catalog.CatalogChatModel;
import com.bytechef.platform.ai.provider.catalog.CatalogChatModelFactory;
import com.bytechef.platform.ai.provider.dto.AiDefaultModelDTO;
import com.bytechef.platform.ai.provider.dto.AiDefaultModelWithApiKeyDTO;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.ai.sensitivedata.RegexPiiDetector;
import com.bytechef.platform.ai.sensitivedata.RegexSecretDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageContextThreadLocalAccessor;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.context.ContextRegistry;
import io.micrometer.observation.ObservationRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import({
    AiHubTurnToolDispatchIntTest.AiHubTurnToolDispatchIntTestConfiguration.class,
    PostgreSQLContainerConfiguration.class
})
public class AiHubTurnToolDispatchIntTest {

    private static final int ENVIRONMENT = 0;
    private static final String DEFAULT_MODEL = "claude-default";
    private static final String EMAIL = "jane.doe@example.com";
    private static final String MESSAGE = "Create a project that posts a daily Slack message";
    private static final String MESSAGE_ID = "0b7c9f0e-6a43-4f5e-9c52-0d6a4b1c7e11";
    private static final Pattern PII_TOKEN_PATTERN = Pattern.compile("\\[PII_[A-Z0-9_]+_\\d+_[a-z0-9]{4}]");
    private static final String SECRET = "AKIAIOSFODNN7EXAMPLE";
    private static final Pattern SECRET_TOKEN_PATTERN = Pattern.compile("\\[REDACTED_SECRET_\\d+_[a-z0-9]{8}]");
    private static final String SELECTED_MODEL = "gpt-selected";
    private static final String THREAD_ID = "thread-tool-dispatch";
    private static final long USER_ID = 1L;
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final String OTHER_THREAD_ID = "thread-other-workspace";
    private static final long WORKSPACE_ID = 7L;

    private final AiProviderFacade aiProviderFacade = mock(AiProviderFacade.class);
    private final CatalogChatModelFactory catalogChatModelFactory = mock(CatalogChatModelFactory.class);
    private final PromptCapturingChatModel providerChatModel = new PromptCapturingChatModel();
    private final List<GuardrailsTarget> guardrailsTargets = new CopyOnWriteArrayList<>();
    private final WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubToolApprovalService aiHubToolApprovalService;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubChatService aiHubChatService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubChat aiHubChat;
    private AiHubAgents aiHubAgents;
    private AiHubApiController aiHubApiController;
    private AiHubChatFacade aiHubChatFacade;
    private AiHubAgentFixtures aiHubAgentFixtures;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private Function<GuardrailsTarget, Optional<WorkspaceGuardrails>> workspaceGuardrailsFactory =
        _ -> Optional.empty();

    @BeforeEach
    @SuppressWarnings("unchecked")
    public void beforeEach() throws AGUIException {
        ContextRegistry contextRegistry = ContextRegistry.getInstance();

        contextRegistry.registerThreadLocalAccessor(new AiUsageContextThreadLocalAccessor());

        Hooks.enableAutomaticContextPropagation();

        aiHubAgentFixtures = AiHubAgentFixtures.withBuildWorkflow(aiHubChatService, aiHubToolApprovalService)
            .withWorkspaceGuardrailsProvider(workspaceGuardrailsProvider);
        inFlightAiHubRunRegistry = aiHubAgentFixtures.inFlightAiHubRunRegistry;

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenAnswer(invocation -> {
                GuardrailsTarget guardrailsTarget = invocation.getArgument(0);

                guardrailsTargets.add(guardrailsTarget);

                return workspaceGuardrailsFactory.apply(guardrailsTarget);
            });

        ChatModel guardedChatModel = CatalogGuardedChatModel.of(
            providerChatModel, List.of(workspaceGuardrailsProvider));

        when(catalogChatModelFactory.createChatModel(any(), anyString(), any(), any())).thenReturn(guardedChatModel);
        when(catalogChatModelFactory.createChatModel(any(), anyString(), any(), any(), any(), any()))
            .thenReturn(guardedChatModel);
        when(aiProviderFacade.getChatTemperature(anyString())).thenReturn(null);

        CatalogChatModel catalogChatModel = new CatalogChatModel(aiProviderFacade, catalogChatModelFactory);
        AiHubChatClientResolver aiHubChatClientResolver = createChatClientResolver();

        aiHubAgents = new AiHubAgents(
            List.of(
                aiHubAgentFixtures.askAgent(catalogChatModel, aiHubChatClientResolver),
                aiHubAgentFixtures.buildAgent(catalogChatModel, aiHubChatClientResolver)));

        aiHubChat = aiHubChatService.create(WORKSPACE_ID, USER_ID, ENVIRONMENT, THREAD_ID);

        aiHubApiController = createApiController();
    }

    private AiHubChatClientResolver createChatClientResolver() {
        return new AiHubChatClientResolver(
            new CopilotChatClientResolver(
                new ApplicationProperties(),
                new CatalogChatClientResolverImpl(catalogChatModelFactory, aiProviderFacade)));
    }

    private AiHubApiController createApiController() {
        User currentUser = mock(User.class);

        when(currentUser.getId()).thenReturn(USER_ID);

        UserService userService = mock(UserService.class);

        when(userService.getCurrentUser()).thenReturn(currentUser);

        AiHubChatService agentChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService, aiHubAgentFixtures.aiHubSessionMemory,
            inFlightAiHubRunRegistry, transactionManager, mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));

        aiHubChatFacade = new AiHubChatFacadeImpl(
            mock(AiHubChatArtifactService.class), agentChatService,
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()),
            mock(AiHubChatTitleGenerator.class), inFlightAiHubRunRegistry, aiHubAgents, aiHubToolApprovalService,
            userService, mock(ProjectDeploymentFacade.class), mock(PropertyService.class),
            mock(WebhookBridgeAgent.class));

        return new AiHubApiController(aiHubChatFacade);
    }

    @AfterEach
    public void afterEach() {
        Hooks.disableAutomaticContextPropagation();

        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testBuildTurnWithoutASelectedModelSendsTheBuildToolsToTheEnvironmentDefaultModel() {
        activateDefaultProvider();

        List<BaseEvent> events = runTurn("BUILD", null);

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertThat(sentToolNames())
            .contains("createProject", "createProjectWorkflow", "buildWorkflow", "openWorkflowTab", "deleteProject");
        verify(catalogChatModelFactory).createChatModel(Provider.ANTHROPIC, DEFAULT_MODEL, "anthropic-key", null, null,
            null);
    }

    @Test
    public void testAskTurnWithoutASelectedModelSendsOnlyTheReadToolsToTheEnvironmentDefaultModel() {
        activateDefaultProvider();

        runTurn("ASK", null);

        assertThat(sentToolNames()).contains("listProjects", "openWorkflowTab")
            .doesNotContain("createProject", "createProjectWorkflow", "buildWorkflow", "deleteProject");
    }

    @Test
    public void testBuildTurnWithASelectedModelSendsTheBuildToolsToTheSelectedModel() {
        activateDefaultProvider();

        when(aiProviderFacade.getApiKey(Provider.OPEN_AI.getKey(), ENVIRONMENT)).thenReturn("open-ai-key");

        List<BaseEvent> events = runTurn("BUILD", SELECTED_MODEL);

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertThat(sentToolNames())
            .contains("createProject", "createProjectWorkflow", "buildWorkflow", "openWorkflowTab", "deleteProject");
        verify(catalogChatModelFactory).createChatModel(Provider.OPEN_AI, SELECTED_MODEL, "open-ai-key", null, null,
            null);
    }

    @Test
    public void testAskTurnWithASelectedModelSendsOnlyTheReadToolsToTheSelectedModel() {
        when(aiProviderFacade.getApiKey(Provider.OPEN_AI.getKey(), ENVIRONMENT)).thenReturn("open-ai-key");

        runTurn("ASK", SELECTED_MODEL);

        assertThat(sentToolNames()).contains("listProjects", "openWorkflowTab")
            .doesNotContain("createProject", "createProjectWorkflow", "buildWorkflow", "deleteProject");
    }

    @Test
    public void testTurnWithoutAnActivatedProviderEndsWithARunErrorInsteadOfAToollessModel() {
        List<BaseEvent> events = runTurn("BUILD", null);

        assertThat(events).filteredOn(RunErrorEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((RunErrorEvent) event).getError())
            .asString()
            .contains("No AI provider is enabled in environment " + ENVIRONMENT);
        assertThat(providerChatModel.prompts).isEmpty();
        verify(catalogChatModelFactory, never()).createChatModel(any(), anyString(), any(), any(), any(), any());
    }

    @Test
    public void testTurnWithoutAnActivatedProviderCodesItsRunErrorNoAiProvider() {
        List<BaseEvent> events = runTurn("BUILD", null);

        assertThat(events).filteredOn(RunErrorEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((RunErrorEvent) event).getCode())
            .isEqualTo("NO_AI_PROVIDER");
    }

    @Test
    public void testTurnFailingForAnUnrelatedReasonEmitsARunErrorWithoutACode() {
        activateDefaultProvider();

        providerChatModel.streamFailure = new IllegalStateException("Provider outage");

        List<BaseEvent> events = runTurn("BUILD", null);

        assertThat(events).filteredOn(RunErrorEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((RunErrorEvent) event).getCode())
            .isNull();
    }

    @Test
    public void testTurnWithAnUnusableSelectedModelEndsWithARunErrorInsteadOfTheEnvironmentDefault() {
        activateDefaultProvider();

        List<BaseEvent> events = runTurn("BUILD", SELECTED_MODEL);

        assertThat(events).filteredOn(RunErrorEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((RunErrorEvent) event).getError())
            .asString()
            .contains(
                "The selected model " + SELECTED_MODEL + " (" + Provider.OPEN_AI.getKey() +
                    ") is not available in environment " + ENVIRONMENT);
        assertThat(providerChatModel.prompts).isEmpty();
        verify(catalogChatModelFactory, never()).createChatModel(any(), anyString(), any(), any(), any(), any());
    }

    @Test
    public void testAStopMidStreamLeavesOnlyTheUserRowInTheSession() throws InterruptedException {
        activateDefaultProvider();

        Sinks.Many<ChatResponse> modelStream = Sinks.many()
            .unicast()
            .onBackpressureBuffer();

        providerChatModel.streamOverride = modelStream.asFlux();

        startTurn("BUILD", null);

        modelStream.tryEmitNext(textChunk("Building the"));

        attachEvents(inFlightAiHubRunRegistry, THREAD_ID)
            .orElseThrow()
            .filter(TextMessageContentEvent.class::isInstance)
            .blockFirst(Duration.ofSeconds(10));

        inFlightAiHubRunRegistry.cancel(THREAD_ID, null);

        modelStream.tryEmitNext(textChunk(" workflow."));
        modelStream.tryEmitComplete();

        for (int attempt = 0; attempt < 100 && inFlightAiHubRunRegistry.isInFlight(THREAD_ID); attempt++) {
            Thread.sleep(50);
        }

        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
        assertThat(aiHubAgentFixtures.aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.all())).extracting(SessionEvent::getMessageType)
                .containsExactly(MessageType.USER);
    }

    @Test
    public void testATurnEndingOnAnApprovalRequestRecordsTheApprovalsToolCallForItsOwnThread() {
        activateDefaultProvider();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of("createProject"), Set.of()));

        AssistantMessage toolCallMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("call-create", "function", "createProject",
                "{\"name\":\"Leads\"}")))
            .build();

        providerChatModel.streamOverride = Flux.just(new ChatResponse(List.of(new Generation(toolCallMessage))));

        runTurn("BUILD", null);

        assertThat(aiHubToolApprovalService.list(Objects.requireNonNull(aiHubChat.getId())))
            .singleElement()
            .satisfies(approval -> {
                assertThat(approval.getToolName()).isEqualTo("createProject");
                assertThat(approval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
                assertThat(approval.getToolCallId()).isEqualTo("call-create");
            });
        verify(aiHubAgentFixtures.projectFacade, never()).createProject(any());
    }

    @Test
    public void testATurnContinuesAfterACallToAToolItWasNotGiven() {
        activateDefaultProvider();

        AssistantMessage toolCallMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("call-search", "function", "toolSearchTool",
                "{\"query\":\"publish a project version\"}")))
            .build();

        AtomicBoolean toolCalled = new AtomicBoolean();

        providerChatModel.streamOverride = Flux.defer(
            () -> toolCalled.compareAndSet(false, true)
                ? Flux.just(new ChatResponse(List.of(new Generation(toolCallMessage))))
                : Flux.just(textChunk("Publishing needs your approval.")));

        List<BaseEvent> events = runTurn("BUILD", null);

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertThat(events).filteredOn(TextMessageContentEvent.class::isInstance)
            .extracting(event -> ((TextMessageContentEvent) event).getDelta())
            .containsExactly("Publishing needs your approval.");
        assertThat(providerChatModel.prompts).hasSize(2);

        Prompt followUpPrompt = providerChatModel.prompts.getLast();

        assertThat(followUpPrompt.getInstructions()).filteredOn(ToolResponseMessage.class::isInstance)
            .singleElement()
            .extracting(message -> ((ToolResponseMessage) message).getResponses())
            .asInstanceOf(InstanceOfAssertFactories.list(ToolResponseMessage.ToolResponse.class))
            .singleElement()
            .satisfies(toolResponse -> {
                assertThat(toolResponse.id()).isEqualTo("call-search");
                assertThat(toolResponse.responseData()).contains("No ToolCallback found for tool name: toolSearchTool");
            });
    }

    @Test
    public void testTheProviderNeverGetsAHiddenValueWhileToolsAndTheBrowserGetTheRealOne() {
        activateDefaultProvider();
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of()));

        providerChatModel.streamOverride = Flux.defer(() -> {
            String prompt = getLastPromptText();

            String token = findToken(PII_TOKEN_PATTERN, prompt);

            if (providerChatModel.prompts.size() == 1) {
                return Flux.just(toolCall("createProject", "{\"name\":\"Leads of " + token + "\"}"));
            }

            int middle = token.length() / 2;

            return Flux.just(
                textChunk("Created for " + token.substring(0, middle)), textChunk(token.substring(middle) + "."));
        });

        List<BaseEvent> events = runTurn("BUILD", null, "Create a project for " + EMAIL);

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertThat(guardrailsTargets).isNotEmpty()
            .allSatisfy(guardrailsTarget -> {
                assertThat(guardrailsTarget.workspaceId()).isEqualTo(WORKSPACE_ID);
                assertThat(guardrailsTarget.source()).isEqualTo(AiUsageSource.AI_HUB);
            });
        assertThat(providerChatModel.prompts).hasSize(2)
            .allSatisfy(prompt -> assertThat(prompt.getContents()).doesNotContain(EMAIL));
        assertThat(getText(events)).isEqualTo("Created for " + EMAIL + ".");

        ArgumentCaptor<ProjectDTO> projectDTOArgumentCaptor = ArgumentCaptor.forClass(ProjectDTO.class);

        verify(aiHubAgentFixtures.projectFacade).createProject(projectDTOArgumentCaptor.capture());

        ProjectDTO projectDTO = projectDTOArgumentCaptor.getValue();

        assertThat(projectDTO.name()).isEqualTo("Leads of " + EMAIL);
        assertThat(aiHubAgentFixtures.aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.all())).first()
                .extracting(sessionEvent -> sessionEvent.getMessage()
                    .getText())
                .asString()
                .contains(EMAIL);
    }

    @Test
    public void testAToolThatSavesNoDefinitionIsNotRunWithAHiddenSecret() {
        activateDefaultProvider();
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of("createProject"), Set.of()));

        providerChatModel.streamOverride = Flux.defer(() -> {
            if (providerChatModel.prompts.size() > 1) {
                return Flux.just(textChunk("I cannot do that."));
            }

            String token = findToken(SECRET_TOKEN_PATTERN, getLastPromptText());

            return Flux.just(toolCall("createProject", "{\"name\":\"" + token + "\"}"));
        });

        List<BaseEvent> events = runTurn("BUILD", null, "Create a project named " + SECRET);

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertThat(getText(events)).isEqualTo("I cannot do that.");
        assertThat(providerChatModel.prompts).hasSize(2)
            .allSatisfy(prompt -> assertThat(prompt.getContents()).doesNotContain(SECRET));

        Prompt followUpPrompt = providerChatModel.prompts.getLast();

        assertThat(followUpPrompt.getInstructions()).filteredOn(ToolResponseMessage.class::isInstance)
            .singleElement()
            .asString()
            .contains("The tool was not run because its arguments contain a label that stands for a secret");
        assertThat(aiHubToolApprovalService.list(Objects.requireNonNull(aiHubChat.getId()))).isEmpty();
        verify(aiHubAgentFixtures.projectFacade, never()).createProject(any());
    }

    @Test
    public void testAToolThatSavesADefinitionGetsTheSecretAndNothingElseDoes() {
        activateDefaultProvider();
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of("createProjectWorkflow")));

        assertThatSecretReachesOnlyTheTool(runTurnThatSavesTheSecret());
    }

    @Test
    public void testACatalogToolThatSavesADefinitionGetsTheSecretWithToolSearch() throws AGUIException {
        activateDefaultProvider();
        hideSensitiveData();
        useToolSearch();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of("createProjectWorkflow")));

        assertThatSecretReachesOnlyTheTool(runTurnThatSavesTheSecret());
    }

    @Test
    public void testAToolThatSavesNoDefinitionIsNotRunWithAHiddenSecretWithToolSearch() throws AGUIException {
        activateDefaultProvider();
        hideSensitiveData();
        useToolSearch();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of("createProject", "deleteProject")));

        providerChatModel.streamOverride = Flux.defer(() -> {
            String token = findToken(SECRET_TOKEN_PATTERN, getLastPromptText());

            return switch (providerChatModel.prompts.size()) {
                case 1 -> Flux.just(toolCall("createProject", "{\"name\":\"" + token + "\"}"));
                case 2 -> Flux.just(toolCall("getProject", "{\"projectId\":1,\"note\":\"" + token + "\"}"));
                default -> Flux.just(textChunk("I cannot do that."));
            };
        });

        List<BaseEvent> events = runTurn("BUILD", null, "Create a project named " + SECRET);

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertThat(getText(events)).isEqualTo("I cannot do that.");
        assertThat(providerChatModel.prompts).hasSize(3)
            .allSatisfy(prompt -> assertThat(prompt.getContents()).doesNotContain(SECRET));
        assertThat(events).filteredOn(ToolCallResultEvent.class::isInstance)
            .isEmpty();
        verify(aiHubAgentFixtures.projectFacade, never()).createProject(any());
        verify(aiHubAgentFixtures.projectFacade, never()).getProject(anyLong());
    }

    @Test
    public void testABuildingHelperGetsTheLabelInItsRequestAndInTheForwardedMessage() {
        activateDefaultProvider();
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of("buildWorkflow")));

        List<String> helperInputs = new CopyOnWriteArrayList<>();

        List<BaseEvent> events = runTurnThatCallsTheHelper(helperInputs);

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);

        Prompt firstPrompt = providerChatModel.prompts.getFirst();

        String token = findToken(SECRET_TOKEN_PATTERN, firstPrompt.getContents());

        assertThat(helperInputs).singleElement()
            .asString()
            .contains("Post with the key " + token)
            .contains("Create a workflow for " + EMAIL + " that uses the key " + token)
            .doesNotContain(SECRET)
            .satisfies(helperInput -> assertThat(findTokens(helperInput)).containsExactly(token, token));
        assertThat(getEventContents(events)).noneMatch(content -> content.contains(SECRET))
            .anyMatch(content -> content.contains("Built with [REDACTED_SECRET_1_"));
        assertThat(getStoredAgentContents()).noneMatch(content -> content.contains(SECRET));
        assertThat(providerChatModel.prompts).hasSize(2)
            .allSatisfy(prompt -> assertThat(String.valueOf(prompt.getInstructions())).doesNotContain(SECRET));
    }

    @Test
    public void testABuildingHelperIsNotRunInAnotherWorkspaceThanTheChat() {
        activateDefaultProvider();
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of("buildWorkflow")));
        useTwoWorkspaces();

        List<String> helperInputs = new CopyOnWriteArrayList<>();

        aiHubAgentFixtures.helper = toolInput -> {
            helperInputs.add(toolInput);

            return "Built";
        };

        providerChatModel.streamOverride = Flux.defer(
            () -> providerChatModel.prompts.size() == 1
                ? Flux.just(toolCall("buildWorkflow", createOtherWorkspaceArguments("Post a message")))
                : Flux.just(textChunk("Done")));

        List<BaseEvent> events = runTurn("BUILD", null, "Create a workflow that uses the key " + SECRET);

        assertThat(helperInputs).isEmpty();
        assertThat(getEventContents(events)).noneMatch(content -> content.contains(SECRET))
            .anyMatch(content -> content.contains("Workspace 8 is not the workspace 7"));
    }

    @Test
    public void testABuildingHelperInAnotherWorkspaceGetsNeitherTheSecretNorTheForwardedMessage() {
        List<String> helperInputs = new CopyOnWriteArrayList<>();

        callTheHelperInAnotherWorkspace(helperInputs, _ -> "Post a message");

        assertThat(helperInputs).singleElement()
            .asString()
            .contains("Post a message")
            .doesNotContain(SECRET)
            .doesNotContain("REDACTED_SECRET")
            .doesNotContain("The user's latest message, verbatim");
    }

    @Test
    public void testABuildingHelperInAnotherWorkspaceIsNotRunWithALabel() {
        List<String> helperInputs = new CopyOnWriteArrayList<>();

        callTheHelperInAnotherWorkspace(helperInputs, token -> "Post with the key " + token);

        assertThat(helperInputs).isEmpty();

        Prompt followUpPrompt = providerChatModel.prompts.getLast();

        assertThat(followUpPrompt.getInstructions()).filteredOn(ToolResponseMessage.class::isInstance)
            .singleElement()
            .asString()
            .contains("a secret is never passed on to another workspace")
            .doesNotContain(SECRET);
    }

    @Test
    public void testABuildingHelperThatNeedsAnApprovalIsRefusedWithALabel() {
        activateDefaultProvider();
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of("buildWorkflow"), Set.of()));

        List<String> helperInputs = new CopyOnWriteArrayList<>();

        List<BaseEvent> events = runTurnThatCallsTheHelper(helperInputs);

        assertThat(helperInputs).isEmpty();
        assertThat(aiHubToolApprovalService.list(Objects.requireNonNull(aiHubChat.getId()))).isEmpty();
        assertThat(getEventContents(events)).noneMatch(content -> content.contains(SECRET))
            .anyMatch(content -> content.contains("needs an approval"));
    }

    @Test
    public void testAnApprovalRequestShowsTheLabelAndKeepsTheSecretForTheApprovedCall() {
        activateDefaultProvider();
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of("createProjectWorkflow"), Set.of()));

        List<BaseEvent> events = runTurnThatSavesTheSecret();

        assertThat(aiHubToolApprovalService.list(Objects.requireNonNull(aiHubChat.getId())))
            .singleElement()
            .satisfies(approval -> {
                assertThat(approval.getArguments()).contains(SECRET);
                assertThat(approval.getVisibleArguments()).doesNotContain(SECRET)
                    .containsPattern(SECRET_TOKEN_PATTERN);
            });
        assertThat(getEventContents(events)).noneMatch(content -> content.contains(SECRET))
            .anyMatch(content -> content.contains("tool-approval-request"));
        assertThat(getStoredAgentContents()).noneMatch(content -> content.contains(SECRET));
        verify(aiHubAgentFixtures.projectWorkflowTools, never()).createProjectWorkflow(anyLong(), any(), any());
    }

    @Test
    public void testTwoChatsInTwoWorkspacesUseTheGuardrailsOfTheirOwnWorkspace() {
        activateDefaultProvider();

        workspaceGuardrailsFactory = guardrailsTarget -> Long.valueOf(WORKSPACE_ID)
            .equals(guardrailsTarget.workspaceId())
                ? Optional.of(createSensitiveDataGuardrails()) : Optional.empty();

        aiHubChatService.create(OTHER_WORKSPACE_ID, USER_ID, ENVIRONMENT, OTHER_THREAD_ID);

        runTurn("ASK", null, "Write to " + EMAIL);
        runTurn("ASK", null, "Write to " + EMAIL, OTHER_WORKSPACE_ID, OTHER_THREAD_ID);

        assertThat(providerChatModel.prompts).hasSize(2);
        assertThat(providerChatModel.prompts.getFirst()
            .getContents()).doesNotContain(EMAIL)
                .containsPattern(PII_TOKEN_PATTERN);
        assertThat(providerChatModel.prompts.getLast()
            .getContents()).contains(EMAIL);
        assertThat(guardrailsTargets).extracting(GuardrailsTarget::workspaceId)
            .containsExactly(WORKSPACE_ID, OTHER_WORKSPACE_ID);
    }

    @Test
    public void testATurnWithAnUnreadablePolicyEndsWithARunErrorBeforeTheProviderIsCalled() {
        activateDefaultProvider();

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenThrow(new IllegalStateException("database error"));

        List<BaseEvent> events = runTurn("ASK", null);

        assertThat(events).filteredOn(RunErrorEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((RunErrorEvent) event).getError())
            .isEqualTo("The workspace guardrails could not be read");
        assertThat(providerChatModel.prompts).isEmpty();
    }

    @Test
    public void testAMessageWithABlockedTermIsNeitherSentNorStored() {
        activateDefaultProvider();
        blockTerms(List.of("falcon"), List.of());

        List<BaseEvent> events = runTurn("BUILD", null, "Create a project for Falcon");

        assertThat(events).filteredOn(RunErrorEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((RunErrorEvent) event).getError())
            .asString()
            .contains("blocked term")
            .doesNotContain("alcon");
        assertThat(providerChatModel.prompts).isEmpty();
        assertThat(getStoredTexts()).isEmpty();
    }

    @Test
    public void testARefusedMessageKeepsThePendingApprovalAndTheNextMessageClosesIt() {
        activateDefaultProvider();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of("createProject"), Set.of()));

        providerChatModel.streamOverride = Flux.just(toolCall("createProject", "{\"name\":\"Leads\"}"));

        runTurn("BUILD", null);

        providerChatModel.streamOverride = null;

        blockTerms(List.of("falcon"), List.of());

        List<BaseEvent> events = runTurn("BUILD", null, "Create a project for Falcon");

        assertThat(events).singleElement()
            .isInstanceOf(RunErrorEvent.class);
        assertThat(getApprovalStatuses()).containsExactly(AiHubToolApproval.Status.PENDING);
        assertThat(getStoredTexts()).noneMatch(text -> text.startsWith("[tool-approval #"));

        startTurn("BUILD", null, "Create a project for Eagle", WORKSPACE_ID, THREAD_ID, "message-eagle");

        awaitRun(THREAD_ID);

        assertThat(getApprovalStatuses()).containsExactly(AiHubToolApproval.Status.SUPERSEDED);

        List<String> storedTexts = getStoredTexts();

        List<String> closingTexts = storedTexts.stream()
            .filter(text -> text.startsWith("[tool-approval #") || text.contains("Eagle"))
            .toList();

        assertThat(closingTexts).hasSize(2);
        assertThat(closingTexts.getFirst()).contains("superseded]");
        assertThat(closingTexts.getLast()).isEqualTo("Create a project for Eagle");
    }

    @Test
    public void testAChatPreviewNeverHoldsARefusedMessageOrAHiddenTerm() {
        activateDefaultProvider();
        blockTerms(List.of("falcon"), List.of("eagle"));

        runTurn("BUILD", null, "Create a project for Falcon");

        assertThat(updatePreview("Create a project for Falcon")).isNull();

        runTurn("BUILD", null, "Create a project for Eagle");

        assertThat(updatePreview("Create a project for Eagle")).isEqualTo("Create a project for [BLOCKED]");
    }

    @Test
    public void testAMaskedMessageIsStoredMaskedAndCanBeSentAgain() {
        activateDefaultProvider();
        blockTerms(List.of(), List.of("falcon"));

        for (int turn = 0; turn < 2; turn++) {
            List<BaseEvent> events = runTurn("BUILD", null, "Create a project for Falcon");

            assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        }

        assertThat(providerChatModel.prompts).hasSize(2)
            .allSatisfy(prompt -> assertThat(prompt.getContents()).doesNotContainIgnoringCase("falcon"));
        assertThat(getStoredTexts()).filteredOn(text -> text.startsWith("Create"))
            .containsExactly("Create a project for [BLOCKED]");
    }

    @Test
    public void testAMessageStoredBeforeItsTermWasBlockedCanBeSentAgainWithoutAnError() {
        activateDefaultProvider();
        runTurn("BUILD", null, "Create a project for Falcon");
        blockTerms(List.of(), List.of("falcon"));

        List<BaseEvent> events = runTurn("BUILD", null, "Create a project for Falcon");

        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertThat(getStoredTexts()).contains("Create a project for [BLOCKED]");
    }

    @Test
    public void testAContinuationIsNotCheckedForBlockedTermsButItsPromptIsHidden() {
        activateDefaultProvider();

        WorkspaceGuardrails sensitiveDataWorkspaceGuardrails = createSensitiveDataGuardrails();
        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);

        workspaceGuardrailsFactory = _ -> Optional.of(workspaceGuardrails);

        when(workspaceGuardrails.guard(any(), anyBoolean())).thenAnswer(
            invocation -> sensitiveDataWorkspaceGuardrails.guard(invocation.getArgument(0), false));

        AiHubToolApproval aiHubToolApproval = mock(AiHubToolApproval.class);

        when(aiHubToolApproval.getMode()).thenReturn("BUILD");
        when(aiHubToolApproval.getRequestedByUserId()).thenReturn(USER_ID);

        AiHubContinuationStarter aiHubContinuationStarter = new AiHubContinuationStarter(
            new AiHubChatStreamer(inFlightAiHubRunRegistry, JsonMapper.builder()
                .build()),
            inFlightAiHubRunRegistry, aiHubAgents,
            aiHubChatService);

        String runId = aiHubContinuationStarter.startContinuation(
            aiHubToolApproval, aiHubChat, WORKSPACE_ID, "[tool-approval #1] Created the project of " + EMAIL);

        inFlightAiHubRunRegistry.attach(THREAD_ID, runId)
            .filter(Attachment.Events.class::isInstance)
            .map(attachment -> ((Attachment.Events) attachment).events())
            .orElseThrow()
            .collectList()
            .block(Duration.ofSeconds(30));

        assertThat(providerChatModel.prompts).singleElement()
            .satisfies(prompt -> assertThat(prompt.getContents()).contains("Created the project of")
                .doesNotContain(EMAIL));
        verify(workspaceGuardrails, never()).checkUserMessages(any());
    }

    private void blockTerms(List<String> blockedTerms, List<String> maskedTerms) {
        workspaceGuardrailsFactory = _ -> Optional.of(
            new WorkspaceGuardrailsImpl(
                new GuardrailsPolicy(Set.of(), false, blockedTerms, maskedTerms),
                SensitiveDataRedactor.strict(List.of()), new GuardrailsMetrics(mock(ObjectProvider.class)),
                JsonMapper.builder()
                    .build()));
    }

    private void assertThatSecretReachesOnlyTheTool(List<BaseEvent> events) {
        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);

        ArgumentCaptor<String> definitionArgumentCaptor = ArgumentCaptor.forClass(String.class);

        verify(aiHubAgentFixtures.projectWorkflowTools).createProjectWorkflow(
            eq(1L), definitionArgumentCaptor.capture(), any());

        assertThat(definitionArgumentCaptor.getValue()).contains(SECRET);
        assertThat(getEventContents(events)).noneMatch(content -> content.contains(SECRET))
            .anyMatch(content -> content.contains("Cannot save"));
        assertThat(getStoredAgentContents()).noneMatch(content -> content.contains(SECRET));
        assertThat(providerChatModel.prompts).hasSize(2)
            .allSatisfy(prompt -> assertThat(String.valueOf(prompt.getInstructions())).doesNotContain(SECRET));
    }

    private static List<String> getEventContents(List<BaseEvent> events) {
        return events.stream()
            .map(event -> switch (event) {
                case TextMessageContentEvent textMessageContentEvent -> textMessageContentEvent.getDelta();
                case ToolCallArgsEvent toolCallArgsEvent -> toolCallArgsEvent.getDelta();
                case ToolCallResultEvent toolCallResultEvent -> toolCallResultEvent.getContent();
                default -> "";
            })
            .toList();
    }

    private List<String> getStoredAgentContents() {
        return aiHubAgentFixtures.aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.all())
            .stream()
            .filter(sessionEvent -> sessionEvent.getMessageType() != MessageType.USER)
            .map(sessionEvent -> String.valueOf(sessionEvent.getMessage()))
            .toList();
    }

    private void callTheHelperInAnotherWorkspace(List<String> helperInputs, UnaryOperator<String> requestFactory) {
        hideSensitiveData();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of("buildWorkflow")));
        useTwoWorkspaces();

        aiHubAgentFixtures.helper = toolInput -> {
            helperInputs.add(toolInput);

            return "Built";
        };

        providerChatModel.streamOverride = Flux.defer(() -> {
            if (providerChatModel.prompts.size() > 1) {
                return Flux.just(textChunk("Done"));
            }

            String token = findToken(SECRET_TOKEN_PATTERN, getLastPromptText());

            return Flux.just(
                toolCall("buildWorkflow", createOtherWorkspaceArguments(requestFactory.apply(token))));
        });

        AiHubSpringAIAgent aiHubSpringAIAgent = aiHubAgents.get(Mode.BUILD);

        List<ToolCallback> toolCallbacks = aiHubSpringAIAgent.getToolCallbacks();

        ToolCallback helperToolCallback = toolCallbacks.stream()
            .filter(toolCallback -> "buildWorkflow".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(WORKSPACE_ID)
            .userId(USER_ID)
            .environmentId((long) ENVIRONMENT)
            .conversationId(THREAD_ID)
            .build();

        String message = "Create a workflow that uses the key " + SECRET;

        Map<String, Object> toolContext = new HashMap<>(agentToolInvocationContext.toToolContext());

        toolContext.put(UserRequestForwardingToolCallback.TOOL_CONTEXT_LAST_USER_PROMPT_KEY, message);

        ChatClient.Builder chatClientBuilder = ToolCallBudget.chatClientBuilder(
            CatalogGuardedChatModel.of(providerChatModel, List.of(workspaceGuardrailsProvider)));

        ChatClient chatClient = chatClientBuilder.build();

        AiUsageContext.Builder aiUsageContextBuilder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        AiUsageContext aiUsageContext = aiUsageContextBuilder.workspaceId(WORKSPACE_ID)
            .build();

        AiUsageContextHolder.runWith(
            aiUsageContext,
            () -> chatClient.prompt(message)
                .toolCallbacks(helperToolCallback)
                .toolContext(toolContext)
                .stream()
                .content()
                .collectList()
                .block(Duration.ofSeconds(30)));

        assertThat(providerChatModel.prompts).hasSize(2)
            .allSatisfy(prompt -> assertThat(String.valueOf(prompt.getInstructions())).doesNotContain(SECRET));
    }

    private static String createOtherWorkspaceArguments(String request) {
        return JsonUtils.write(
            Map.of("environment", "DEVELOPMENT", "request", request, "workspaceId", OTHER_WORKSPACE_ID));
    }

    private void useTwoWorkspaces() {
        when(aiHubAgentFixtures.workspaceFacade.getMyWorkspaces()).thenReturn(
            List.of(new Workspace(WORKSPACE_ID, "Chat"), new Workspace(OTHER_WORKSPACE_ID, "Other")));
    }

    private List<BaseEvent> runTurnThatCallsTheHelper(List<String> helperInputs) {
        aiHubAgentFixtures.helper = toolInput -> {
            helperInputs.add(toolInput);

            return "Built with " + SECRET;
        };

        providerChatModel.streamOverride = Flux.defer(() -> {
            String token = findToken(SECRET_TOKEN_PATTERN, getLastPromptText());

            return providerChatModel.prompts.size() == 1
                ? Flux.just(toolCall("buildWorkflow", "{\"request\":\"Post with the key " + token + "\"}"))
                : Flux.just(textChunk("Done with " + token));
        });

        return runTurn("BUILD", null, "Create a workflow for " + EMAIL + " that uses the key " + SECRET);
    }

    private List<BaseEvent> runTurnThatSavesTheSecret() {
        when(aiHubAgentFixtures.projectWorkflowTools.createProjectWorkflow(anyLong(), any(), any()))
            .thenThrow(new IllegalArgumentException("Cannot save the key " + SECRET));

        providerChatModel.streamOverride = Flux.defer(() -> {
            String token = findToken(SECRET_TOKEN_PATTERN, getLastPromptText());

            return providerChatModel.prompts.size() == 1
                ? Flux.just(
                    toolCall(
                        "createProjectWorkflow",
                        "{\"projectId\":1,\"name\":\"Post\",\"description\":\"" + token + "\"}"))
                : Flux.just(textChunk("Done with " + token));
        });

        return runTurn("BUILD", null, "Create a workflow that uses the key " + SECRET);
    }

    private void useToolSearch() throws AGUIException {
        CatalogChatModel catalogChatModel = new CatalogChatModel(aiProviderFacade, catalogChatModelFactory);

        aiHubAgentFixtures.withToolSearchAdvisor(
            Objects.requireNonNull(
                ToolSearchAdvisorConfiguration.buildModeAdvisor(
                    Mode.BUILD, mock(VectorStore.class), ObservationRegistry.NOOP,
                    aiHubAgentFixtures.buildGlobalToolCatalog(), null, aiHubAgentFixtures.securityContextRehydrator,
                    _ -> true, aiHubAgentFixtures.aiHubApprovalGate, mock(AiHubDisabledToolPolicy.class))));

        aiHubAgents = new AiHubAgents(
            List.of(
                aiHubAgentFixtures.askAgent(catalogChatModel, createChatClientResolver()),
                aiHubAgentFixtures.buildAgent(catalogChatModel, createChatClientResolver())));

        aiHubApiController = createApiController();
    }

    private List<String> getStoredTexts() {
        return aiHubAgentFixtures.aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.all())
            .stream()
            .map(sessionEvent -> String.valueOf(sessionEvent.getMessage()
                .getText()))
            .toList();
    }

    private void hideSensitiveData() {
        workspaceGuardrailsFactory = _ -> Optional.of(createSensitiveDataGuardrails());
    }

    private static WorkspaceGuardrails createSensitiveDataGuardrails() {
        SensitiveDataRedactor sensitiveDataRedactor = SensitiveDataRedactor.strict(
            List.of(new RegexPiiDetector(), new RegexSecretDetector()));

        return new WorkspaceGuardrailsImpl(
            new GuardrailsPolicy(Set.of(SensitiveKind.PII, SensitiveKind.SECRET), false, List.of(), List.of()),
            sensitiveDataRedactor, new GuardrailsMetrics(mock(ObjectProvider.class)), JsonMapper.builder()
                .build(),
            Set.of("createProjectWorkflow", "updateWorkflow"), Set.of("buildWorkflow"));
    }

    private static String findToken(Pattern tokenPattern, String text) {
        Matcher matcher = tokenPattern.matcher(text);

        assertThat(matcher.find()).isTrue();

        return matcher.group();
    }

    private static List<String> findTokens(String text) {
        Pattern anyTokenPattern = Pattern.compile("\\[REDACTED_SECRET[^]]*]");

        Matcher matcher = anyTokenPattern.matcher(text);

        return matcher.results()
            .map(MatchResult::group)
            .toList();
    }

    private String getLastPromptText() {
        Prompt prompt = providerChatModel.prompts.getLast();

        return prompt.getContents();
    }

    private static String getText(List<BaseEvent> events) {
        return events.stream()
            .filter(TextMessageContentEvent.class::isInstance)
            .map(event -> ((TextMessageContentEvent) event).getDelta())
            .collect(Collectors.joining());
    }

    private static ChatResponse toolCall(String toolName, String arguments) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", toolName, arguments)))
            .build();

        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }

    private static ChatResponse textChunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private void activateDefaultProvider() {
        when(aiProviderFacade.getAiDefaultChatModel(ENVIRONMENT))
            .thenReturn(new AiDefaultModelDTO(Provider.ANTHROPIC.getKey(), DEFAULT_MODEL));
        when(aiProviderFacade.getAiDefaultChatModelApiKey(anyInt()))
            .thenReturn(new AiDefaultModelWithApiKeyDTO(Provider.ANTHROPIC, DEFAULT_MODEL, "anthropic-key", null));
        when(aiProviderFacade.getApiKey(Provider.ANTHROPIC.getKey(), ENVIRONMENT)).thenReturn("anthropic-key");
    }

    private List<BaseEvent> runTurn(String mode, @Nullable String selectedModel) {
        return runTurn(mode, selectedModel, MESSAGE);
    }

    private List<BaseEvent> runTurn(String mode, @Nullable String selectedModel, String message) {
        return runTurn(mode, selectedModel, message, WORKSPACE_ID, THREAD_ID);
    }

    private List<BaseEvent> runTurn(
        String mode, @Nullable String selectedModel, String message, long workspaceId, String threadId) {

        startTurn(mode, selectedModel, message, workspaceId, threadId, MESSAGE_ID);

        return awaitRun(threadId);
    }

    private List<BaseEvent> awaitRun(String threadId) {
        Flux<BaseEvent> runEvents = attachEvents(inFlightAiHubRunRegistry, threadId)
            .orElseThrow();

        return runEvents.collectList()
            .block(Duration.ofSeconds(30));
    }

    private void startTurn(String mode, @Nullable String selectedModel) {
        startTurn(mode, selectedModel, MESSAGE, WORKSPACE_ID, THREAD_ID, MESSAGE_ID);
    }

    private void startTurn(
        String mode, @Nullable String selectedModel, String message, long workspaceId, String threadId,
        String messageId) {

        State state = new State();

        state.set("mode", mode);
        state.set(AiHubStateKeys.WORKSPACE_ID, workspaceId);
        state.set(AiHubStateKeys.ENVIRONMENT_ID, ENVIRONMENT);

        if (selectedModel != null) {
            state.set(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY, Provider.OPEN_AI.getKey());
            state.set(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY, selectedModel);
        }

        UserMessage userMessage = new UserMessage();

        userMessage.setId(messageId);
        userMessage.setContent(message);

        List<BaseMessage> messages = new ArrayList<>();

        messages.add(userMessage);

        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setMessages(messages);
        agUiParameters.setRunId("run-1");
        agUiParameters.setState(state);
        agUiParameters.setThreadId(threadId);

        aiHubApiController.chat(agUiParameters);
    }

    private List<AiHubToolApproval.Status> getApprovalStatuses() {
        List<AiHubToolApproval> aiHubToolApprovals = aiHubToolApprovalService.list(
            Objects.requireNonNull(aiHubChat.getId()));

        return aiHubToolApprovals.stream()
            .map(AiHubToolApproval::getStatus)
            .toList();
    }

    private @Nullable String updatePreview(String lastPreview) {
        AiHubChat updatedChat = aiHubChatFacade.updateChat(
            WORKSPACE_ID, Objects.requireNonNull(aiHubChat.getId()), new AiHubChatPatch(null, lastPreview, null));

        return updatedChat.getLastPreview();
    }

    private List<String> sentToolNames() {
        assertThat(providerChatModel.prompts).hasSize(1);

        ChatOptions chatOptions = providerChatModel.prompts.getFirst()
            .getOptions();

        assertThat(chatOptions).isInstanceOf(ToolCallingChatOptions.class);

        List<ToolCallback> toolCallbacks = Objects.requireNonNull(
            ((ToolCallingChatOptions) chatOptions).getToolCallbacks(), "The prompt carries no tool callbacks");

        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }

    @Configuration
    static class AiHubTurnToolDispatchIntTestConfiguration {

        @Bean
        AiHubChatService aiHubChatService(
            AiHubChatRepository aiHubChatRepository, AiHubToolApprovalService aiHubToolApprovalService,
            PlatformTransactionManager transactionManager, ApplicationEventPublisher eventPublisher) {

            AiHubSessionMemory aiHubSessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
                .build(), null);
            WebhookResumeRegistry webhookResumeRegistry = new WebhookResumeRegistry(
                new ConcurrentMapCacheManager(WebhookResumeRegistry.CACHE_NAME));

            return new AiHubChatServiceImpl(
                aiHubChatRepository, aiHubToolApprovalService, aiHubSessionMemory, new InFlightAiHubRunRegistry(),
                transactionManager,
                webhookResumeRegistry, eventPublisher);
        }

        @Bean
        AiHubToolApprovalService aiHubToolApprovalService(AiHubToolApprovalRepository aiHubToolApprovalRepository) {
            return new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository);
        }
    }

    private static final class PromptCapturingChatModel implements ChatModel {

        private final List<Prompt> prompts = new CopyOnWriteArrayList<>();

        private volatile @Nullable RuntimeException streamFailure;
        private volatile @Nullable Flux<ChatResponse> streamOverride;

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);

            return chatResponse();
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            prompts.add(prompt);

            RuntimeException failure = streamFailure;

            if (failure != null) {
                return Flux.error(failure);
            }

            Flux<ChatResponse> override = streamOverride;

            if (override != null) {
                return override;
            }

            return Flux.just(chatResponse());
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        private static ChatResponse chatResponse() {
            return new ChatResponse(List.of(new Generation(new AssistantMessage("Done."))));
        }
    }

    private static Optional<Flux<BaseEvent>> attachEvents(
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry, String threadId) {

        return inFlightAiHubRunRegistry.attach(threadId, "run-1")
            .filter(Attachment.Events.class::isInstance)
            .map(attachment -> ((Attachment.Events) attachment).events());
    }
}
