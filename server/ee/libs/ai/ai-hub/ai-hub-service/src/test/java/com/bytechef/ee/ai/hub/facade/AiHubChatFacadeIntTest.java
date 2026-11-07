/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.state.State;
import com.agui.core.tool.Tool;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.ChatWorkflow;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubChatFacadeIntTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final long OTHER_USER_ID = 11L;
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long OWNER_USER_ID = 10L;
    private static final String THREAD_ID = "thread-1";
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AiHubToolApprovalRepository approvalRepository;

    @Autowired
    private AiHubChatArtifactRepository chatArtifactRepository;

    @Autowired
    private AiHubChatRepository chatRepository;

    private AiHubSpringAIAgent askAgent;
    private AiHubSpringAIAgent buildAgent;
    private AiHubChatFacade chatFacade;
    private AiHubChatServiceImpl chatService;
    private AiHubChatTitleGenerator chatTitleGenerator;
    private InFlightAiHubRunRegistry inFlightRunRegistry;
    private AiHubSessionMemory sessionMemory;
    private AiHubToolApprovalServiceImpl toolApprovalService;
    private UserService userService;
    private ProjectDeploymentFacade projectDeploymentFacade;

    @BeforeEach
    public void beforeEach() {
        askAgent = mock(AiHubSpringAIAgent.class);
        buildAgent = mock(AiHubSpringAIAgent.class);
        chatTitleGenerator = mock(AiHubChatTitleGenerator.class);
        inFlightRunRegistry = new InFlightAiHubRunRegistry();
        sessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);
        toolApprovalService = new AiHubToolApprovalServiceImpl(approvalRepository);
        userService = mock(UserService.class);
        projectDeploymentFacade = mock(ProjectDeploymentFacade.class);

        when(askAgent.getMode()).thenReturn(Mode.ASK);
        when(buildAgent.getMode()).thenReturn(Mode.BUILD);
        when(userService.getCurrentUser()).thenReturn(user(OWNER_USER_ID));

        chatService = new AiHubChatServiceImpl(
            chatRepository, toolApprovalService, sessionMemory, inFlightRunRegistry, transactionManager,
            mock(WebhookResumeRegistry.class), mock(ApplicationEventPublisher.class));

        chatFacade = chatFacade(chatService, toolApprovalService, List.of(askAgent, buildAgent));
    }

    @AfterEach
    public void afterEach() {
        chatArtifactRepository.deleteAll();
        approvalRepository.deleteAll();
        chatRepository.deleteAll();
    }

    @Test
    public void testGenerateTitleShortCircuitsWhenNotAutoTitled() {
        AiHubChat chat = buildChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        chat.setTitle("Kept title");
        chat.setAutoTitled(false);

        AiHubChat existingChat = chatRepository.save(chat);

        AiHubChat result = chatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getId()).isEqualTo(existingChat.getId());
        assertThat(result.getTitle()).isEqualTo("Kept title");

        verify(chatTitleGenerator, never()).generateTitle(any());

        AiHubChat persistedChat = getChat(existingChat.getId());

        assertThat(persistedChat.getTitle()).isEqualTo("Kept title");
        assertThat(persistedChat.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    public void testGenerateTitlePersistsModelOutput() {
        AiHubChat existingChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);
        appendEvent(THREAD_ID, "event-1", new UserMessage("Hello"), Instant.parse("2026-04-23T10:00:00Z"));

        when(chatTitleGenerator.generateTitle(anyList())).thenReturn("Fresh title");

        AiHubChat result = chatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getTitle()).isEqualTo("Fresh title");
        assertThat(result.isAutoTitled()).isFalse();

        AiHubChat persistedChat = getChat(existingChat.getId());

        assertThat(persistedChat.getTitle()).isEqualTo("Fresh title");
        assertThat(persistedChat.isAutoTitled()).isFalse();

        List<AiHubChatMessage> titleMessages = capturedTitleMessages();

        assertThat(titleMessages).extracting(AiHubChatMessage::content)
            .containsExactly("Hello");
    }

    @Test
    public void testGenerateTitleSwallowsBlankModelOutputWithoutPatch() {
        AiHubChat existingChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        when(chatTitleGenerator.generateTitle(anyList())).thenReturn("");

        AiHubChat result = chatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getId()).isEqualTo(existingChat.getId());
        assertThat(result.getTitle()).isNull();

        AiHubChat persistedChat = getChat(existingChat.getId());

        assertThat(persistedChat.getTitle()).isNull();
        assertThat(persistedChat.isAutoTitled()).isTrue();
        assertThat(persistedChat.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    public void testGenerateTitleReturnsTheExistingRowWhenTheChatIsDeletedMidFlight() {
        AiHubChat existingChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        when(chatTitleGenerator.generateTitle(anyList())).thenAnswer(invocation -> {
            chatRepository.deleteById(existingChat.getId());

            return "Fresh title";
        });

        AiHubChat result = chatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getId()).isEqualTo(existingChat.getId());
        assertThat(result.getTitle()).isNull();
        assertThat(chatRepository.findById(existingChat.getId())).isEmpty();
    }

    @Test
    public void testTruncateChatMessagesTruncatesTheChatSession() {
        AiHubChat chat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);
        appendEvent(THREAD_ID, "event-100", new UserMessage("one"), Instant.ofEpochMilli(100));
        appendEvent(THREAD_ID, "event-200", new AssistantMessage("two"), Instant.ofEpochMilli(200));
        appendEvent(THREAD_ID, "event-300", new UserMessage("three"), Instant.ofEpochMilli(300));

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        OptionalInt deleted = Objects.requireNonNull(
            transactionTemplate.execute(
                transactionStatus -> chatFacade.truncateChatMessages(WORKSPACE_ID, chat.getId(), "event-200", false)));

        assertThat(deleted).hasValue(2);

        List<String> activeEventIds = sessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active())
            .stream()
            .map(SessionEvent::getId)
            .toList();

        assertThat(activeEventIds).containsExactly("event-100");
    }

    @Test
    public void testGetChatsDefaultsStatusToActive() {
        AiHubChat activeChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, "thread-active");
        AiHubChat archivedChat = buildChat(OWNER_USER_ID, WORKSPACE_ID, "thread-archived");

        archivedChat.setStatus(AiHubChatStatus.ARCHIVED);

        chatRepository.save(archivedChat);
        saveChat(OTHER_USER_ID, WORKSPACE_ID, "thread-other-user");
        saveChat(OWNER_USER_ID, OTHER_WORKSPACE_ID, "thread-other-workspace");

        List<AiHubChat> chats = chatFacade.getChats(WORKSPACE_ID, 0, null);

        assertThat(chats).extracting(AiHubChat::getId)
            .containsExactly(activeChat.getId());
    }

    @Test
    public void testCancelRunCancelsTheChatsRun() {
        AiHubChat chat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertThat(chatFacade.cancelRun(WORKSPACE_ID, chat.getId(), "run-1")).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    public void testTurnReplacesForgedVerifiedKeysInTheState() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        AgUiParameters agUiParameters = agUiParameters("run-1");
        State state = agUiParameters.getState();

        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 999L);
        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 999L);
        state.set(AiHubStateKeys.VERIFIED_THREAD_ID, "forged-thread");

        startTurn(Mode.ASK, agUiParameters);

        Map<String, Object> stateMap = capturedParameters(askAgent).getState()
            .getState();

        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_THREAD_ID)).isEqualTo(THREAD_ID);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID)).isEqualTo(WORKSPACE_ID);
        assertThat(stateMap.get(AiHubStateKeys.AUTHENTICATED_USER_ID)).isEqualTo(OWNER_USER_ID);
    }

    @Test
    public void testTurnOnAnExistingChatDoesNotCreateAnother() {
        AiHubChat existingChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        startTurn(Mode.ASK, agUiParameters("run-1"));

        assertThat(chatRepository.findAll()).extracting(AiHubChat::getId)
            .containsExactly(existingChat.getId());

        verify(askAgent).runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class));
    }

    @Test
    public void testAgentThreadIdEqualsTheVerifiedThreadIdWhenTheStateCarriesAnotherOne() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);
        saveChat(OTHER_USER_ID, WORKSPACE_ID, "victim-thread");

        AgUiParameters agUiParameters = agUiParameters("run-1");

        agUiParameters.setThreadId("victim-thread");
        agUiParameters.getState()
            .set(AiHubStateKeys.THREAD_ID, "victim-thread");

        startTurn(Mode.ASK, agUiParameters);

        RunAgentParameters parameters = capturedParameters(askAgent);
        Map<String, Object> stateMap = parameters.getState()
            .getState();

        assertThat(parameters.getThreadId()).isEqualTo(THREAD_ID);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_THREAD_ID)).isEqualTo(THREAD_ID);
        assertThat(inFlightRunRegistry.isInFlight("victim-thread")).isFalse();
    }

    @Test
    public void testClientSuppliedToolsNeverReachTheAgent() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        AgUiParameters agUiParameters = agUiParameters("run-1");

        agUiParameters.setTools(List.of(new Tool("clientTool", "client tool", null)));

        startTurn(Mode.ASK, agUiParameters);

        assertThat(capturedParameters(askAgent).getTools()).isEmpty();
    }

    @Test
    public void testSecondConcurrentTurnOnTheSameChatIsAConflict() {
        AiHubChat chat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);
        AiHubToolApproval firstTurnApproval = savePendingApproval(chat.getId());

        startTurn(Mode.ASK, agUiParameters("run-1"));

        AiHubToolApproval secondTurnApproval = savePendingApproval(chat.getId());

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-2")))
            .isInstanceOf(ConflictException.class)
            .hasMessage(AiHubChatFacade.TURN_IN_FLIGHT);

        verify(askAgent, times(1)).runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class));

        assertThat(getApprovalStatus(firstTurnApproval.getId())).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
        assertThat(getApprovalStatus(secondTurnApproval.getId())).isEqualTo(AiHubToolApproval.Status.PENDING);
    }

    @Test
    public void testTurnOnAnotherUsersChatIsForbidden() {
        AiHubChat otherUsersChat = saveChat(OTHER_USER_ID, WORKSPACE_ID, THREAD_ID);
        AiHubToolApproval pendingApproval = savePendingApproval(otherUsersChat.getId());

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(ForbiddenException.class);

        assertThat(chatRepository.findAll()).extracting(AiHubChat::getId)
            .containsExactly(otherUsersChat.getId());
        assertThat(getApprovalStatus(pendingApproval.getId())).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(inFlightRunRegistry.isInFlight(THREAD_ID)).isFalse();

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testTurnOnAChatInDeletedStatusIsForbidden() {
        AiHubChat chat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        chat.setStatus(AiHubChatStatus.DELETED);

        chatRepository.save(chat);

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(ForbiddenException.class);

        verify(askAgent, never()).runAgent(any(), any());
        assertThat(inFlightRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    @Test
    public void testTurnOnARetiredThreadIsNotFoundAndCreatesNoChat() {
        inFlightRunRegistry.retireThread(THREAD_ID);

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(NotFoundException.class)
            .hasMessage("CHAT_NOT_FOUND");

        assertThat(chatRepository.count()).isZero();

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testTurnOnAChatOfAnotherWorkspaceIsForbidden() {
        saveChat(OWNER_USER_ID, OTHER_WORKSPACE_ID, THREAD_ID);

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(ForbiddenException.class);

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testTurnOnAThreadWithoutAChatIsNotFoundAndCreatesNone() {
        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(NotFoundException.class)
            .hasMessage("CHAT_NOT_FOUND");

        assertThat(chatRepository.count()).isZero();
        assertThat(inFlightRunRegistry.isInFlight(THREAD_ID)).isFalse();

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testBuildModeRunsTheBuildAgent() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        startTurn(Mode.BUILD, agUiParameters("run-1"));

        verify(buildAgent).runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class));
        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testNewTurnSupersedesPendingApprovals() {
        AiHubChat chat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);
        AiHubToolApproval pendingApproval = savePendingApproval(chat.getId());

        List<AiHubToolApproval.Status> statusWhenAgentRan = new ArrayList<>();

        when(askAgent.runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class))).thenAnswer(invocation -> {
            statusWhenAgentRan.add(getApprovalStatus(pendingApproval.getId()));

            return null;
        });

        startTurn(Mode.ASK, agUiParameters("run-1"));

        assertThat(statusWhenAgentRan).containsExactly(AiHubToolApproval.Status.SUPERSEDED);
    }

    @Test
    public void testFailureBeforeTheAgentStartsReleasesTheChat() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        AiHubChatFacade failingSupersedeChatFacade = chatFacade(
            chatService, new FailingSupersedeToolApprovalService(approvalRepository), List.of(askAgent, buildAgent));

        assertThatThrownBy(
            () -> failingSupersedeChatFacade.startTurn(
                WORKSPACE_ID, Mode.ASK, THREAD_ID, null, agUiParameters("run-1")))
                    .isInstanceOf(IllegalStateException.class);

        assertThat(inFlightRunRegistry.isInFlight(THREAD_ID)).isFalse();

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testAttachAnswersAnUnknownAndANonViewableThreadIdentically() {
        saveChat(OTHER_USER_ID, WORKSPACE_ID, THREAD_ID);

        NotFoundException unknownThreadException = catchThrowableOfType(
            NotFoundException.class, () -> chatFacade.attachTurn("unknown-thread"));

        inFlightRunRegistry.tryStart(THREAD_ID, "run-1");

        NotFoundException nonViewableThreadException = catchThrowableOfType(
            NotFoundException.class, () -> chatFacade.attachTurn(THREAD_ID));

        assertThat(nonViewableThreadException).hasMessage(unknownThreadException.getMessage());
    }

    @Test
    public void testAttachReturnsAnEmitterForAViewableThreadWithARun() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        inFlightRunRegistry.tryStart(THREAD_ID, "run-1");

        assertThat(chatFacade.attachTurn(THREAD_ID)).isInstanceOf(SseEmitter.class);
    }

    @Test
    public void testAttachIsNotFoundWhenNoRunIsRegistered() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        assertThatThrownBy(() -> chatFacade.attachTurn(THREAD_ID))
            .isInstanceOf(NotFoundException.class)
            .hasMessage("No in-flight run for thread");
    }

    @Test
    public void testGenerateTitleNeverRetitlesAWorkflowChat() {
        AiHubChat chat = buildChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        chat.setKind(AiHubChatKind.WORKFLOW_CHAT);

        AiHubChat existingChat = chatRepository.save(chat);

        AiHubChat result = chatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getTitle()).isNull();

        verify(chatTitleGenerator, never()).generateTitle(any());
    }

    @Test
    public void testCreateWorkflowChatRefusesAnExecutionIdOutsideTheWorkspaceListing() {
        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "exec-x")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatFacade.createWorkflowChat(WORKSPACE_ID, 0, "exec-x", null))
            .isInstanceOf(ForbiddenException.class);

        assertThat(chatRepository.count()).isZero();
    }

    @Test
    public void testCreateWorkflowChatPersistsAChatOwnedByTheCurrentUser() {
        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "exec-1"))
            .thenReturn(Optional.of(new ChatWorkflow(42L, 100L, "Support", 5L, "exec-1", "workflow-1", "Support bot")));

        AiHubChat result = chatFacade.createWorkflowChat(WORKSPACE_ID, 0, "exec-1", "Title");

        AiHubChat persistedChat = getChat(result.getId());

        assertThat(persistedChat.getUserId()).isEqualTo(OWNER_USER_ID);
        assertThat(persistedChat.getKind()).isEqualTo(AiHubChatKind.WORKFLOW_CHAT);
        assertThat(persistedChat.getWorkflowExecutionId()).isEqualTo("exec-1");
        assertThat(persistedChat.getTitle()).isEqualTo("Title");
    }

    @Test
    public void testBulkArchiveWorkflowChatsArchivesOnlyTheCurrentUsersChats() {
        AiHubChat ownChat = chatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);
        AiHubChat otherUsersChat = chatService.createWorkflowChat(
            WORKSPACE_ID, OTHER_USER_ID, 0, "exec-1", null);

        assertThat(chatFacade.bulkArchiveWorkflowChats(WORKSPACE_ID, 0)).isEqualTo(1);

        AiHubChat persistedOwnChat = getChat(ownChat.getId());
        AiHubChat persistedOtherUsersChat = getChat(otherUsersChat.getId());

        assertThat(persistedOwnChat.getStatus()).isEqualTo(AiHubChatStatus.ARCHIVED);
        assertThat(persistedOtherUsersChat.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testCancelWorkflowChatTurnCancelsTheChatsLiveRun() {
        AiHubChat chat = chatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightRunRegistry.tryStart(chat.getThreadId(), "run-1")
            .orElseThrow();

        assertThat(chatFacade.cancelWorkflowChatTurn(WORKSPACE_ID, chat.getId())).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    private AiHubChatFacade chatFacade(
        AiHubChatServiceImpl aiHubChatService, AiHubToolApprovalServiceImpl aiHubToolApprovalService,
        List<AiHubSpringAIAgent> agents) {

        AiHubChatArtifactServiceImpl chatArtifactService = new AiHubChatArtifactServiceImpl(
            chatArtifactRepository, aiHubChatService, JsonMapper.builder()
                .build(),
            mock(ProjectWorkflowService.class));

        return new AiHubChatFacadeImpl(
            chatArtifactService, aiHubChatService, new AiHubChatStreamer(inFlightRunRegistry, new JsonMapper()),
            chatTitleGenerator, inFlightRunRegistry, new AiHubAgents(agents), aiHubToolApprovalService, userService,
            projectDeploymentFacade, mock(WebhookBridgeAgent.class));
    }

    private void startTurn(Mode mode, AgUiParameters agUiParameters) {
        chatFacade.startTurn(WORKSPACE_ID, mode, THREAD_ID, null, agUiParameters);
    }

    private void appendEvent(String threadId, String eventId, Message message, Instant timestamp) {
        sessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(eventId)
                .sessionId(threadId)
                .timestamp(timestamp)
                .message(message)
                .build());
    }

    @SuppressWarnings("unchecked")
    private List<AiHubChatMessage> capturedTitleMessages() {
        ArgumentCaptor<List<AiHubChatMessage>> messagesCaptor = ArgumentCaptor.forClass(List.class);

        verify(chatTitleGenerator).generateTitle(messagesCaptor.capture());

        return messagesCaptor.getValue();
    }

    private void createSession(String threadId) {
        sessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(threadId)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());
    }

    private AiHubToolApproval.Status getApprovalStatus(long approvalId) {
        AiHubToolApproval approval = approvalRepository.findById(approvalId)
            .orElseThrow();

        return approval.getStatus();
    }

    private AiHubChat getChat(long chatId) {
        return chatRepository.findById(chatId)
            .orElseThrow();
    }

    private AiHubChat saveChat(long userId, long workspaceId, String threadId) {
        return chatRepository.save(buildChat(userId, workspaceId, threadId));
    }

    private AiHubToolApproval savePendingApproval(long chatId) {
        AiHubToolApproval approval = new AiHubToolApproval();

        approval.setChatId(chatId);
        approval.setRequestedByUserId(OWNER_USER_ID);
        approval.setToolName("deleteWorkflow");
        approval.setArguments("{}");
        approval.setStatus(AiHubToolApproval.Status.PENDING);
        approval.setMode("BUILD");
        approval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        return approvalRepository.save(approval);
    }

    private static AgUiParameters agUiParameters(String runId) {
        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setState(new State());
        agUiParameters.setThreadId(THREAD_ID);
        agUiParameters.setRunId(runId);

        return agUiParameters;
    }

    private static AiHubChat buildChat(long userId, long workspaceId, String threadId) {
        AiHubChat chat = new AiHubChat(userId);

        chat.setThreadId(threadId);
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setCreatedAt(CREATED_AT);
        chat.setUpdatedAt(CREATED_AT);
        chat.setWorkspaceId(workspaceId);

        return chat;
    }

    private static RunAgentParameters capturedParameters(AiHubSpringAIAgent agent) {
        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(agent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        return parametersCaptor.getValue();
    }

    private static User user(long id) {
        User user = new User();

        user.setId(id);
        user.setLogin("user-" + id);
        user.setAuthorityIds(List.of());

        return user;
    }

    private static class FailingSupersedeToolApprovalService extends AiHubToolApprovalServiceImpl {

        FailingSupersedeToolApprovalService(AiHubToolApprovalRepository approvalRepository) {
            super(approvalRepository);
        }

        @Override
        public int supersedePending(long chatId) {
            throw new IllegalStateException("database down");
        }
    }
}
