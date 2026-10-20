/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubChatStreamer;
import com.bytechef.ee.ai.hub.agent.AiHubChatTitleGenerator;
import com.bytechef.ee.ai.hub.agent.AiHubRunState;
import com.bytechef.ee.ai.hub.agent.AiHubTurnErrorCode;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final String CHAT_NOT_ACCESSIBLE_MESSAGE = "AiHubChat is not accessible to the current user";
    private static final String NO_IN_FLIGHT_RUN_MESSAGE = "No in-flight run for thread";
    private static final String UNKNOWN_THREAD_MESSAGE = "Unknown thread";

    private final AiHubChatArtifactService chatArtifactService;
    private final AiHubChatService chatService;
    private final AiHubChatStreamer chatStreamer;
    private final AiHubChatTitleGenerator chatTitleGenerator;
    private final InFlightAiHubRunRegistry inFlightRunRegistry;
    private final AiHubAgents agents;
    private final AiHubToolApprovalService toolApprovalService;
    private final UserService userService;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final WebhookBridgeAgent webhookBridgeAgent;

    @SuppressFBWarnings("EI")
    public AiHubChatFacadeImpl(
        AiHubChatArtifactService chatArtifactService, AiHubChatService chatService, AiHubChatStreamer chatStreamer,
        AiHubChatTitleGenerator chatTitleGenerator, InFlightAiHubRunRegistry inFlightRunRegistry, AiHubAgents agents,
        AiHubToolApprovalService toolApprovalService, UserService userService,
        ProjectDeploymentFacade projectDeploymentFacade, WebhookBridgeAgent webhookBridgeAgent) {

        this.chatArtifactService = chatArtifactService;
        this.chatService = chatService;
        this.chatStreamer = chatStreamer;
        this.chatTitleGenerator = chatTitleGenerator;
        this.inFlightRunRegistry = inFlightRunRegistry;
        this.agents = agents;
        this.toolApprovalService = toolApprovalService;
        this.userService = userService;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.webhookBridgeAgent = webhookBridgeAgent;
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#threadId, 'AiHubChatThread', 'AI_HUB_VIEW') "
        + "and hasPermission(#threadId, 'AiHubChatThread', aiHubTurnScope(#threadId, 'AI_HUB_VIEW'))")
    public SseEmitter attachTurn(String threadId) {
        chatService.findByThreadIdAndUserId(threadId, currentUserId())
            .orElseThrow(() -> new NotFoundException(UNKNOWN_THREAD_MESSAGE));

        return chatStreamer.attach(threadId)
            .orElseThrow(() -> new NotFoundException(NO_IN_FLIGHT_RUN_MESSAGE));
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public int bulkArchiveWorkflowChats(long workspaceId, int environment) {
        return chatService.bulkArchiveWorkflowChatAiHubChats(workspaceId, currentUserId(), environment);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public boolean cancelRun(long workspaceId, long id, @Nullable String runId) {
        return chatService.cancelAiHubRun(id, workspaceId, runId);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public boolean cancelWorkflowChatTurn(long workspaceId, long id) {
        return chatService.cancelWorkflowChatTurn(id, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public AiHubChat createChat(long workspaceId, int environment, String threadId) {
        return chatService.create(workspaceId, currentUserId(), environment, threadId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and "
        + "hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW') and isPlatformUser()")
    public AiHubChat createWorkflowChat(
        long workspaceId, int environment, String workflowExecutionId, @Nullable String title) {

        Optional<ProjectDeploymentFacade.ChatWorkflow> chatWorkflow =
            projectDeploymentFacade.findWorkspaceChatWorkflow(workspaceId, workflowExecutionId);

        if (chatWorkflow.isEmpty()) {
            throw new ForbiddenException("Workflow is not available to chat in this workspace");
        }

        return chatService.createWorkflowChat(workspaceId, currentUserId(), environment, workflowExecutionId, title);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public void deleteChat(long workspaceId, long id) {
        chatService.delete(id, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public AiHubChat generateChatTitle(long workspaceId, long id) {
        AiHubChat existing = chatService.getChat(id, workspaceId);

        AiHubChatKind kind = existing.getKind();

        if (!existing.isAutoTitled() || kind.isWebhookBridged()) {
            return existing;
        }

        List<AiHubChatMessage> messages = chatService.loadMessages(id, workspaceId);

        String title = generateTitleForEnvironment(existing.getEnvironment(), messages);

        if (title.isEmpty()) {
            return existing;
        }

        try {
            return chatService.patch(id, workspaceId, new AiHubChatPatch(title, null, null));
        } catch (NotFoundException notFoundException) {
            log.info("generateChatTitle no-op: chat {} was deleted during title generation", id);

            return existing;
        }
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public List<AiHubChatArtifact> getChatArtifacts(long workspaceId, long id) {
        return chatArtifactService.listByChat(id, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public List<AiHubChatMessage> getChatMessages(long workspaceId, long id) {
        return chatService.loadMessages(id, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public List<AiHubChat> getChats(long workspaceId, int environment, @Nullable AiHubChatStatus status) {
        AiHubChatStatus effectiveStatus = status == null ? AiHubChatStatus.ACTIVE : status;

        return chatService.list(workspaceId, currentUserId(), environment, effectiveStatus);
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') "
        + "and hasPermission(#workspaceId, 'Workspace', "
        + "aiHubTurnScope(#threadId, #mode.name() == 'BUILD' ? 'AI_HUB_BUILD' : 'AI_HUB_VIEW'))")
    public SseEmitter startTurn(
        long workspaceId, Mode mode, String threadId, @Nullable Long environmentId, AgUiParameters agUiParameters) {

        long clampedEnvironmentId = AiHubRunState.clampEnvironmentId(environmentId);

        AiHubChat chat = openChat(workspaceId, threadId);

        AiHubChatKind kind = chat.getKind();

        LocalAgent agent = kind.isWebhookBridged() ? webhookBridgeAgent : agents.get(mode);

        InFlightRun run = inFlightRunRegistry.tryStart(threadId, agUiParameters.getRunId())
            .orElseThrow(() -> new ConflictException(TURN_IN_FLIGHT));

        try {
            toolApprovalService.supersedePending(Objects.requireNonNull(chat.getId()));

            prepareParameters(agUiParameters, chat.getUserId(), workspaceId, threadId, clampedEnvironmentId);

            return chatStreamer.stream(agent, agUiParameters, run);
        } catch (RuntimeException exception) {
            run.complete();

            throw exception;
        }
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public OptionalInt truncateChatMessages(long workspaceId, long id, String messageId, boolean keepMessage) {
        return chatService.truncateMessages(id, workspaceId, messageId, keepMessage);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#id, 'AiHubChat')")
    public AiHubChat updateChat(long workspaceId, long id, AiHubChatPatch chatPatch) {
        return chatService.patch(id, workspaceId, chatPatch);
    }

    private long currentUserId() {
        User user = userService.getCurrentUser();

        return Objects.requireNonNull(user.getId());
    }

    private static void prepareParameters(
        AgUiParameters agUiParameters, long userId, long workspaceId, String threadId, long environmentId) {

        agUiParameters.setThreadId(threadId);
        agUiParameters.setTools(List.of());

        State state = agUiParameters.getState();

        if (state == null) {
            state = new State();

            agUiParameters.setState(state);
        }

        AiHubRunState.inject(state, userId, workspaceId, threadId, environmentId, TenantContext.getCurrentTenantId());
    }

    private AiHubChat openChat(long workspaceId, String threadId) {
        if (inFlightRunRegistry.isRetired(threadId)) {
            throw new NotFoundException(AiHubTurnErrorCode.CHAT_NOT_FOUND.name());
        }

        AiHubChat chat = chatService.findByThreadId(threadId)
            .orElseThrow(() -> new NotFoundException(AiHubTurnErrorCode.CHAT_NOT_FOUND.name()));

        if (chat.getStatus() == AiHubChatStatus.DELETED || chat.getUserId() != currentUserId()
            || !Objects.equals(chat.getWorkspaceId(), workspaceId)) {

            throw new ForbiddenException(CHAT_NOT_ACCESSIBLE_MESSAGE);
        }

        return chat;
    }

    private String generateTitleForEnvironment(Environment environment, List<AiHubChatMessage> messages) {
        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        EnvironmentContext.set(environment);

        try {
            return chatTitleGenerator.generateTitle(messages);
        } finally {
            if (previousEnvironment == null) {
                EnvironmentContext.clear();
            } else {
                EnvironmentContext.set(previousEnvironment);
            }
        }
    }
}
