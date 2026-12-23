/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.event.BaseEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.TextMessageContentEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.agent.CopilotChatClientResolver;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.Attachment;
import com.bytechef.ee.ai.hub.config.AiHubAgentFixtures;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacadeImpl;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.ee.ai.hub.web.rest.AiHubApiController;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolverImpl;
import com.bytechef.platform.ai.provider.catalog.CatalogChatModel;
import com.bytechef.platform.ai.provider.catalog.CatalogChatModelFactory;
import com.bytechef.platform.ai.provider.dto.AiDefaultModelDTO;
import com.bytechef.platform.ai.provider.dto.AiDefaultModelWithApiKeyDTO;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import reactor.core.publisher.Flux;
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
    private static final String SELECTED_MODEL = "gpt-selected";
    private static final String THREAD_ID = "thread-tool-dispatch";
    private static final long USER_ID = 1L;
    private static final long WORKSPACE_ID = 7L;

    private final AiProviderFacade aiProviderFacade = mock(AiProviderFacade.class);
    private final CatalogChatModelFactory catalogChatModelFactory = mock(CatalogChatModelFactory.class);
    private final PromptCapturingChatModel providerChatModel = new PromptCapturingChatModel();

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubToolApprovalService aiHubToolApprovalService;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubChatService aiHubChatService;

    private AiHubChat aiHubChat;
    private AiHubApiController aiHubApiController;
    private AiHubAgentFixtures aiHubAgentFixtures;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    @BeforeEach
    @SuppressWarnings("unchecked")
    public void beforeEach() throws AGUIException {
        aiHubAgentFixtures = AiHubAgentFixtures.withBuildWorkflow(aiHubChatService, aiHubToolApprovalService);
        inFlightAiHubRunRegistry = aiHubAgentFixtures.inFlightAiHubRunRegistry;

        when(catalogChatModelFactory.createChatModel(any(), anyString(), any(), any())).thenReturn(providerChatModel);
        when(catalogChatModelFactory.createChatModel(any(), anyString(), any(), any(), any(), any()))
            .thenReturn(providerChatModel);
        when(aiProviderFacade.getChatTemperature(anyString())).thenReturn(null);

        CatalogChatModel catalogChatModel = new CatalogChatModel(aiProviderFacade, catalogChatModelFactory);
        AiHubChatClientResolver aiHubChatClientResolver = new AiHubChatClientResolver(
            new CopilotChatClientResolver(
                new ApplicationProperties(),
                new CatalogChatClientResolverImpl(catalogChatModelFactory, aiProviderFacade)));

        AiHubAgents aiHubAgents = new AiHubAgents(
            List.of(
                aiHubAgentFixtures.askAgent(catalogChatModel, aiHubChatClientResolver),
                aiHubAgentFixtures.buildAgent(catalogChatModel, aiHubChatClientResolver)));

        aiHubChat = aiHubChatService.create(WORKSPACE_ID, USER_ID, ENVIRONMENT, THREAD_ID);

        User currentUser = mock(User.class);

        when(currentUser.getId()).thenReturn(USER_ID);

        UserService userService = mock(UserService.class);

        when(userService.getCurrentUser()).thenReturn(currentUser);

        AiHubChatFacade aiHubChatFacade = new AiHubChatFacadeImpl(
            mock(AiHubChatArtifactService.class), aiHubChatService,
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()),
            mock(AiHubChatTitleGenerator.class), inFlightAiHubRunRegistry, aiHubAgents, aiHubToolApprovalService,
            userService, mock(ProjectDeploymentFacade.class), mock(PropertyService.class),
            mock(WebhookBridgeAgent.class), mock(WorkflowChatRequestFollower.class));

        aiHubApiController = new AiHubApiController(aiHubChatFacade);
    }

    @AfterEach
    public void afterEach() {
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
    public void testAStopInterruptsTheWaitForAReportOfThePreview() throws InterruptedException {
        activateDefaultProvider();

        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of()));
        when(aiHubAgentFixtures.byteChefAppBuilderFacade.getApps(WORKSPACE_ID))
            .thenReturn(List.of(new ByteChefAppSummaryDTO(5L, 6L, "Orders", List.of())));

        CountDownLatch waitStartedLatch = new CountDownLatch(1);
        AtomicInteger reportReadCount = new AtomicInteger();
        AtomicReference<Thread> toolThreadReference = new AtomicReference<>();

        when(aiHubAgentFixtures.byteChefAppPreviewReportFacade.getReport(5L, "abc")).thenAnswer(invocation -> {
            toolThreadReference.set(Thread.currentThread());
            reportReadCount.incrementAndGet();
            waitStartedLatch.countDown();

            return Optional.empty();
        });

        AssistantMessage toolCallMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(
                List.of(
                    new AssistantMessage.ToolCall(
                        "call-errors", "function", "getByteChefAppPreviewErrors",
                        "{\"appId\":5,\"sourceSha256\":\"abc\"}")))
            .build();

        providerChatModel.streamOverride = Flux.just(new ChatResponse(List.of(new Generation(toolCallMessage))));

        startTurn("BUILD", null);

        assertThat(waitStartedLatch.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(isInToolWait(toolThreadReference.get())).isTrue();

        inFlightAiHubRunRegistry.cancel(THREAD_ID, null);

        for (int attempt = 0; attempt < 60 && isInToolWait(toolThreadReference.get()); attempt++) {
            Thread.sleep(50);
        }

        assertThat(isInToolWait(toolThreadReference.get())).isFalse();

        int reportReadCountAfterStop = reportReadCount.get();

        Thread.sleep(2500);

        assertThat(reportReadCount).hasValue(reportReadCountAfterStop);
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
        assertThat(providerChatModel.prompts).hasSize(1);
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

    private static ChatResponse textChunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static boolean isInToolWait(Thread thread) {
        return Stream.of(thread.getStackTrace())
            .map(StackTraceElement::getMethodName)
            .anyMatch("waitForReport"::equals);
    }

    private void activateDefaultProvider() {
        when(aiProviderFacade.getAiDefaultChatModel(ENVIRONMENT))
            .thenReturn(new AiDefaultModelDTO(Provider.ANTHROPIC.getKey(), DEFAULT_MODEL));
        when(aiProviderFacade.getAiDefaultChatModelApiKey(anyInt()))
            .thenReturn(new AiDefaultModelWithApiKeyDTO(Provider.ANTHROPIC, DEFAULT_MODEL, "anthropic-key", null));
        when(aiProviderFacade.getApiKey(Provider.ANTHROPIC.getKey(), ENVIRONMENT)).thenReturn("anthropic-key");
    }

    private List<BaseEvent> runTurn(String mode, @Nullable String selectedModel) {
        startTurn(mode, selectedModel);

        Flux<BaseEvent> runEvents = attachEvents(inFlightAiHubRunRegistry, THREAD_ID)
            .orElseThrow();

        return runEvents.collectList()
            .block(Duration.ofSeconds(30));
    }

    private void startTurn(String mode, @Nullable String selectedModel) {
        State state = new State();

        state.set("mode", mode);
        state.set(AiHubStateKeys.WORKSPACE_ID, WORKSPACE_ID);
        state.set(AiHubStateKeys.ENVIRONMENT_ID, ENVIRONMENT);

        if (selectedModel != null) {
            state.set(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY, Provider.OPEN_AI.getKey());
            state.set(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY, selectedModel);
        }

        UserMessage userMessage = new UserMessage();

        userMessage.setId("message-1");
        userMessage.setContent("Create a project that posts a daily Slack message");

        List<BaseMessage> messages = new ArrayList<>();

        messages.add(userMessage);

        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setMessages(messages);
        agUiParameters.setRunId("run-1");
        agUiParameters.setState(state);
        agUiParameters.setThreadId(THREAD_ID);

        aiHubApiController.chat(agUiParameters);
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
