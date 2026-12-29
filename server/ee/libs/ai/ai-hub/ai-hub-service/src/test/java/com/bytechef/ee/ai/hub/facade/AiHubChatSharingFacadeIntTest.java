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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.state.State;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.automation.configuration.event.WorkspaceUserRemovedEvent;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.security.ConnectedUserAccessDecider;
import com.bytechef.automation.configuration.security.EmbeddedResourceResolver;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.security.ResourceVisibilityProvider;
import com.bytechef.automation.configuration.security.WorkspaceOwnershipResolver;
import com.bytechef.automation.configuration.service.CurrentUserResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatPresenceRegistry;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.AiHubContinuationStarter;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.ActiveRun;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.dto.AiHubChatPresenceDTO;
import com.bytechef.ee.ai.hub.dto.AiHubChatPresenceState;
import com.bytechef.ee.ai.hub.dto.AiHubChatStatusDTO;
import com.bytechef.ee.ai.hub.dto.AiHubChatUserDTO;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade.Resolution;
import com.bytechef.ee.ai.hub.listener.AiHubChatGrantCleanupListener;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.security.AiHubChatOwnershipResolver;
import com.bytechef.ee.ai.hub.security.AiHubChatThreadOwnershipResolver;
import com.bytechef.ee.ai.hub.security.AiHubChatThreadVisibilityProvider;
import com.bytechef.ee.ai.hub.security.AiHubChatVisibilityPolicy;
import com.bytechef.ee.ai.hub.security.AiHubChatVisibilityProvider;
import com.bytechef.ee.ai.hub.security.AiHubToolApprovalOwnershipResolver;
import com.bytechef.ee.ai.hub.security.AiHubTurnSecurity;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.ee.automation.configuration.repository.EmbeddedUserRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.ResourceVisibilityResolverImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.platform.resource.grant.repository.ResourceGrantRepository;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantServiceImpl;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicy;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.expression.PlatformUserSecurity;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.compaction.CompactionPlan;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Limit;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = {
        AiHubIntTestConfiguration.class, AiHubChatSharingFacadeIntTest.SharingTestConfiguration.class
    },
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-sharing-testint.xml",
        "spring.liquibase.contexts=configuration,mono"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubChatSharingFacadeIntTest {

    private static final long ADMIN_USER_ID = 14L;
    private static final Set<Long> DEACTIVATED_USER_IDS = ConcurrentHashMap.newKeySet();
    private static final int ENVIRONMENT = 0;
    private static final long GUEST_USER_ID = 11L;
    private static final long MEMBER_USER_ID = 12L;
    private static final long OUTSIDER_USER_ID = 13L;
    private static final long OWNER_USER_ID = 10L;
    private static final String TOOL_ARGUMENTS = "{\"projectId\":1}";
    private static final String TOOL_NAME = "deleteProject";
    private static final Map<Long, String> USER_LOGINS = Map.of(
        ADMIN_USER_ID, "admin", GUEST_USER_ID, "guest", MEMBER_USER_ID, "member", OUTSIDER_USER_ID, "outsider",
        OWNER_USER_ID, "owner");
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubAgents aiHubAgents;

    @Autowired
    private AiHubChatAccessService aiHubChatAccessService;

    @Autowired
    private AiHubChatArtifactFacade aiHubChatArtifactFacade;

    @Autowired
    private AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @Autowired
    private AiHubChatFacade aiHubChatFacade;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubChatService aiHubChatService;

    @Autowired
    private AiHubChatSharingFacade aiHubChatSharingFacade;

    @Autowired
    private AiHubChatStatusFacade aiHubChatStatusFacade;

    @Autowired
    private AiHubSessionMemory aiHubSessionMemory;

    @Autowired
    private AiHubToolApprovalFacade aiHubToolApprovalFacade;

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ToolCallback gatedDelegate;

    @Autowired
    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    @Autowired
    private InterleavingSessionRepository interleavingSessionRepository;

    @Autowired
    private ResourceGrantRepository resourceGrantRepository;

    @Autowired
    private ResourceGrantService resourceGrantService;

    @Autowired
    private Set<Long> workspaceMemberIds;

    private AiHubChat aiHubChat;
    private AiHubSpringAIAgent askAgent;
    private String threadId;

    @BeforeEach
    public void beforeEach() {
        DEACTIVATED_USER_IDS.clear();
        workspaceMemberIds.clear();
        workspaceMemberIds.addAll(Set.of(GUEST_USER_ID, MEMBER_USER_ID, OWNER_USER_ID));

        threadId = "thread-" + UUID.randomUUID();

        askAgent = aiHubAgents.get(Mode.ASK);

        clearInvocations(askAgent, gatedDelegate);

        authenticate(OWNER_USER_ID);

        aiHubChat = aiHubChatFacade.createChat(WORKSPACE_ID, ENVIRONMENT, threadId);

        aiHubSessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(threadId)
                .userId(threadId)
                .build());
    }

    @AfterEach
    public void afterEach() {
        aiHubSessionMemory.sessionService()
            .delete(threadId);
        aiHubChatArtifactRepository.deleteAll();
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
        resourceGrantRepository.deleteAll();

        SecurityContextHolder.clearContext();
    }

    @Test
    public void testNewChatIsPrivate() {
        assertThat(aiHubChat.getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
        assertThat(aiHubChat.getParticipation()).isEqualTo(AiHubChatParticipation.VIEW);
    }

    @Test
    public void testStrangerInTheWorkspaceHasNoAccessToAPrivateChat() {
        InFlightRun inFlightRun = startOwnerRun();

        for (long userId : List.of(MEMBER_USER_ID, OUTSIDER_USER_ID)) {
            authenticate(userId);

            assertCannotRead();
            assertThat(aiHubChatStatusFacade.getChatStatuses(List.of(threadId))).isEmpty();
            assertThatThrownBy(() -> aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), "run-owner"))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> recordArtifact()).isInstanceOf(AccessDeniedException.class);
        }

        assertThat(inFlightRun.isTerminated()).isFalse();
        verify(askAgent, never()).runAgent(any(), any());
    }

    @Test
    public void testSendingAnswersTheSameForAPrivateAndAMissingChat() {
        authenticate(MEMBER_USER_ID);

        NotFoundException privateChatException = catchThrowableOfType(
            NotFoundException.class, () -> startTurn(threadId, "run-1"));
        NotFoundException missingChatException = catchThrowableOfType(
            NotFoundException.class, () -> startTurn("thread-missing", "run-1"));

        assertThat(privateChatException).hasMessage(missingChatException.getMessage());
        assertThat(privateChatException.getErrorKey()).isEqualTo(missingChatException.getErrorKey());
    }

    @Test
    public void testAttachingAnswersTheSameForAPrivateAndAMissingChat() {
        startOwnerRun();

        authenticate(MEMBER_USER_ID);

        AccessDeniedException privateChatException = catchThrowableOfType(
            AccessDeniedException.class, () -> aiHubChatFacade.attachTurn(threadId, "run-owner"));
        AccessDeniedException missingChatException = catchThrowableOfType(
            AccessDeniedException.class, () -> aiHubChatFacade.attachTurn("thread-missing", "run-owner"));

        assertThat(privateChatException).hasMessage(missingChatException.getMessage());
    }

    @Test
    public void testNamedViewerReadsButCannotSend() {
        grant(GUEST_USER_ID);
        appendUserMessage("message-1", "Hello", OWNER_USER_ID);

        InFlightRun inFlightRun = startOwnerRun();

        authenticate(GUEST_USER_ID);

        assertCanReadButNotSend();
        assertThat(inFlightRun.isTerminated()).isFalse();

        authenticate(MEMBER_USER_ID);

        assertCannotRead();
    }

    @Test
    public void testWorkspaceViewerReadsButCannotSend() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.VIEW);
        appendUserMessage("message-1", "Hello", OWNER_USER_ID);
        startOwnerRun();

        authenticate(MEMBER_USER_ID);

        assertCanReadButNotSend();

        authenticate(OUTSIDER_USER_ID);

        assertCannotRead();
    }

    @Test
    public void testParticipantsTurnRunsWithTheParticipantsUserId() {
        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.PARTICIPATE);
        grant(GUEST_USER_ID);

        authenticate(GUEST_USER_ID);

        startTurn(threadId, "run-guest");

        State state = capturedState();

        assertThat(state.get(AiHubStateKeys.AUTHENTICATED_USER_ID)).isEqualTo(GUEST_USER_ID);
        assertThat(state.get(AiHubStateKeys.CHAT_OWNER_USER_ID)).isEqualTo(OWNER_USER_ID);
        assertThat(inFlightAiHubRunRegistry.fetchActiveRun(threadId))
            .contains(new ActiveRun("run-guest", GUEST_USER_ID));
        assertThat(getChat().getLastPreview()).isEqualTo("Hello from run-guest");

        AiHubChatStatusDTO aiHubChatStatusDTO = aiHubChatStatusFacade.getChatStatuses(List.of(threadId))
            .getFirst();

        assertThat(aiHubChatStatusDTO.activeRunId()).isEqualTo("run-guest");
        assertThat(aiHubChatStatusDTO.activeRunUserId()).isEqualTo(GUEST_USER_ID);
        assertThat(aiHubChatStatusDTO.activeRunUserName()).isNotBlank();
        assertThat(aiHubChatStatusDTO.presence()).isEmpty();
    }

    @Test
    public void testWorkspaceMemberParticipatesInAWorkspaceChat() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        authenticate(MEMBER_USER_ID);

        startTurn(threadId, "run-workspace-member");

        assertThat(capturedState().get(AiHubStateKeys.AUTHENTICATED_USER_ID)).isEqualTo(MEMBER_USER_ID);
        assertThat(aiHubChatSharingFacade.getParticipantChatIds(List.of(getChat()))).containsExactly(chatId());
    }

    @Test
    public void testParticipationAloneDoesNotOpenAPrivateChat() {
        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.PARTICIPATE);

        authenticate(MEMBER_USER_ID);

        assertThatThrownBy(() -> startTurn(threadId, "run-1")).isInstanceOf(NotFoundException.class);
        assertCannotRead();
    }

    @Test
    public void testAdminReadsAndStopsButCannotSendOrShare() {
        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.PARTICIPATE);

        InFlightRun inFlightRun = startOwnerRun();

        authenticate(ADMIN_USER_ID);

        assertThat(aiHubChatFacade.getChatMessages(WORKSPACE_ID, chatId())).isEmpty();
        assertThatThrownBy(() -> startTurn(threadId, "run-admin")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> recordArtifact()).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatSharingFacade.grantChatAccess(WORKSPACE_ID, chatId(), ADMIN_USER_ID))
            .isInstanceOf(AccessDeniedException.class);
        assertCannotShare();

        assertThat(aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), null)).isTrue();
        assertThat(inFlightRun.isTerminated()).isTrue();
    }

    @Test
    public void testOnlyTheOwnerShares() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);
        grant(GUEST_USER_ID);

        for (long userId : List.of(GUEST_USER_ID, MEMBER_USER_ID, OUTSIDER_USER_ID)) {
            authenticate(userId);

            assertCannotShare();
        }

        authenticate(OWNER_USER_ID);

        assertThat(aiHubChatSharingFacade.getChatGrants(WORKSPACE_ID, chatId()))
            .containsExactly(new AiHubChatUserDTO(GUEST_USER_ID, "guest"));
    }

    @Test
    public void testOnlyOtherWorkspaceMembersCanBeGivenAccess() {
        for (long userId : List.of(OWNER_USER_ID, OUTSIDER_USER_ID)) {
            assertThatThrownBy(() -> aiHubChatSharingFacade.grantChatAccess(WORKSPACE_ID, chatId(), userId))
                .isInstanceOf(ConfigurationException.class);
        }

        assertThat(resourceGrantRepository.findAll()).isEmpty();
    }

    @Test
    public void testOrganizationVisibilityIsRefused() {
        assertThatThrownBy(() -> share(ResourceVisibility.ORGANIZATION, AiHubChatParticipation.VIEW))
            .isInstanceOf(ConfigurationException.class);

        assertThat(getChat().getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
    }

    @Test
    public void testWorkflowChatCannotBeShared() {
        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);

        aiHubChat = aiHubChatRepository.save(aiHubChat);

        assertThatThrownBy(() -> share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE))
            .isInstanceOf(ConfigurationException.class);
        assertThatThrownBy(() -> grant(GUEST_USER_ID)).isInstanceOf(ConfigurationException.class);

        aiHubChat.setVisibility(ResourceVisibility.WORKSPACE);
        aiHubChat.setParticipation(AiHubChatParticipation.PARTICIPATE);

        aiHubChat = aiHubChatRepository.save(aiHubChat);

        authenticate(MEMBER_USER_ID);

        assertThatThrownBy(() -> startTurn(threadId, "run-1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testRevokedAndRemovedUsersLoseAccess() {
        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.PARTICIPATE);
        grant(GUEST_USER_ID);
        grant(MEMBER_USER_ID);

        aiHubChatSharingFacade.revokeChatAccess(WORKSPACE_ID, chatId(), GUEST_USER_ID);

        authenticate(GUEST_USER_ID);

        assertCannotRead();
        assertThatThrownBy(() -> startTurn(threadId, "run-1")).isInstanceOf(NotFoundException.class);

        authenticate(MEMBER_USER_ID);

        assertThat(aiHubChatFacade.getChatMessages(WORKSPACE_ID, chatId())).isEmpty();

        workspaceMemberIds.remove(MEMBER_USER_ID);

        assertCannotRead();
        assertThatThrownBy(() -> startTurn(threadId, "run-1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testGoingBackToPrivateRemovesTheGrants() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.VIEW);
        grant(GUEST_USER_ID);
        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.VIEW);

        assertThat(resourceGrantRepository.findAll()).isEmpty();
    }

    @Test
    public void testSharedChatsListsOnlyChatsOfOthersTheUserCanOpen() {
        assertThat(aiHubChatSharingFacade.getSharedChats(WORKSPACE_ID, ENVIRONMENT)).isEmpty();

        grant(GUEST_USER_ID);

        assertThat(sharedChatIds(GUEST_USER_ID)).containsExactly(chatId());
        assertThat(sharedChatIds(MEMBER_USER_ID)).isEmpty();

        authenticate(OWNER_USER_ID);
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.VIEW);

        assertThat(sharedChatIds(GUEST_USER_ID)).containsExactly(chatId());
        assertThat(sharedChatIds(MEMBER_USER_ID)).containsExactly(chatId());
        assertThat(sharedChatIds(OWNER_USER_ID)).isEmpty();

        authenticate(MEMBER_USER_ID);

        assertThat(aiHubChatSharingFacade.getSharedChats(WORKSPACE_ID, ENVIRONMENT + 1)).isEmpty();

        authenticate(OUTSIDER_USER_ID);

        assertThatThrownBy(() -> aiHubChatSharingFacade.getSharedChats(WORKSPACE_ID, ENVIRONMENT))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testParticipantStopsOnlyTheirOwnRun() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        InFlightRun ownerRun = startOwnerRun();

        authenticate(MEMBER_USER_ID);

        for (String runId : Arrays.asList("run-owner", "run-other", null)) {
            assertThatThrownBy(() -> aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), runId))
                .isInstanceOf(AccessDeniedException.class);
        }

        assertThat(ownerRun.isTerminated()).isFalse();

        ownerRun.complete();

        assertThat(aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), "run-later")).isFalse();
        assertThat(inFlightAiHubRunRegistry.tryStart(threadId, "run-member-own", MEMBER_USER_ID))
            .hasValueSatisfying(inFlightRun -> assertThat(inFlightRun.isTerminated()).isFalse());

        assertThatThrownBy(() -> aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), null))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), "run-member-own")).isTrue();
    }

    @Test
    public void testParticipantStopsATurnThatHasNotStartedYet() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        authenticate(MEMBER_USER_ID);

        assertThat(aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), "run-early")).isFalse();
        assertThat(inFlightAiHubRunRegistry.tryStart(threadId, "run-early", MEMBER_USER_ID))
            .hasValueSatisfying(inFlightRun -> assertThat(inFlightRun.isTerminated()).isTrue());
    }

    @Test
    public void testViewerCannotStopATurnThatHasNotStartedYet() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.VIEW);

        authenticate(MEMBER_USER_ID);

        assertThat(aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), "run-viewer-early")).isFalse();
        assertThat(inFlightAiHubRunRegistry.tryStart(threadId, "run-viewer-early", OWNER_USER_ID))
            .hasValueSatisfying(inFlightRun -> assertThat(inFlightRun.isTerminated()).isFalse());
    }

    @Test
    public void testArtifactsOfATurnAreRecordedOnlyForParticipants() {
        AiHubChatArtifactService aiHubChatArtifactService = new AiHubChatArtifactServiceImpl(
            aiHubChatAccessService, aiHubChatArtifactRepository, aiHubChatService, mock(DataTableService.class),
            new JsonMapper(), mock(ProjectWorkflowService.class));

        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.PARTICIPATE);
        grant(GUEST_USER_ID);

        recordTurnArtifacts(aiHubChatArtifactService, GUEST_USER_ID, "guest");
        recordTurnArtifacts(aiHubChatArtifactService, MEMBER_USER_ID, "member");

        aiHubChatSharingFacade.revokeChatAccess(WORKSPACE_ID, chatId(), GUEST_USER_ID);

        recordTurnArtifacts(aiHubChatArtifactService, GUEST_USER_ID, "revoked");

        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.VIEW);

        recordTurnArtifacts(aiHubChatArtifactService, MEMBER_USER_ID, "viewer");

        List<AiHubChatArtifact> aiHubChatArtifacts = aiHubChatArtifactRepository.findByChatIdOrderByCreatedAtDesc(
            chatId(), Limit.of(100));

        assertThat(aiHubChatArtifacts).extracting(AiHubChatArtifact::getArtifactId)
            .containsExactlyInAnyOrder("guest-file", "guest-workflow", "guest-reference");
    }

    @Test
    public void testOwnerStopsAParticipantsRun() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        inFlightAiHubRunRegistry.tryStart(threadId, "run-member", MEMBER_USER_ID);

        assertThat(aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), "run-member")).isTrue();
    }

    @Test
    public void testParticipantTruncatesOnlyTheirOwnMessages() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);
        appendUserMessage("message-1", "From the owner", null);
        appendUserMessage("message-2", "From the member", MEMBER_USER_ID);

        authenticate(MEMBER_USER_ID);

        for (boolean keepMessage : List.of(true, false)) {
            assertThatThrownBy(
                () -> aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, chatId(), "message-1", keepMessage))
                    .isInstanceOf(AccessDeniedException.class);
        }

        appendUserMessage("message-3", "From the guest", GUEST_USER_ID);

        assertThatThrownBy(() -> aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, chatId(), "message-2", true))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(activeTexts()).containsExactly("From the owner", "From the member", "From the guest");

        authenticate(GUEST_USER_ID);

        assertThat(aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, chatId(), "message-3", false)).hasValue(1);

        authenticate(MEMBER_USER_ID);

        assertThat(aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, chatId(), "message-2", false)).hasValue(1);
        assertThat(activeTexts()).containsExactly("From the owner");
    }

    @Test
    public void testParticipantCannotTruncateAnApprovalNoticeOfAnotherUser() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);
        appendUserMessage("message-1", "From the member", MEMBER_USER_ID);
        aiHubChatService.appendToolApprovalNotice(pendingApproval(OWNER_USER_ID));

        authenticate(MEMBER_USER_ID);

        assertThatThrownBy(() -> aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, chatId(), "message-1", false))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testMessageArrivingDuringATruncateIsKept() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);
        appendUserMessage("message-1", "From the member", MEMBER_USER_ID);

        interleavingSessionRepository.runAfterNextRead(
            () -> appendUserMessage("message-2", "From the owner", OWNER_USER_ID));

        authenticate(MEMBER_USER_ID);

        assertThatThrownBy(() -> aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, chatId(), "message-1", false))
            .isInstanceOf(ConflictException.class);
        assertThat(activeTexts()).containsExactly("From the member", "From the owner");
    }

    @Test
    public void testViewerCannotTruncateTheirEarlierMessages() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.VIEW);
        appendUserMessage("message-1", "From the member", MEMBER_USER_ID);

        authenticate(MEMBER_USER_ID);

        assertThatThrownBy(() -> aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, chatId(), "message-1", false))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testMessagesCarryTheirAuthors() {
        appendUserMessage("message-1", "Before sharing", null);
        appendUserMessage("message-2", "From the guest", GUEST_USER_ID);
        aiHubChatService.appendToolApprovalNotice(pendingApproval(GUEST_USER_ID));

        List<AiHubChatMessage> aiHubChatMessages = aiHubChatFacade.getChatMessages(WORKSPACE_ID, chatId());

        assertThat(aiHubChatMessages).extracting(AiHubChatMessage::authorUserId)
            .containsExactly(OWNER_USER_ID, GUEST_USER_ID, null);
        assertThat(aiHubChatMessages).extracting(AiHubChatMessage::systemMessage)
            .containsExactly(false, false, true);
    }

    @Test
    public void testOwnerApprovesAParticipantsCallAndItRunsAsTheParticipant() {
        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.PARTICIPATE);
        grant(GUEST_USER_ID);

        AiHubToolApproval aiHubToolApproval = pendingApproval(GUEST_USER_ID);
        AtomicReference<String> callingLogin = new AtomicReference<>();

        when(gatedDelegate.call(anyString(), any())).thenAnswer(invocation -> {
            callingLogin.set(SecurityUtils.getCurrentUserLogin());

            return "done";
        });

        authenticate(GUEST_USER_ID);

        assertThat(aiHubToolApprovalFacade.list(WORKSPACE_ID, chatId())).hasSize(1);
        assertThatThrownBy(
            () -> aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null))
                .isInstanceOf(AccessDeniedException.class);

        authenticate(OWNER_USER_ID);

        Resolution resolution = aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.APPROVED);
        assertThat(callingLogin.get()).isEqualTo("guest");

        State state = capturedState();

        assertThat(state.get(AiHubStateKeys.AUTHENTICATED_USER_ID)).isEqualTo(GUEST_USER_ID);
        assertThat(state.get(AiHubStateKeys.SYSTEM_MESSAGE)).isEqualTo(true);
    }

    @Test
    public void testApprovedCallOfARevokedParticipantFails() {
        share(ResourceVisibility.PRIVATE, AiHubChatParticipation.PARTICIPATE);
        grant(GUEST_USER_ID);

        AiHubToolApproval aiHubToolApproval = pendingApproval(GUEST_USER_ID);

        aiHubChatSharingFacade.revokeChatAccess(WORKSPACE_ID, chatId(), GUEST_USER_ID);

        assertApprovedCallFails(aiHubToolApproval);
    }

    @Test
    public void testApprovedCallOfARemovedMemberFails() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        AiHubToolApproval aiHubToolApproval = pendingApproval(MEMBER_USER_ID);

        workspaceMemberIds.remove(MEMBER_USER_ID);

        assertApprovedCallFails(aiHubToolApproval);
    }

    @Test
    public void testApprovedCallOfADeactivatedUserFails() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        AiHubToolApproval aiHubToolApproval = pendingApproval(MEMBER_USER_ID);

        DEACTIVATED_USER_IDS.add(MEMBER_USER_ID);

        assertApprovedCallFails(aiHubToolApproval);
    }

    @Test
    public void testDeletingAChatRemovesItsGrants() {
        grant(GUEST_USER_ID);

        aiHubChatFacade.deleteChat(WORKSPACE_ID, chatId());

        assertThat(resourceGrantRepository.findAll()).isEmpty();
    }

    @Test
    public void testLeavingTheWorkspaceRemovesTheUsersGrantsAndUnsharesTheirChats() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);
        grant(GUEST_USER_ID);
        grant(MEMBER_USER_ID);

        applicationEventPublisher.publishEvent(new WorkspaceUserRemovedEvent(8L, GUEST_USER_ID, "guest"));

        assertThat(resourceGrantService.getGrantedUserIds("AiHubChat", chatId()))
            .containsExactlyInAnyOrder(GUEST_USER_ID, MEMBER_USER_ID);

        applicationEventPublisher.publishEvent(new WorkspaceUserRemovedEvent(WORKSPACE_ID, GUEST_USER_ID, "guest"));

        assertThat(resourceGrantService.getGrantedUserIds("AiHubChat", chatId())).containsExactly(MEMBER_USER_ID);
        assertThat(getChat().getVisibility()).isEqualTo(ResourceVisibility.WORKSPACE);

        applicationEventPublisher.publishEvent(new WorkspaceUserRemovedEvent(WORKSPACE_ID, OWNER_USER_ID, "owner"));

        assertThat(resourceGrantRepository.findAll()).isEmpty();
        assertThat(getChat().getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
        assertThat(getChat().getParticipation()).isEqualTo(AiHubChatParticipation.VIEW);
    }

    @Test
    public void testStatusReportsTheEventVersionAndAPendingApproval() {
        AiHubChatStatusDTO emptyStatus = aiHubChatStatusFacade.getChatStatuses(List.of(threadId, "thread-missing"))
            .getFirst();

        assertThat(emptyStatus).isEqualTo(new AiHubChatStatusDTO(threadId, 0, null, null, null, false, List.of()));

        pendingApproval(OWNER_USER_ID);

        AiHubChatStatusDTO aiHubChatStatusDTO = aiHubChatStatusFacade.getChatStatuses(List.of(threadId))
            .getFirst();

        assertThat(aiHubChatStatusDTO.pendingApproval()).isTrue();
        assertThat(aiHubChatStatusDTO.eventVersion()).isPositive();
    }

    @Test
    public void testStatusListsTheOtherPeopleInTheChat() {
        share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE);

        assertThat(aiHubChatStatusFacade.updatePresence(threadId, "tab-1", AiHubChatPresenceState.VIEWING)).isTrue();

        authenticate(MEMBER_USER_ID);

        assertThat(aiHubChatStatusFacade.updatePresence(threadId, "tab-1", AiHubChatPresenceState.TYPING)).isTrue();
        assertThat(getPresentUserIds()).containsExactly(OWNER_USER_ID);

        authenticate(OWNER_USER_ID);

        assertThat(aiHubChatStatusFacade.getChatStatuses(List.of(threadId))
            .getFirst()
            .presence()).singleElement()
                .satisfies(aiHubChatPresenceDTO -> {
                    assertThat(aiHubChatPresenceDTO.userId()).isEqualTo(MEMBER_USER_ID);
                    assertThat(aiHubChatPresenceDTO.displayName()).isNotBlank();
                    assertThat(aiHubChatPresenceDTO.typing()).isTrue();
                });

        authenticate(MEMBER_USER_ID);

        aiHubChatStatusFacade.updatePresence(threadId, "tab-1", AiHubChatPresenceState.LEFT);

        authenticate(OWNER_USER_ID);

        assertThat(getPresentUserIds()).isEmpty();
    }

    @Test
    public void testPresenceIsNotRecordedForAChatThePersonCannotOpen() {
        authenticate(MEMBER_USER_ID);

        assertThat(aiHubChatStatusFacade.updatePresence(threadId, "tab-1", AiHubChatPresenceState.VIEWING)).isFalse();
        assertThat(aiHubChatStatusFacade.updatePresence("thread-missing", "tab-1", AiHubChatPresenceState.VIEWING))
            .isFalse();

        authenticate(OWNER_USER_ID);

        assertThat(getPresentUserIds()).isEmpty();
    }

    private void appendUserMessage(String messageId, String text, @Nullable Long authorUserId) {
        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(messageId)
                .sessionId(threadId)
                .message(new UserMessage(text))
                .metadata(
                    authorUserId == null
                        ? Map.of() : Map.of(AiHubSessionMemory.AUTHOR_USER_ID_METADATA_KEY, authorUserId))
                .build());
    }

    private List<String> activeTexts() {
        return aiHubSessionMemory.sessionService()
            .getEvents(threadId, EventFilter.active())
            .stream()
            .map(event -> event.getMessage()
                .getText())
            .toList();
    }

    private void assertApprovedCallFails(AiHubToolApproval aiHubToolApproval) {
        Resolution resolution = aiHubToolApprovalFacade.resolve(WORKSPACE_ID, aiHubToolApproval.getId(), true, null);

        assertThat(resolution.approval()
            .getStatus()).isEqualTo(AiHubToolApproval.Status.FAILED);
        assertThat(resolution.runId()).isNull();

        verify(gatedDelegate, never()).call(anyString(), any());
        verify(askAgent, never()).runAgent(any(), any());

        assertThat(activeTexts().getLast()).contains(TOOL_NAME);
    }

    private void assertCanReadButNotSend() {
        assertThat(aiHubChatFacade.getChatMessages(WORKSPACE_ID, chatId())).hasSize(1);
        assertThat(aiHubChatFacade.getChatArtifacts(WORKSPACE_ID, chatId())).isEmpty();
        assertThat(aiHubToolApprovalFacade.list(WORKSPACE_ID, chatId())).isEmpty();
        assertThat(aiHubChatFacade.fetchActiveRunId(WORKSPACE_ID, chatId())).contains("run-owner");
        assertThat(aiHubChatFacade.attachTurn(threadId, "run-owner")).isNotNull();
        assertThat(aiHubChatStatusFacade.getChatStatuses(List.of(threadId))).hasSize(1);
        assertThat(aiHubChatSharingFacade.getParticipantChatIds(List.of(getChat()))).isEmpty();

        assertThatThrownBy(() -> startTurn(threadId, "run-viewer")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> recordArtifact()).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatFacade.cancelRun(WORKSPACE_ID, chatId(), "run-owner"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatFacade.deleteChat(WORKSPACE_ID, chatId()))
            .isInstanceOf(AccessDeniedException.class);
        assertCannotShare();

        verify(askAgent, never()).runAgent(any(), any());
    }

    private List<Long> getPresentUserIds() {
        return aiHubChatStatusFacade.getChatStatuses(List.of(threadId))
            .getFirst()
            .presence()
            .stream()
            .map(AiHubChatPresenceDTO::userId)
            .toList();
    }

    private void assertCannotRead() {
        assertThatThrownBy(() -> aiHubChatFacade.getChatMessages(WORKSPACE_ID, chatId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatFacade.getChatArtifacts(WORKSPACE_ID, chatId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubToolApprovalFacade.list(WORKSPACE_ID, chatId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatFacade.fetchActiveRunId(WORKSPACE_ID, chatId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatFacade.attachTurn(threadId, "run-owner"))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(aiHubChatStatusFacade.getChatStatuses(List.of(threadId))).isEmpty();
    }

    private void assertCannotShare() {
        assertThatThrownBy(() -> aiHubChatSharingFacade.getChatGrants(WORKSPACE_ID, chatId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatSharingFacade.grantChatAccess(WORKSPACE_ID, chatId(), MEMBER_USER_ID))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiHubChatSharingFacade.revokeChatAccess(WORKSPACE_ID, chatId(), GUEST_USER_ID))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> share(ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE))
            .isInstanceOf(AccessDeniedException.class);
    }

    private static void authenticate(long userId) {
        List<GrantedAuthority> authorities = userId == ADMIN_USER_ID
            ? List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN)) : List.of();

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(USER_LOGINS.get(userId), "password", authorities));

        SecurityContextHolder.setContext(securityContext);
    }

    private State capturedState() {
        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(askAgent, timeout(5000)).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        RunAgentParameters runAgentParameters = parametersCaptor.getValue();

        return runAgentParameters.getState();
    }

    private long chatId() {
        return aiHubChat.getId();
    }

    private AiHubChat getChat() {
        return aiHubChatRepository.findById(chatId())
            .orElseThrow();
    }

    private void grant(long userId) {
        aiHubChatSharingFacade.grantChatAccess(WORKSPACE_ID, chatId(), userId);
    }

    private AiHubToolApproval pendingApproval(long requestedByUserId) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setArguments(TOOL_ARGUMENTS);
        aiHubToolApproval.setChatId(chatId());
        aiHubToolApproval.setExpiresAt(Instant.now()
            .plusSeconds(3600));
        aiHubToolApproval.setMode(Mode.ASK.name());
        aiHubToolApproval.setRequestedByUserId(requestedByUserId);
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setToolName(TOOL_NAME);

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new ToolCall("call-1", "function", TOOL_NAME, TOOL_ARGUMENTS)))
            .build();

        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .sessionId(threadId)
                .message(assistantMessage)
                .build());

        return aiHubToolApprovalRepository.save(aiHubToolApproval);
    }

    private void recordArtifact() {
        aiHubChatArtifactFacade.recordReferencedArtifact(
            WORKSPACE_ID, chatId(), AiHubChatArtifactType.WORKFLOW, "wf-1", "Workflow", null);
    }

    private void recordTurnArtifacts(
        AiHubChatArtifactService aiHubChatArtifactService, long userId, String artifactIdPrefix) {

        aiHubChatArtifactService.record(
            threadId, userId, AiHubChatArtifactType.BINARY_FILE, AiHubChatArtifactAction.CREATED,
            artifactIdPrefix + "-file", "File", null);
        aiHubChatArtifactService.recordWorkflowArtifact(
            threadId, userId, AiHubChatArtifactAction.CREATED, artifactIdPrefix + "-workflow", 1L, null, "Workflow");
        aiHubChatArtifactService.recordThreadReference(
            threadId, userId, AiHubChatArtifactType.WORKFLOW, artifactIdPrefix + "-reference", "Reference");
    }

    private void share(ResourceVisibility visibility, AiHubChatParticipation participation) {
        aiHubChatSharingFacade.setChatVisibility(WORKSPACE_ID, chatId(), visibility, participation);
    }

    private List<Long> sharedChatIds(long userId) {
        authenticate(userId);

        return aiHubChatSharingFacade.getSharedChats(WORKSPACE_ID, ENVIRONMENT)
            .stream()
            .map(AiHubChat::getId)
            .toList();
    }

    private InFlightRun startOwnerRun() {
        return inFlightAiHubRunRegistry.tryStart(threadId, "run-owner", OWNER_USER_ID)
            .orElseThrow();
    }

    private void startTurn(String threadId, String runId) {
        com.agui.core.message.UserMessage userMessage = new com.agui.core.message.UserMessage();

        userMessage.setContent("Hello from " + runId);
        userMessage.setId(UUID.randomUUID()
            .toString());

        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setMessages(List.of(userMessage));
        agUiParameters.setRunId(runId);
        agUiParameters.setState(new State());
        agUiParameters.setThreadId(threadId);

        aiHubChatFacade.startTurn(WORKSPACE_ID, Mode.ASK, threadId, null, agUiParameters);
    }

    @Configuration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import({
        AiHubChatAccessServiceImpl.class, AiHubChatArtifactFacadeImpl.class, AiHubChatFacadeImpl.class,
        AiHubChatGrantCleanupListener.class, AiHubChatOwnershipResolver.class, AiHubChatServiceImpl.class,
        AiHubChatSharingFacadeImpl.class, AiHubChatStatusFacadeImpl.class, AiHubChatThreadOwnershipResolver.class,
        AiHubChatThreadVisibilityProvider.class, AiHubChatVisibilityPolicy.class, AiHubChatVisibilityProvider.class,
        AiHubContinuationStarter.class, AiHubToolApprovalFacadeImpl.class, AiHubToolApprovalOwnershipResolver.class,
        AiHubToolApprovalServiceImpl.class, AiHubTurnSecurity.class, PlatformUserSecurity.class,
        ResourceGrantServiceImpl.class, ResourceVisibilityResolverImpl.class, SecurityContextRehydrator.class,
        WorkspaceOwnershipResolver.class
    })
    static class SharingTestConfiguration {

        @Bean
        AiHubAgents aiHubAgents(ToolCallback gatedDelegate) {
            return new AiHubAgents(List.of(agent(Mode.ASK, gatedDelegate), agent(Mode.BUILD, gatedDelegate)));
        }

        @Bean
        AiHubChatArtifactService aiHubChatArtifactService() {
            return mock(AiHubChatArtifactService.class);
        }

        @Bean
        AiHubChatStreamer aiHubChatStreamer(InFlightAiHubRunRegistry inFlightAiHubRunRegistry) {
            return new AiHubChatStreamer(inFlightAiHubRunRegistry, new JsonMapper());
        }

        @Bean
        AiHubChatTitleGenerator aiHubChatTitleGenerator() {
            return mock(AiHubChatTitleGenerator.class);
        }

        @Bean
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy() {
            return new AiHubDisabledToolPolicy(mock(AiHubDisabledToolService.class));
        }

        @Bean
        AiHubSessionMemory aiHubSessionMemory(InterleavingSessionRepository interleavingSessionRepository) {
            return new AiHubSessionMemory(interleavingSessionRepository, null);
        }

        @Bean
        AuthorityService authorityService() {
            return mock(AuthorityService.class);
        }

        @Bean
        CurrentUserResolver currentUserResolver() {
            CurrentUserResolver currentUserResolver = mock(CurrentUserResolver.class);

            when(currentUserResolver.fetchCurrentUserId()).thenAnswer(invocation -> OptionalLong.of(currentUserId()));

            return currentUserResolver;
        }

        @Bean
        ToolCallback gatedDelegate() {
            ToolDefinition toolDefinition = mock(ToolDefinition.class);

            when(toolDefinition.name()).thenReturn(TOOL_NAME);

            ToolCallback toolCallback = mock(ToolCallback.class);

            when(toolCallback.getToolDefinition()).thenReturn(toolDefinition);

            return toolCallback;
        }

        @Bean
        AiHubChatPresenceRegistry aiHubChatPresenceRegistry() {
            return new AiHubChatPresenceRegistry(new ConcurrentMapCacheManager());
        }

        @Bean
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry() {
            return new InFlightAiHubRunRegistry();
        }

        @Bean
        InterleavingSessionRepository interleavingSessionRepository() {
            return new InterleavingSessionRepository();
        }

        @Bean
        PermissionService permissionService(
            CurrentUserResolver currentUserResolver, List<ResourceOwnershipResolver> resourceOwnershipResolvers,
            List<ResourceVisibilityProvider> resourceVisibilityProviders,
            ResourceVisibilityResolver resourceVisibilityResolver, Set<Long> workspaceMemberIds) {

            WorkspaceScopeCache workspaceScopeCache = mock(WorkspaceScopeCache.class);

            when(workspaceScopeCache.getWorkspaceScopes(anyLong(), anyLong())).thenAnswer(
                invocation -> isMember(workspaceMemberIds, invocation.getArgument(0), invocation.getArgument(1))
                    ? Set.of("AI_HUB_BUILD", "AI_HUB_VIEW", "WORKFLOW_VIEW") : Set.of());

            WorkspaceUserRepository workspaceUserRepository = mock(WorkspaceUserRepository.class);

            when(workspaceUserRepository.existsByUserIdAndWorkspaceId(anyLong(), anyLong())).thenAnswer(
                invocation -> isMember(workspaceMemberIds, invocation.getArgument(0), invocation.getArgument(1)));

            return new PermissionServiceImpl(
                currentUserResolver, mock(PermissionScopeRegistry.class), mock(ProjectService.class),
                workspaceScopeCache, workspaceUserRepository, resourceOwnershipResolvers,
                resourceVisibilityProviders, resourceVisibilityResolver, List.of(),
                new StaticListableBeanFactory().getBeanProvider(ConnectedUserAccessDecider.class),
                mock(EmbeddedScopeCacheService.class), mock(EmbeddedUserRepository.class),
                new StaticListableBeanFactory().getBeanProvider(EmbeddedResourceResolver.class),
                new StaticListableBeanFactory().getBeanProvider(ConnectionService.class));
        }

        @Bean
        ProjectDeploymentFacade projectDeploymentFacade() {
            return mock(ProjectDeploymentFacade.class);
        }

        @Bean
        PropertyService propertyService() {
            return mock(PropertyService.class);
        }

        @Bean
        ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry(
            List<ResourceVisibilityPolicy> resourceVisibilityPolicies) {

            return new ResourceVisibilityPolicyRegistry(resourceVisibilityPolicies);
        }

        @Bean
        UserService userService() {
            UserService userService = mock(UserService.class);

            when(userService.fetchUser(anyLong())).thenAnswer(invocation -> fetchUser(invocation.getArgument(0)));
            when(userService.getCurrentUser()).thenAnswer(invocation -> fetchUser(currentUserId()).orElseThrow());

            return userService;
        }

        @Bean
        WebhookBridgeAgent webhookBridgeAgent() {
            return mock(WebhookBridgeAgent.class);
        }

        @Bean
        WebhookResumeRegistry webhookResumeRegistry() {
            return mock(WebhookResumeRegistry.class);
        }

        @Bean
        Set<Long> workspaceMemberIds() {
            return new HashSet<>();
        }

        @Bean
        WorkspaceUserService workspaceUserService(Set<Long> workspaceMemberIds) {
            WorkspaceUserService workspaceUserService = mock(WorkspaceUserService.class);

            when(workspaceUserService.isWorkspaceMember(anyLong(), anyLong())).thenAnswer(
                invocation -> isMember(workspaceMemberIds, invocation.getArgument(0), invocation.getArgument(1)));

            return workspaceUserService;
        }

        private static AiHubSpringAIAgent agent(Mode mode, ToolCallback gatedDelegate) {
            AiHubSpringAIAgent aiHubSpringAIAgent = mock(AiHubSpringAIAgent.class);

            when(aiHubSpringAIAgent.getMode()).thenReturn(mode);
            when(aiHubSpringAIAgent.getUnwrappedToolCallbacks()).thenReturn(List.of(gatedDelegate));

            return aiHubSpringAIAgent;
        }

        private static long currentUserId() {
            String login = SecurityUtils.getCurrentUserLogin();

            for (Entry<Long, String> entry : USER_LOGINS.entrySet()) {
                if (Objects.equals(entry.getValue(), login)) {
                    return entry.getKey();
                }
            }

            throw new IllegalStateException("Unknown login " + login);
        }

        private static Optional<User> fetchUser(long userId) {
            String login = USER_LOGINS.get(userId);

            if (login == null) {
                return Optional.empty();
            }

            User user = new User();

            user.setActivated(!DEACTIVATED_USER_IDS.contains(userId));
            user.setAuthorityIds(List.of());
            user.setId(userId);
            user.setLogin(login);

            return Optional.of(user);
        }

        private static boolean isMember(Set<Long> workspaceMemberIds, long userId, long workspaceId) {
            return workspaceId == WORKSPACE_ID && workspaceMemberIds.contains(userId);
        }
    }

    static class InterleavingSessionRepository implements SessionRepository {

        private final AtomicReference<Runnable> afterNextRead = new AtomicReference<>();
        private final SessionRepository delegate = InMemorySessionRepository.builder()
            .build();

        @Override
        public void appendEvent(SessionEvent sessionEvent) {
            delegate.appendEvent(sessionEvent);
        }

        @Override
        public boolean applyCompaction(String sessionId, CompactionPlan compactionPlan, long expectedVersion) {
            return delegate.applyCompaction(sessionId, compactionPlan, expectedVersion);
        }

        @Override
        public void delete(String sessionId) {
            delegate.delete(sessionId);
        }

        @Override
        public int deleteExpiredSessions(Instant before) {
            return delegate.deleteExpiredSessions(before);
        }

        @Override
        public @Nullable Session findById(String sessionId) {
            return delegate.findById(sessionId);
        }

        @Override
        public List<Session> findByUserId(String userId) {
            return delegate.findByUserId(userId);
        }

        @Override
        public List<SessionEvent> findEvents(String sessionId, EventFilter eventFilter) {
            List<SessionEvent> sessionEvents = List.copyOf(delegate.findEvents(sessionId, eventFilter));

            Runnable runnable = afterNextRead.getAndSet(null);

            if (runnable != null) {
                runnable.run();
            }

            return sessionEvents;
        }

        @Override
        public long getEventVersion(String sessionId) {
            return delegate.getEventVersion(sessionId);
        }

        @Override
        public Session save(Session session) {
            return delegate.save(session);
        }

        @Override
        public boolean saveIfAbsent(Session session) {
            return delegate.saveIfAbsent(session);
        }

        void runAfterNextRead(Runnable runnable) {
            afterNextRead.set(runnable);
        }
    }
}
