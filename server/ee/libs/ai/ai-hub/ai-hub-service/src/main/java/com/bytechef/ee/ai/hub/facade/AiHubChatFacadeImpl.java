/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.getting.started.constant.AutomationGettingStartedConstants;
import com.bytechef.automation.getting.started.signal.AutomationGettingStartedSignalRecorder;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.AiHubRunState;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.ActiveRun;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
public class AiHubChatFacadeImpl implements AiHubChatFacade {

    private static final Logger log = LoggerFactory.getLogger(AiHubChatFacadeImpl.class);

    private static final String NO_IN_FLIGHT_RUN_MESSAGE = "No in-flight run for thread";
    private static final String UNKNOWN_THREAD_MESSAGE = "Unknown thread";

    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatArtifactService aiHubChatArtifactService;
    private final AiHubChatService aiHubChatService;
    private final AiHubChatStreamer aiHubChatStreamer;
    private final AiHubChatTitleGenerator aiHubChatTitleGenerator;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private final AiHubAgents aiHubAgents;
    private final AiHubToolApprovalService aiHubToolApprovalService;
    private final AutomationGettingStartedSignalRecorder aiHubUsedSignalRecorder;
    private final UserService userService;
    private final PermissionService permissionService;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final WebhookBridgeAgent webhookBridgeAgent;

