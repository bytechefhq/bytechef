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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.state.State;
import com.agui.core.tool.Tool;
import com.agui.server.LocalAgent;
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
import com.bytechef.ee.ai.hub.agent.TurnAcceptedSubscriber;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicReference;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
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
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    private AiHubSpringAIAgent askAgent;
    private AiHubSpringAIAgent buildAgent;
    private AiHubChatFacade aiHubChatFacade;
    private AiHubChatServiceImpl aiHubChatService;
    private AiHubChatTitleGenerator aiHubChatTitleGenerator;
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private AiHubSessionMemory aiHubSessionMemory;
    private AiHubToolApprovalServiceImpl aiHubToolApprovalService;
    private UserService userService;
    private ProjectDeploymentFacade projectDeploymentFacade;
    private WebhookBridgeAgent webhookBridgeAgent;

    @BeforeEach
    public void beforeEach() {
        askAgent = mock(AiHubSpringAIAgent.class);
        buildAgent = mock(AiHubSpringAIAgent.class);
        aiHubChatTitleGenerator = mock(AiHubChatTitleGenerator.class);
        inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        aiHubSessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);
        aiHubToolApprovalService = new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository);
        userService = mock(UserService.class);
        projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
        webhookBridgeAgent = mock(WebhookBridgeAgent.class);

        when(askAgent.getMode()).thenReturn(Mode.ASK);
        when(buildAgent.getMode()).thenReturn(Mode.BUILD);
        when(userService.getCurrentUser()).thenReturn(user(OWNER_USER_ID));

        aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService, aiHubSessionMemory, inFlightAiHubRunRegistry,
            transactionManager,
            mock(WebhookResumeRegistry.class), mock(ApplicationEventPublisher.class));

        aiHubChatFacade = chatFacade(aiHubChatService, aiHubToolApprovalService, List.of(askAgent, buildAgent));

        when(askAgent.runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class))).thenAnswer(invocation -> {
            acceptTurn(invocation.getArgument(1));

            return null;
        });
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        aiHubChatArtifactRepository.deleteAll();
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testGenerateTitleShortCircuitsWhenNotAutoTitled() {
        AiHubChat aiHubChat = buildChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        aiHubChat.setTitle("Kept title");
        aiHubChat.setAutoTitled(false);

        AiHubChat existingChat = aiHubChatRepository.save(aiHubChat);

        AiHubChat result = aiHubChatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getId()).isEqualTo(existingChat.getId());
        assertThat(result.getTitle()).isEqualTo("Kept title");

        verify(aiHubChatTitleGenerator, never()).generateTitle(any());

        AiHubChat persistedChat = getChat(existingChat.getId());

        assertThat(persistedChat.getTitle()).isEqualTo("Kept title");
        assertThat(persistedChat.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    public void testGenerateTitlePersistsModelOutput() {
        AiHubChat existingChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);
        appendEvent(THREAD_ID, "event-1", new UserMessage("Hello"), Instant.parse("2026-04-23T10:00:00Z"));

        when(aiHubChatTitleGenerator.generateTitle(anyList())).thenReturn("Fresh title");

        AiHubChat result = aiHubChatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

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
    public void testGenerateTitleRunsForTheWorkspaceOfTheChat() {
        AiHubChat existingChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);
        AtomicReference<AiUsageContext> aiUsageContextReference = new AtomicReference<>();

        when(aiHubChatTitleGenerator.generateTitle(anyList())).thenAnswer(invocation -> {
            aiUsageContextReference.set(AiUsageContextHolder.fetchCurrent());

            return "Fresh title";
        });

        aiHubChatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        AiUsageContext aiUsageContext = aiUsageContextReference.get();

        assertThat(aiUsageContext.workspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(aiUsageContext.conversationId()).isEqualTo(THREAD_ID);
    }

    @Test
    public void testGenerateTitleSwallowsBlankModelOutputWithoutPatch() {
        AiHubChat existingChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        when(aiHubChatTitleGenerator.generateTitle(anyList())).thenReturn("");

        AiHubChat result = aiHubChatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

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

        when(aiHubChatTitleGenerator.generateTitle(anyList())).thenAnswer(invocation -> {
            aiHubChatRepository.deleteById(existingChat.getId());

            return "Fresh title";
        });

        AiHubChat result = aiHubChatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getId()).isEqualTo(existingChat.getId());
        assertThat(result.getTitle()).isNull();
        assertThat(aiHubChatRepository.findById(existingChat.getId())).isEmpty();
    }

    @Test
    public void testTruncateChatMessagesTruncatesTheChatSession() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);
        appendEvent(THREAD_ID, "event-100", new UserMessage("one"), Instant.ofEpochMilli(100));
        appendEvent(THREAD_ID, "event-200", new AssistantMessage("two"), Instant.ofEpochMilli(200));
        appendEvent(THREAD_ID, "event-300", new UserMessage("three"), Instant.ofEpochMilli(300));

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        OptionalInt deleted = Objects.requireNonNull(
            transactionTemplate.execute(
                transactionStatus -> aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, aiHubChat.getId(), "event-200",
                    false)));

        assertThat(deleted).hasValue(2);

        List<String> activeEventIds = aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active())
            .stream()
            .map(SessionEvent::getId)
            .toList();

        assertThat(activeEventIds).containsExactly("event-100");
    }

    @Test
    public void testFetchWorkflowChatReturnsTheCurrentUsersWorkflowChat() {
        AiHubChat workflowChat = saveWorkflowChat(OWNER_USER_ID, WORKSPACE_ID, AiHubChatKind.WORKFLOW_CHAT);

        assertThat(aiHubChatFacade.fetchWorkflowChat(WORKSPACE_ID, THREAD_ID))
            .map(AiHubChat::getId)
            .contains(workflowChat.getId());
    }

    @Test
    public void testFetchWorkflowChatSkipsAChatOfAnotherUser() {
        saveWorkflowChat(OTHER_USER_ID, WORKSPACE_ID, AiHubChatKind.WORKFLOW_CHAT);

        assertThat(aiHubChatFacade.fetchWorkflowChat(WORKSPACE_ID, THREAD_ID)).isEmpty();
    }

    @Test
    public void testFetchWorkflowChatSkipsAChatOfAnotherWorkspace() {
        saveWorkflowChat(OWNER_USER_ID, OTHER_WORKSPACE_ID, AiHubChatKind.WORKFLOW_CHAT);

        assertThat(aiHubChatFacade.fetchWorkflowChat(WORKSPACE_ID, THREAD_ID)).isEmpty();
    }

    @Test
    public void testFetchWorkflowChatSkipsAStandardChat() {
        saveWorkflowChat(OWNER_USER_ID, WORKSPACE_ID, AiHubChatKind.STANDARD);

        assertThat(aiHubChatFacade.fetchWorkflowChat(WORKSPACE_ID, THREAD_ID)).isEmpty();
    }

    @Test
    public void testGetChatsDefaultsStatusToActive() {
        AiHubChat activeChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, "thread-active");
        AiHubChat archivedChat = buildChat(OWNER_USER_ID, WORKSPACE_ID, "thread-archived");

        archivedChat.setStatus(AiHubChatStatus.ARCHIVED);

        aiHubChatRepository.save(archivedChat);
        saveChat(OTHER_USER_ID, WORKSPACE_ID, "thread-other-user");
        saveChat(OWNER_USER_ID, OTHER_WORKSPACE_ID, "thread-other-workspace");

        List<AiHubChat> chats = aiHubChatFacade.getChats(WORKSPACE_ID, 0, null);

        assertThat(chats).extracting(AiHubChat::getId)
            .containsExactly(activeChat.getId());
    }

    @Test
    public void testGetRunningChatIdsReturnsTheCurrentUsersChatsWithALiveRun() {
        AiHubChat firstChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, "thread-first");
        AiHubChat secondChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, "thread-second");

        saveChat(OWNER_USER_ID, WORKSPACE_ID, "thread-idle");
        saveChat(OTHER_USER_ID, WORKSPACE_ID, "thread-other-user");
        saveChat(OWNER_USER_ID, OTHER_WORKSPACE_ID, "thread-other-workspace");

        InFlightAiHubRunRegistry.InFlightRun firstRun = inFlightAiHubRunRegistry.tryStart("thread-first", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.tryStart("thread-second", "run-2")
            .orElseThrow();
        inFlightAiHubRunRegistry.tryStart("thread-other-user", "run-3")
            .orElseThrow();
        inFlightAiHubRunRegistry.tryStart("thread-other-workspace", "run-4")
            .orElseThrow();

        assertThat(aiHubChatFacade.getRunningChatIds(WORKSPACE_ID, 0))
            .containsExactlyInAnyOrder(firstChat.getId(), secondChat.getId());

        firstRun.complete();

        assertThat(aiHubChatFacade.getRunningChatIds(WORKSPACE_ID, 0)).containsExactly(secondChat.getId());
    }

    @Test
    public void testCancelRunCancelsTheChatsRun() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertThat(aiHubChatFacade.cancelRun(WORKSPACE_ID, aiHubChat.getId(), "run-1")).isTrue();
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

        assertThat(aiHubChatRepository.findAll()).extracting(AiHubChat::getId)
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
        assertThat(inFlightAiHubRunRegistry.isInFlight("victim-thread")).isFalse();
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
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);
        AiHubToolApproval firstTurnApproval = savePendingApproval(aiHubChat.getId());

        startTurn(Mode.ASK, agUiParameters("run-1"));

        AiHubToolApproval secondTurnApproval = savePendingApproval(aiHubChat.getId());

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-2")))
            .isInstanceOf(ConflictException.class)
            .hasMessage(AiHubChatFacade.TURN_IN_FLIGHT);

        verify(askAgent, times(1)).runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class));

        assertThat(getApprovalStatus(firstTurnApproval.getId())).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
        assertThat(getApprovalStatus(secondTurnApproval.getId())).isEqualTo(AiHubToolApproval.Status.PENDING);
    }

    @Test
    public void testTurnOnAnotherUsersChatIsNotFound() {
        AiHubChat otherUsersChat = saveChat(OTHER_USER_ID, WORKSPACE_ID, THREAD_ID);
        AiHubToolApproval pendingApproval = savePendingApproval(otherUsersChat.getId());

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(NotFoundException.class)
            .hasMessage(AiHubChatFacade.CHAT_NOT_FOUND);

        assertThat(aiHubChatRepository.findAll()).extracting(AiHubChat::getId)
            .containsExactly(otherUsersChat.getId());
        assertThat(getApprovalStatus(pendingApproval.getId())).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testTurnOnAChatInDeletedStatusIsNotFound() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        aiHubChat.setStatus(AiHubChatStatus.DELETED);

        aiHubChatRepository.save(aiHubChat);

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(NotFoundException.class)
            .hasMessage(AiHubChatFacade.CHAT_NOT_FOUND);

        verify(askAgent, never()).runAgent(any(), any());
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    @Test
    public void testTurnOnARetiredThreadIsNotFoundAndCreatesNoChat() {
        inFlightAiHubRunRegistry.retireThread(THREAD_ID);

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(NotFoundException.class)
            .hasMessage(AiHubChatFacade.CHAT_NOT_FOUND);

        assertThat(aiHubChatRepository.count()).isZero();

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testTurnOnAChatOfAnotherWorkspaceIsNotFound() {
        saveChat(OWNER_USER_ID, OTHER_WORKSPACE_ID, THREAD_ID);

        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(NotFoundException.class)
            .hasMessage(AiHubChatFacade.CHAT_NOT_FOUND);

        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testTurnOnAThreadWithoutAChatIsNotFoundAndCreatesNone() {
        assertThatThrownBy(() -> startTurn(Mode.ASK, agUiParameters("run-1")))
            .isInstanceOf(NotFoundException.class)
            .hasMessage(AiHubChatFacade.CHAT_NOT_FOUND);

        assertThat(aiHubChatRepository.count()).isZero();
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();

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
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);
        AiHubToolApproval pendingApproval = savePendingApproval(aiHubChat.getId());

        List<AiHubToolApproval.Status> statusWhenAgentRan = new ArrayList<>();

        when(askAgent.runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class))).thenAnswer(invocation -> {
            acceptTurn(invocation.getArgument(1));

            statusWhenAgentRan.add(getApprovalStatus(pendingApproval.getId()));

            return null;
        });

        startTurn(Mode.ASK, agUiParameters("run-1"));

        assertThat(statusWhenAgentRan).containsExactly(AiHubToolApproval.Status.SUPERSEDED);
    }

    @Test
    public void testNewTurnTellsTheAgentThatItsPendingApprovalWasSuperseded() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", toolCallMessage("deleteWorkflow"), Instant.ofEpochMilli(100));

        AiHubToolApproval pendingApproval = savePendingApproval(aiHubChat.getId());

        List<String> userTextsWhenAgentRan = new ArrayList<>();

        when(askAgent.runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class))).thenAnswer(invocation -> {
            acceptTurn(invocation.getArgument(1));

            userTextsWhenAgentRan.addAll(activeUserTexts());

            return null;
        });

        startTurn(Mode.ASK, agUiParameters("run-1"));

        assertThat(userTextsWhenAgentRan).singleElement()
            .asString()
            .startsWith("[tool-approval #" + pendingApproval.getId() + " superseded]\nTool: deleteWorkflow\n")
            .contains("the tool did not run");
    }

    @Test
    public void testNewTurnExpiresAPendingApprovalPastItsDeadlineAndSaysSo() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", toolCallMessage("deleteWorkflow"), Instant.ofEpochMilli(100));

        AiHubToolApproval overdueApproval = savePendingApproval(aiHubChat.getId());

        overdueApproval.setExpiresAt(Instant.now()
            .minusSeconds(1));

        AiHubToolApproval savedOverdueApproval = aiHubToolApprovalRepository.save(overdueApproval);

        startTurn(Mode.ASK, agUiParameters("run-1"));

        assertThat(getApprovalStatus(savedOverdueApproval.getId())).isEqualTo(AiHubToolApproval.Status.EXPIRED);
        assertThat(activeUserTexts()).singleElement()
            .asString()
            .startsWith("[tool-approval #" + savedOverdueApproval.getId() + " expired]\nTool: deleteWorkflow\n");
    }

    @Test
    public void testNewTurnWithoutThePendingToolCallInHistoryAddsNoNotice() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);

        savePendingApproval(aiHubChat.getId());

        startTurn(Mode.ASK, agUiParameters("run-1"));

        assertThat(activeUserTexts()).isEmpty();
    }

    @Test
    public void testFailureBeforeTheAgentStartsReleasesTheChat() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        AiHubChatFacade failingCloseChatFacade = chatFacade(
            aiHubChatService, new FailingCloseToolApprovalService(aiHubToolApprovalRepository),
            List.of(askAgent, buildAgent));

        assertThatThrownBy(
            () -> failingCloseChatFacade.startTurn(
                WORKSPACE_ID, Mode.ASK, THREAD_ID, null, agUiParameters("run-1")))
                    .isInstanceOf(IllegalStateException.class);

        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    @Test
    public void testRefusedTurnKeepsThePendingApproval() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", toolCallMessage("deleteWorkflow"), Instant.ofEpochMilli(100));

        AiHubToolApproval pendingApproval = savePendingApproval(aiHubChat.getId());

        when(askAgent.runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class))).thenReturn(null);

        startTurn(Mode.ASK, agUiParameters("run-1"));

        assertThat(getApprovalStatus(pendingApproval.getId())).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(activeUserTexts()).isEmpty();
    }

    @Test
    public void testPreviewIsTheLastStoredMessageOfTheUser() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);

        appendEvent(THREAD_ID, "event-100", new UserMessage("Ask [BLOCKED]"), Instant.ofEpochMilli(100));
        appendEvent(
            THREAD_ID, "event-200", new UserMessage("[tool-approval #1 rejected]\nTool: deleteWorkflow"),
            Instant.ofEpochMilli(200));

        aiHubChatFacade.updateChat(
            WORKSPACE_ID, aiHubChat.getId(), new AiHubChatPatch(null, "Ask Falcon", null));

        AiHubChat updatedChat = getChat(aiHubChat.getId());

        assertThat(updatedChat.getLastPreview()).isEqualTo("Ask [BLOCKED]");
    }

    @Test
    public void testPreviewOfAChatWithoutAStoredMessageIsNotSaved() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        createSession(THREAD_ID);

        aiHubChatFacade.updateChat(
            WORKSPACE_ID, aiHubChat.getId(), new AiHubChatPatch(null, "Ask Falcon", null));

        AiHubChat updatedChat = getChat(aiHubChat.getId());

        assertThat(updatedChat.getLastPreview()).isNull();
    }

    @Test
    public void testPreviewOfAWorkflowChatIsSavedAsSent() {
        AiHubChat aiHubChat = saveWorkflowChat(OWNER_USER_ID, WORKSPACE_ID, AiHubChatKind.WORKFLOW_CHAT);

        aiHubChatFacade.updateChat(
            WORKSPACE_ID, aiHubChat.getId(), new AiHubChatPatch(null, "Hi workflow", null));

        AiHubChat updatedChat = getChat(aiHubChat.getId());

        assertThat(updatedChat.getLastPreview()).isEqualTo("Hi workflow");
    }

    @Test
    public void testAttachAnswersAnUnknownAndANonViewableThreadIdentically() {
        saveChat(OTHER_USER_ID, WORKSPACE_ID, THREAD_ID);

        NotFoundException unknownThreadException = catchThrowableOfType(
            NotFoundException.class, () -> aiHubChatFacade.attachTurn("unknown-thread", "run-1"));

        inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1");

        NotFoundException nonViewableThreadException = catchThrowableOfType(
            NotFoundException.class, () -> aiHubChatFacade.attachTurn(THREAD_ID, "run-1"));

        assertThat(nonViewableThreadException).hasMessage(unknownThreadException.getMessage());
    }

    @Test
    public void testAttachReturnsAnEmitterForAViewableThreadWithARun() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1");

        assertThat(aiHubChatFacade.attachTurn(THREAD_ID, "run-1")).isInstanceOf(SseEmitter.class);
    }

    @Test
    public void testAttachIsNotFoundWhenNoRunIsRegistered() {
        saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        assertThatThrownBy(() -> aiHubChatFacade.attachTurn(THREAD_ID, "run-1"))
            .isInstanceOf(NotFoundException.class)
            .hasMessage("No in-flight run for thread");
    }

    @Test
    public void testGenerateTitleNeverRetitlesAWorkflowChat() {
        AiHubChat aiHubChat = buildChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);

        AiHubChat existingChat = aiHubChatRepository.save(aiHubChat);

        AiHubChat result = aiHubChatFacade.generateChatTitle(WORKSPACE_ID, existingChat.getId());

        assertThat(result.getTitle()).isNull();

        verify(aiHubChatTitleGenerator, never()).generateTitle(any());
    }

    @Test
    public void testCreateWorkflowChatRefusesAnExecutionIdOutsideTheWorkspaceListing() {
        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "exec-x")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiHubChatFacade.createWorkflowChat(WORKSPACE_ID, 0, "exec-x", null))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(aiHubChatRepository.count()).isZero();
    }

    @Test
    public void testCreateWorkflowChatPersistsAChatOwnedByTheCurrentUser() {
        when(projectDeploymentFacade.findWorkspaceChatWorkflow(WORKSPACE_ID, "exec-1"))
            .thenReturn(Optional.of(new ChatWorkflow(42L, 100L, "Support", 5L, "exec-1", "workflow-1", "Support bot")));

        AiHubChat result = aiHubChatFacade.createWorkflowChat(WORKSPACE_ID, 0, "exec-1", "Title");

        AiHubChat persistedChat = getChat(result.getId());

        assertThat(persistedChat.getUserId()).isEqualTo(OWNER_USER_ID);
        assertThat(persistedChat.getKind()).isEqualTo(AiHubChatKind.WORKFLOW_CHAT);
        assertThat(persistedChat.getWorkflowExecutionId()).isEqualTo("exec-1");
        assertThat(persistedChat.getTitle()).isEqualTo("Title");
    }

    @Test
    public void testBulkArchiveWorkflowChatsArchivesOnlyTheCurrentUsersChats() {
        AiHubChat ownChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);
        AiHubChat otherUsersChat = aiHubChatService.createWorkflowChat(
            WORKSPACE_ID, OTHER_USER_ID, 0, "exec-1", null);

        assertThat(aiHubChatFacade.bulkArchiveWorkflowChats(WORKSPACE_ID, 0)).isEqualTo(1);

        AiHubChat persistedOwnChat = getChat(ownChat.getId());
        AiHubChat persistedOtherUsersChat = getChat(otherUsersChat.getId());

        assertThat(persistedOwnChat.getStatus()).isEqualTo(AiHubChatStatus.ARCHIVED);
        assertThat(persistedOtherUsersChat.getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
    }

    @Test
    public void testCancelWorkflowChatTurnCancelsTheChatsLiveRun() {
        AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);

        InFlightAiHubRunRegistry.InFlightRun run = inFlightAiHubRunRegistry.tryStart(aiHubChat.getThreadId(), "run-1")
            .orElseThrow();

        assertThat(aiHubChatFacade.cancelWorkflowChatTurn(WORKSPACE_ID, aiHubChat.getId())).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    public void testDecideWorkflowChatApprovalStreamsTheRestOfTheRunIntoTheChat() {
        AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);
        LocalAgent continuationAgent = mock(LocalAgent.class);

        when(webhookBridgeAgent.decideApproval(any(AiHubChat.class), anyString(), anyBoolean(), anyMap(), any()))
            .thenReturn(continuationAgent);

        String runId = aiHubChatFacade.decideWorkflowChatApproval(
            WORKSPACE_ID, aiHubChat.getId(), "token", true, Map.of("comment", "Go ahead"));

        verify(webhookBridgeAgent).decideApproval(
            any(AiHubChat.class), eq("token"), eq(true), eq(Map.of("comment", "Go ahead")), isNull());

        RunAgentParameters runAgentParameters = capturedParameters(continuationAgent);

        assertThat(runAgentParameters.getRunId()).isEqualTo(runId);
        assertThat(runAgentParameters.getThreadId()).isEqualTo(aiHubChat.getThreadId());
        assertThat(inFlightAiHubRunRegistry.fetchActiveRunId(aiHubChat.getThreadId())).contains(runId);
    }

    @Test
    public void testDecideWorkflowChatApprovalNamesTheSignedInPerson() {
        signIn("admin", "admin@localhost.com", true);

        assertThat(decideAndCaptureResponder()).isEqualTo(Responder.byteChef("admin@localhost.com", "admin"));
    }

    @Test
    public void testDecideWorkflowChatApprovalOfAnAccountWithoutAnEmailNamesNoAddress() {
        signIn("admin", null, true);

        assertThat(decideAndCaptureResponder()).isEqualTo(Responder.byteChef("", "admin"));

        signIn("admin", "admin@localhost.com", false);

        assertThat(decideAndCaptureResponder()).isEqualTo(Responder.byteChef("", "admin"));

        when(userService.fetchUserByLogin("admin")).thenReturn(Optional.empty());

        assertThat(decideAndCaptureResponder()).isEqualTo(Responder.byteChef("", "admin"));
    }

    @Test
    public void testDecideWorkflowChatApprovalWithAnotherKindOfSignInNamesNobody() {
        signIn("admin", "admin@localhost.com", true);
        authenticate(new TestingAuthenticationToken("admin", "password", "ROLE_USER"));

        assertThat(decideAndCaptureResponder()).isNull();

        SecurityContextHolder.clearContext();

        assertThat(decideAndCaptureResponder()).isNull();
    }

    @Test
    public void testARefusedWorkflowChatApprovalLeavesTheChatFree() {
        AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);

        when(webhookBridgeAgent.decideApproval(any(AiHubChat.class), anyString(), anyBoolean(), anyMap(), any()))
            .thenThrow(new ConflictException("Expired", AiHubChatErrorType.WORKFLOW_APPROVAL_REFUSED));

        assertThatThrownBy(
            () -> aiHubChatFacade.decideWorkflowChatApproval(
                WORKSPACE_ID, aiHubChat.getId(), "token", true, Map.of()))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("Expired");

        assertThat(inFlightAiHubRunRegistry.isInFlight(aiHubChat.getThreadId())).isFalse();
    }

    @Test
    public void testDecideWorkflowChatApprovalIsAConflictWhileATurnRuns() {
        AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);

        inFlightAiHubRunRegistry.tryStart(aiHubChat.getThreadId(), "run-1");

        assertThatThrownBy(
            () -> aiHubChatFacade.decideWorkflowChatApproval(
                WORKSPACE_ID, aiHubChat.getId(), "token", true, Map.of()))
                    .isInstanceOf(ConflictException.class);

        verify(webhookBridgeAgent, never()).decideApproval(any(), any(), anyBoolean(), any(), any());
    }

    @Test
    public void testDecideWorkflowChatApprovalIsNotFoundInAnAssistantChat() {
        AiHubChat aiHubChat = saveChat(OWNER_USER_ID, WORKSPACE_ID, THREAD_ID);

        assertThatThrownBy(
            () -> aiHubChatFacade.decideWorkflowChatApproval(
                WORKSPACE_ID, aiHubChat.getId(), "token", true, Map.of()))
                    .isInstanceOf(NotFoundException.class);

        verify(webhookBridgeAgent, never()).decideApproval(any(), any(), anyBoolean(), any(), any());
    }

    private static void authenticate(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    private Responder decideAndCaptureResponder() {
        AiHubChat aiHubChat = aiHubChatService.createWorkflowChat(WORKSPACE_ID, OWNER_USER_ID, 0, "exec-1", null);

        reset(webhookBridgeAgent);

        when(webhookBridgeAgent.decideApproval(any(AiHubChat.class), anyString(), anyBoolean(), anyMap(), any()))
            .thenReturn(mock(LocalAgent.class));

        aiHubChatFacade.decideWorkflowChatApproval(WORKSPACE_ID, aiHubChat.getId(), "token", true, Map.of());

        ArgumentCaptor<Responder> responderCaptor = ArgumentCaptor.forClass(Responder.class);

        verify(webhookBridgeAgent).decideApproval(
            any(AiHubChat.class), eq("token"), eq(true), eq(Map.of()), responderCaptor.capture());

        return responderCaptor.getValue();
    }

    private void signIn(String login, String email, boolean activated) {
        User user = user(OWNER_USER_ID);

        user.setActivated(activated);
        user.setEmail(email);
        user.setLogin(login);

        when(userService.fetchUserByLogin(login)).thenReturn(Optional.of(user));

        authenticate(UsernamePasswordAuthenticationToken.authenticated(login, null, List.of()));
    }

    private AiHubChatFacade chatFacade(
        AiHubChatServiceImpl aiHubChatService, AiHubToolApprovalServiceImpl aiHubToolApprovalService,
        List<AiHubSpringAIAgent> agents) {

        AiHubChatArtifactServiceImpl aiHubChatArtifactService = new AiHubChatArtifactServiceImpl(
            aiHubChatArtifactRepository, aiHubChatService, mock(DataTableService.class), JsonMapper.builder()
                .build(),
            mock(ProjectWorkflowService.class));

        return new AiHubChatFacadeImpl(
            aiHubChatArtifactService, aiHubChatService,
            new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper()),
            aiHubChatTitleGenerator, inFlightAiHubRunRegistry, new AiHubAgents(agents), aiHubToolApprovalService,
            userService,
            projectDeploymentFacade, mock(PropertyService.class), webhookBridgeAgent);
    }

    private void startTurn(Mode mode, AgUiParameters agUiParameters) {
        aiHubChatFacade.startTurn(WORKSPACE_ID, mode, THREAD_ID, null, agUiParameters);
    }

    private List<String> activeUserTexts() {
        return aiHubSessionMemory.sessionService()
            .getEvents(THREAD_ID, EventFilter.active())
            .stream()
            .map(SessionEvent::getMessage)
            .filter(UserMessage.class::isInstance)
            .map(Message::getText)
            .toList();
    }

    private static void acceptTurn(AgentSubscriber agentSubscriber) {
        TurnAcceptedSubscriber turnAcceptedSubscriber = (TurnAcceptedSubscriber) agentSubscriber;

        turnAcceptedSubscriber.onTurnAccepted();
    }

    private static AssistantMessage toolCallMessage(String toolName) {
        return AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", toolName, "{}")))
            .build();
    }

    private void appendEvent(String threadId, String eventId, Message message, Instant timestamp) {
        aiHubSessionMemory.sessionService()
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

        verify(aiHubChatTitleGenerator).generateTitle(messagesCaptor.capture());

        return messagesCaptor.getValue();
    }

    private void createSession(String threadId) {
        aiHubSessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(threadId)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());
    }

    private AiHubToolApproval.Status getApprovalStatus(long approvalId) {
        AiHubToolApproval aiHubToolApproval = aiHubToolApprovalRepository.findById(approvalId)
            .orElseThrow();

        return aiHubToolApproval.getStatus();
    }

    private AiHubChat getChat(long chatId) {
        return aiHubChatRepository.findById(chatId)
            .orElseThrow();
    }

    private AiHubChat saveChat(long userId, long workspaceId, String threadId) {
        return aiHubChatRepository.save(buildChat(userId, workspaceId, threadId));
    }

    private AiHubChat saveWorkflowChat(long userId, long workspaceId, AiHubChatKind aiHubChatKind) {
        AiHubChat aiHubChat = buildChat(userId, workspaceId, THREAD_ID);

        aiHubChat.setKind(aiHubChatKind);

        return aiHubChatRepository.save(aiHubChat);
    }

    private AiHubToolApproval savePendingApproval(long chatId) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(chatId);
        aiHubToolApproval.setRequestedByUserId(OWNER_USER_ID);
        aiHubToolApproval.setToolName("deleteWorkflow");
        aiHubToolApproval.setArguments("{}");
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setMode("BUILD");
        aiHubToolApproval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    private static AgUiParameters agUiParameters(String runId) {
        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setState(new State());
        agUiParameters.setThreadId(THREAD_ID);
        agUiParameters.setRunId(runId);

        return agUiParameters;
    }

    private static AiHubChat buildChat(long userId, long workspaceId, String threadId) {
        AiHubChat aiHubChat = new AiHubChat(userId);

        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(CREATED_AT);
        aiHubChat.setUpdatedAt(CREATED_AT);
        aiHubChat.setWorkspaceId(workspaceId);

        return aiHubChat;
    }

    private static RunAgentParameters capturedParameters(LocalAgent agent) {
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

    private static class FailingCloseToolApprovalService extends AiHubToolApprovalServiceImpl {

        FailingCloseToolApprovalService(AiHubToolApprovalRepository aiHubToolApprovalRepository) {
            super(aiHubToolApprovalRepository);
        }

        @Override
        public List<AiHubToolApproval> closePending(long chatId) {
            throw new IllegalStateException("database down");
        }
    }
}