    @SuppressFBWarnings("EI")
    public AiHubChatFacadeImpl(
        AiHubChatAccessService aiHubChatAccessService, AiHubChatArtifactService aiHubChatArtifactService,
        AiHubChatService aiHubChatService, AiHubChatStreamer aiHubChatStreamer,
        AiHubChatTitleGenerator aiHubChatTitleGenerator, InFlightAiHubRunRegistry inFlightAiHubRunRegistry,
        AiHubAgents aiHubAgents,
        AiHubToolApprovalService aiHubToolApprovalService, UserService userService,
        PermissionService permissionService, ProjectDeploymentFacade projectDeploymentFacade,
        PropertyService propertyService, WebhookBridgeAgent webhookBridgeAgent) {

        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatArtifactService = aiHubChatArtifactService;
        this.aiHubChatService = aiHubChatService;
        this.aiHubChatStreamer = aiHubChatStreamer;
        this.aiHubChatTitleGenerator = aiHubChatTitleGenerator;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
        this.aiHubAgents = aiHubAgents;
        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.aiHubUsedSignalRecorder = new AutomationGettingStartedSignalRecorder(
            AutomationGettingStartedConstants.AI_HUB_USED_PROPERTY_KEY, propertyService);
        this.userService = userService;
        this.permissionService = permissionService;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.webhookBridgeAgent = webhookBridgeAgent;
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#threadId, 'AiHubChatThread', 'AI_HUB_VIEW') "
        + "and hasPermission(#threadId, 'AiHubChatThread', aiHubTurnScope(#threadId, 'AI_HUB_VIEW'))")
    public SseEmitter attachTurn(String threadId, String runId) {
        aiHubChatService.findNotDeletedByThreadId(threadId)
            .orElseThrow(() -> new NotFoundException(UNKNOWN_THREAD_MESSAGE, AiHubChatErrorType.CHAT_NOT_FOUND));

        return aiHubChatStreamer.attach(threadId, runId)
            .orElseThrow(() -> new NotFoundException(NO_IN_FLIGHT_RUN_MESSAGE, AiHubChatErrorType.NO_IN_FLIGHT_RUN));
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public int bulkArchiveWorkflowChats(long workspaceId, int environment) {
        return aiHubChatService.bulkArchiveWorkflowChatAiHubChats(workspaceId, currentUserId(), environment);
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW')")
    public boolean cancelRun(long workspaceId, long id, @Nullable String runId) {
        AiHubChat aiHubChat = aiHubChatService.getChat(id, workspaceId);

        long currentUserId = currentUserId();

        if (!isOwnerOrAdmin(aiHubChat, currentUserId)) {
            Optional<ActiveRun> activeRunOptional = inFlightAiHubRunRegistry.fetchActiveRun(aiHubChat.getThreadId());

            if (activeRunOptional.isEmpty()) {
                return runId != null && !runId.isBlank() && aiHubChatAccessService.canParticipate(aiHubChat)
                    && aiHubChatService.cancelAiHubRun(id, workspaceId, runId);
            }

            ActiveRun activeRun = activeRunOptional.get();

            if (!activeRun.runId()
                .equals(runId) || !Objects.equals(activeRun.userId(), currentUserId)) {

                throw new AccessDeniedException("Only your own turn can be stopped in this chat");
            }
        }

        return aiHubChatService.cancelAiHubRun(id, workspaceId, runId);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public boolean cancelWorkflowChatTurn(long workspaceId, long id) {
        return aiHubChatService.cancelWorkflowChatTurn(id, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public AiHubChat createChat(long workspaceId, int environment, String threadId) {
        return aiHubChatService.create(workspaceId, currentUserId(), environment, threadId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and "
        + "hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW') and isPlatformUser()")
    public AiHubChat createWorkflowChat(
        long workspaceId, int environment, String workflowExecutionId, @Nullable String title) {

        Optional<ProjectDeploymentFacade.ChatWorkflow> chatWorkflow =
            projectDeploymentFacade.findWorkspaceChatWorkflow(workspaceId, workflowExecutionId);

        if (chatWorkflow.isEmpty()) {
            throw new AccessDeniedException("Workflow is not available to chat in this workspace");
        }

        return aiHubChatService.createWorkflowChat(workspaceId, currentUserId(), environment, workflowExecutionId,
            title);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and hasPermission(#id, 'AiHubChat', 'WORKFLOW_VIEW') "
        + "and isResourceOwner(#id, 'AiHubChat')")
    public String decideWorkflowChatApproval(
        long workspaceId, long id, String resumeId, boolean approved, Map<String, ?> formData) {

        AiHubChat aiHubChat = aiHubChatService.getChat(id, workspaceId);

        AiHubChatKind aiHubChatKind = aiHubChat.getKind();

        if (!aiHubChatKind.isWebhookBridged()) {
            throw new NotFoundException(
                "This chat holds no such approval", AiHubChatErrorType.WORKFLOW_APPROVAL_NOT_FOUND);
        }

        String threadId = aiHubChat.getThreadId();
        String runId = UUID.randomUUID()
            .toString();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart(threadId, runId, aiHubChat.getUserId())
            .orElseThrow(() -> new ConflictException(TURN_IN_FLIGHT, AiHubChatErrorType.TURN_IN_FLIGHT));

        try {
            LocalAgent agent = webhookBridgeAgent.decideApproval(aiHubChat, resumeId, approved, formData);

            AgUiParameters agUiParameters = new AgUiParameters();

            agUiParameters.setRunId(runId);
            agUiParameters.setMessages(List.of());

            prepareParameters(
                agUiParameters, aiHubChat.getUserId(), aiHubChat, workspaceId, aiHubChat.getEnvironmentId());

            aiHubChatStreamer.start(agent, agUiParameters, run);

            return runId;
        } catch (RuntimeException exception) {
            run.complete();

            throw exception;
        }
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public void deleteChat(long workspaceId, long id) {
        aiHubChatService.delete(id, workspaceId);
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW')")
    public Optional<String> fetchActiveRunId(long workspaceId, long id) {
        AiHubChat aiHubChat = aiHubChatService.getChat(id, workspaceId);

        return inFlightAiHubRunRegistry.fetchActiveRunId(aiHubChat.getThreadId());
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public Optional<AiHubChat> fetchWorkflowChat(long workspaceId, String threadId) {
        long userId = currentUserId();

        return aiHubChatService.findNotDeletedByThreadId(threadId)
            .filter(aiHubChat -> isWorkflowChatOf(aiHubChat, workspaceId, userId));
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public AiHubChat generateChatTitle(long workspaceId, long id) {
        AiHubChat existing = aiHubChatService.getChat(id, workspaceId);

        AiHubChatKind aiHubChatKind = existing.getKind();

        if (!existing.isAutoTitled() || aiHubChatKind.isWebhookBridged()) {
            return existing;
        }

        List<AiHubChatMessage> messages = aiHubChatService.loadMessages(id, workspaceId);

        String title = generateTitle(existing, messages);

        if (title.isEmpty()) {
            return existing;
        }

        try {
            return aiHubChatService.patch(id, workspaceId, new AiHubChatPatch(title, null, null));
        } catch (NotFoundException notFoundException) {
            log.info("generateChatTitle no-op: chat {} was deleted during title generation", id);

            return existing;
        }
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW')")
    public List<AiHubChatArtifact> getChatArtifacts(long workspaceId, long id) {
        return aiHubChatArtifactService.listByChat(id, workspaceId);
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW')")
    public List<AiHubChatMessage> getChatMessages(long workspaceId, long id) {
        return aiHubChatService.loadMessages(id, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public List<AiHubChat> getChats(long workspaceId, int environment, @Nullable AiHubChatStatus aiHubChatStatus) {
        AiHubChatStatus effectiveStatus = aiHubChatStatus == null ? AiHubChatStatus.ACTIVE : aiHubChatStatus;

        return aiHubChatService.list(workspaceId, currentUserId(), environment, effectiveStatus);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public List<Long> getRunningChatIds(long workspaceId, int environment) {
        List<Long> runningChatIds = new ArrayList<>();

        List<AiHubChat> aiHubChats = aiHubChatService.list(
            workspaceId, currentUserId(), environment, AiHubChatStatus.ACTIVE);

        for (AiHubChat aiHubChat : aiHubChats) {
            Optional<String> activeRunId = inFlightAiHubRunRegistry.fetchActiveRunId(aiHubChat.getThreadId());

            if (activeRunId.isPresent()) {
                runningChatIds.add(aiHubChat.getId());
            }
        }

        return runningChatIds;
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') "
        + "and hasPermission(#workspaceId, 'Workspace', "
        + "aiHubTurnScope(#threadId, #mode.name() == 'BUILD' ? 'AI_HUB_BUILD' : 'AI_HUB_VIEW'))")
    public SseEmitter startTurn(
        long workspaceId, Mode mode, String threadId, @Nullable Long environmentId, AgUiParameters agUiParameters) {

        long resolvedEnvironmentId = AiHubRunState.resolveEnvironmentId(environmentId);

        AiHubChat aiHubChat = openChat(workspaceId, threadId);

        long currentUserId = currentUserId();

        AiHubChatKind aiHubChatKind = aiHubChat.getKind();

        LocalAgent agent = aiHubChatKind.isWebhookBridged() ? webhookBridgeAgent : aiHubAgents.get(mode);

        InFlightRun run = inFlightAiHubRunRegistry.tryStart(
            threadId, agUiParameters.getRunId(), currentUserId)
            .orElseThrow(() -> new ConflictException(TURN_IN_FLIGHT, AiHubChatErrorType.TURN_IN_FLIGHT));

        try {
            List<AiHubToolApproval> closedApprovals =
                aiHubToolApprovalService.closePending(Objects.requireNonNull(aiHubChat.getId()));

            for (AiHubToolApproval closedApproval : closedApprovals) {
                aiHubChatService.appendToolApprovalNotice(closedApproval);
            }

            prepareParameters(agUiParameters, currentUserId, aiHubChat, workspaceId, resolvedEnvironmentId);

            aiHubChatService.recordTurn(aiHubChat.getId(), getLastUserMessageText(agUiParameters));

            SseEmitter sseEmitter = aiHubChatStreamer.stream(agent, agUiParameters, run);

            aiHubUsedSignalRecorder.record();

            return sseEmitter;
        } catch (RuntimeException exception) {
            run.complete();

            throw exception;
        }
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW')")
    public OptionalInt truncateChatMessages(long workspaceId, long id, String messageId, boolean keepMessage) {
        AiHubChat aiHubChat = aiHubChatService.getChat(id, workspaceId);

        long currentUserId = currentUserId();

        if (isOwnerOrAdmin(aiHubChat, currentUserId)) {
            return aiHubChatService.truncateMessages(id, workspaceId, messageId, keepMessage);
        }

        requireParticipant(aiHubChat);

        return aiHubChatService.truncateOwnMessages(id, workspaceId, messageId, keepMessage, currentUserId);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public AiHubChat updateChat(long workspaceId, long id, AiHubChatPatch aiHubChatPatch) {
        return aiHubChatService.patch(id, workspaceId, aiHubChatPatch);
    }

    private static boolean isWorkflowChatOf(AiHubChat aiHubChat, long workspaceId, long userId) {
        AiHubChatKind aiHubChatKind = aiHubChat.getKind();

        return aiHubChatKind.isWebhookBridged() && Objects.equals(aiHubChat.getWorkspaceId(), workspaceId)
            && aiHubChat.getUserId() == userId;
    }

    private long currentUserId() {
        User user = userService.getCurrentUser();

        return Objects.requireNonNull(user.getId());
    }

    private static void prepareParameters(
        AgUiParameters agUiParameters, long userId, AiHubChat aiHubChat, long workspaceId, long environmentId) {

        String threadId = aiHubChat.getThreadId();

        agUiParameters.setThreadId(threadId);
        agUiParameters.setTools(List.of());

        State state = agUiParameters.getState();

        if (state == null) {
            state = new State();

            agUiParameters.setState(state);
        }

        AiHubRunState.inject(
            state, userId, aiHubChat.getUserId(), workspaceId, threadId, environmentId,
            TenantContext.getCurrentTenantId());
    }

    private AiHubChat openChat(long workspaceId, String threadId) {
        if (inFlightAiHubRunRegistry.isRetired(threadId)) {
            throw new NotFoundException(CHAT_NOT_FOUND, AiHubChatErrorType.CHAT_NOT_FOUND);
        }

        AiHubChat aiHubChat = aiHubChatService.findByThreadId(threadId)
            .orElseThrow(() -> new NotFoundException(CHAT_NOT_FOUND, AiHubChatErrorType.CHAT_NOT_FOUND));

        if (aiHubChat.getStatus() == AiHubChatStatus.DELETED
            || !Objects.equals(aiHubChat.getWorkspaceId(), workspaceId)
            || !aiHubChatAccessService.canView(aiHubChat)) {

            throw new NotFoundException(CHAT_NOT_FOUND, AiHubChatErrorType.CHAT_NOT_FOUND);
        }

        requireParticipant(aiHubChat);

        return aiHubChat;
    }

    private void requireParticipant(AiHubChat aiHubChat) {
        if (!aiHubChatAccessService.canParticipate(aiHubChat)) {
            throw new AccessDeniedException("You can only view this chat");
        }
    }

    private boolean isOwnerOrAdmin(AiHubChat aiHubChat, long userId) {
        return aiHubChat.getUserId() == userId || permissionService.isTenantAdmin();
    }

    private static @Nullable String getLastUserMessageText(AgUiParameters agUiParameters) {
        List<BaseMessage> messages = agUiParameters.getMessages();

        if (messages == null) {
            return null;
        }

        for (int index = messages.size() - 1; index >= 0; index--) {
            if (messages.get(index) instanceof UserMessage userMessage) {
                return userMessage.getContent();
            }
        }

        return null;
    }

    private String generateTitle(AiHubChat aiHubChat, List<AiHubChatMessage> messages) {
        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        EnvironmentContext.set(aiHubChat.getEnvironment());

        try {
            AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

            AiUsageContext aiUsageContext = builder.conversationId(aiHubChat.getThreadId())
                .userId(aiHubChat.getUserId())
                .workspaceId(aiHubChat.getWorkspaceId())
                .build();

            return AiUsageContextHolder.callWith(
                aiUsageContext, () -> aiHubChatTitleGenerator.generateTitle(messages));
        } finally {
            if (previousEnvironment == null) {
                EnvironmentContext.clear();
            } else {
                EnvironmentContext.set(previousEnvironment);
            }
        }
    }
}
