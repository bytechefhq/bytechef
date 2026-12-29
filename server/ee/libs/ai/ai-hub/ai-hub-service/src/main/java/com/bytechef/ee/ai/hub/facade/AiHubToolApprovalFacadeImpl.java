/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubContinuationStarter;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.AiHubToolApprovalMessages;
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditMapper;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.exception.AiHubToolApprovalErrorType;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.tool.AiHubClusterElementToolCallbacks;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.ee.ai.hub.tool.NonEmptyToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
public class AiHubToolApprovalFacadeImpl implements AiHubToolApprovalFacade {

    private static final Logger log = LoggerFactory.getLogger(AiHubToolApprovalFacadeImpl.class);

    private final AiHubToolApprovalService aiHubToolApprovalService;
    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatService aiHubChatService;
    private final UserService userService;
    private final AiHubAgents aiHubAgents;
    private final ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider;
    private final ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider;
    private final AiHubDisabledToolPolicy aiHubDisabledToolPolicy;
    private final AiHubContinuationStarter aiHubContinuationStarter;
    private final SecurityContextRehydrator securityContextRehydrator;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Autowired
    @SuppressFBWarnings("EI")
    public AiHubToolApprovalFacadeImpl(
        AiHubToolApprovalService aiHubToolApprovalService, AiHubChatAccessService aiHubChatAccessService,
        AiHubChatService aiHubChatService, UserService userService, AiHubAgents aiHubAgents,
        ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider,
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy,
        AiHubContinuationStarter aiHubContinuationStarter,
        SecurityContextRehydrator securityContextRehydrator, PlatformTransactionManager transactionManager) {

        this(
            aiHubToolApprovalService, aiHubChatAccessService, aiHubChatService, userService, aiHubAgents,
            globalToolCatalogProvider, clusterElementToolCallbacksProvider, aiHubDisabledToolPolicy,
            aiHubContinuationStarter,
            securityContextRehydrator,
            transactionManager,
            Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    AiHubToolApprovalFacadeImpl(
        AiHubToolApprovalService aiHubToolApprovalService, AiHubChatAccessService aiHubChatAccessService,
        AiHubChatService aiHubChatService, UserService userService, AiHubAgents aiHubAgents,
        ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider,
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy,
        AiHubContinuationStarter aiHubContinuationStarter,
        SecurityContextRehydrator securityContextRehydrator, PlatformTransactionManager transactionManager,
        Clock clock) {

        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatService = aiHubChatService;
        this.userService = userService;
        this.aiHubAgents = aiHubAgents;
        this.globalToolCatalogProvider = globalToolCatalogProvider;
        this.clusterElementToolCallbacksProvider = clusterElementToolCallbacksProvider;
        this.aiHubDisabledToolPolicy = aiHubDisabledToolPolicy;
        this.aiHubContinuationStarter = aiHubContinuationStarter;
        this.securityContextRehydrator = securityContextRehydrator;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW')")
    public List<AiHubToolApproval> list(long workspaceId, long chatId) {
        aiHubChatService.getChat(chatId, workspaceId);

        return aiHubToolApprovalService.list(chatId);
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_DECIDED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "approvalId", value = "#approvalId"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "decision", value = "#approved ? 'APPROVED' : 'REJECTED'")
    })
    @PreAuthorize("hasPermission(#approvalId, 'AiHubToolApproval', 'AI_HUB_VIEW') and "
        + "isResourceOwner(#approvalId, 'AiHubToolApproval')")
    public Resolution resolve(long workspaceId, long approvalId, boolean approved, @Nullable String comment) {
        long currentUserId = currentUserId();

        AiHubToolApproval aiHubToolApproval = aiHubToolApprovalService.get(approvalId);
        AiHubChat aiHubChat = getChat(aiHubToolApproval, workspaceId);

        if (aiHubChat.getUserId() != currentUserId) {
            throw new AccessDeniedException("Only the chat owner can resolve a tool approval");
        }

        if (aiHubToolApproval.getStatus() != AiHubToolApproval.Status.PENDING) {
            throw new ConflictException("Approval " + approvalId + " is already " + aiHubToolApproval.getStatus(),
                AiHubToolApprovalErrorType.TOOL_APPROVAL_ALREADY_DECIDED);
        }

        supersedeIfToolCallDropped(aiHubToolApproval, aiHubChat);

        expireIfPastDeadline(aiHubToolApproval);

        Optional<Runnable> threadReleaseOptional = aiHubContinuationStarter.holdThread(aiHubChat.getThreadId());

        if (threadReleaseOptional.isEmpty()) {
            throw new ConflictException(
                "A turn is already running in this chat; resolve the approval once it ends",
                AiHubChatErrorType.TURN_IN_FLIGHT);
        }

        Runnable threadRelease = threadReleaseOptional.get();

        AiHubToolApproval decided;
        String toolResult;

        try {
            decided = persistDecision(aiHubToolApproval, currentUserId, approved, comment);

            toolResult = approved ? executeAndPersistOutcome(decided, aiHubChat, workspaceId) : null;
        } finally {
            threadRelease.run();
        }

        String runId = startContinuation(decided, aiHubChat, workspaceId, toolResult);

        return new Resolution(decided, runId);
    }

    private long currentUserId() {
        User currentUser = userService.getCurrentUser();

        return currentUser.getId();
    }

    private AiHubChat getChat(AiHubToolApproval aiHubToolApproval, long workspaceId) {
        try {
            return aiHubChatService.getChat(aiHubToolApproval.getChatId(), workspaceId);
        } catch (NotFoundException exception) {
            throw new NotFoundException("AiHubToolApproval not found: " + aiHubToolApproval.getId(),
                AiHubToolApprovalErrorType.TOOL_APPROVAL_NOT_FOUND);
        }
    }

    private void supersedeIfToolCallDropped(AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat) {
        if (aiHubChatService.containsActiveToolCall(
            aiHubChat.getThreadId(), aiHubToolApproval.getToolCallId(), aiHubToolApproval.getToolName(),
            aiHubToolApproval.getArguments())) {

            return;
        }

        aiHubToolApproval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

        aiHubToolApprovalService.save(aiHubToolApproval);

        throw new ConflictException(
            "Approval " + aiHubToolApproval.getId()
                + " no longer matches a tool call in this chat; it was edited or reloaded",
            AiHubToolApprovalErrorType.TOOL_APPROVAL_SUPERSEDED);
    }

    private void expireIfPastDeadline(AiHubToolApproval aiHubToolApproval) {
        if (!aiHubToolApproval.isExpired(Instant.now(clock))) {
            return;
        }

        aiHubToolApproval.setStatus(AiHubToolApproval.Status.EXPIRED);

        AiHubToolApproval expiredApproval = aiHubToolApprovalService.save(aiHubToolApproval);

        aiHubChatService.appendToolApprovalNotice(expiredApproval);

        throw new ConflictException("Approval " + aiHubToolApproval.getId() + " has expired",
            AiHubToolApprovalErrorType.TOOL_APPROVAL_EXPIRED);
    }

    private AiHubToolApproval persistDecision(
        AiHubToolApproval aiHubToolApproval, long currentUserId, boolean approved, @Nullable String comment) {

        aiHubToolApproval.setDecidedByUserId(currentUserId);
        aiHubToolApproval.setComment(comment);
        aiHubToolApproval.setStatus(approved ? AiHubToolApproval.Status.APPROVED : AiHubToolApproval.Status.REJECTED);

        try {
            return transactionTemplate.execute(status -> aiHubToolApprovalService.save(aiHubToolApproval));
        } catch (OptimisticLockingFailureException exception) {
            throw new NotFoundException("AiHubToolApproval not found: " + aiHubToolApproval.getId(),
                AiHubToolApprovalErrorType.TOOL_APPROVAL_NOT_FOUND);
        }
    }

    private @Nullable String
        executeAndPersistOutcome(AiHubToolApproval decided, AiHubChat aiHubChat, long workspaceId) {
        String toolResult = execute(decided, aiHubChat, workspaceId);

        if (decided.getStatus() == AiHubToolApproval.Status.FAILED) {
            aiHubToolApprovalService.save(decided);
        }

        return toolResult;
    }

    private @Nullable String execute(AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId) {
        Optional<ToolCallback> callbackOptional = findCallback(aiHubToolApproval);

        if (callbackOptional.isEmpty()) {
            aiHubToolApproval.setStatus(AiHubToolApproval.Status.FAILED);
            aiHubToolApproval
                .setExecutionError("Tool " + aiHubToolApproval.getToolName() + " is no longer available in this chat");

            return null;
        }

        long requesterUserId = aiHubToolApproval.getRequestedByUserId();

        if (isUnknownUser(requesterUserId)) {
            aiHubToolApproval.setStatus(AiHubToolApproval.Status.FAILED);
            aiHubToolApproval.setExecutionError(
                "Tool " + aiHubToolApproval.getToolName() + " cannot run: the security context of user "
                    + requesterUserId
                    + " could not be established");

            return null;
        }

        if (!canRequesterParticipate(requesterUserId, aiHubChat)) {
            aiHubToolApproval.setStatus(AiHubToolApproval.Status.FAILED);
            aiHubToolApproval.setExecutionError(
                "Tool " + aiHubToolApproval.getToolName() + " cannot run: the user who asked for it can no longer"
                    + " send messages in this chat");

            return null;
        }

        return call(aiHubToolApproval, aiHubChat, workspaceId, callbackOptional.get());
    }

    private boolean canRequesterParticipate(long requesterUserId, AiHubChat aiHubChat) {
        Optional<User> activeUserOptional = userService.fetchUser(requesterUserId)
            .filter(User::isActivated);

        if (activeUserOptional.isEmpty()) {
            return false;
        }

        Optional<AiHubChat> chatOptional = aiHubChatService.findNotDeletedByThreadId(aiHubChat.getThreadId());

        if (chatOptional.isEmpty()) {
            return false;
        }

        return securityContextRehydrator.withUserSecurityContext(
            requesterUserId, () -> aiHubChatAccessService.canParticipate(chatOptional.get()));
    }

    private boolean isUnknownUser(long userId) {
        Optional<User> userOptional = userService.fetchUser(userId);

        return userOptional.isEmpty();
    }

    private @Nullable String call(
        AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId, ToolCallback resolvedCallback) {

        ToolCallback callback = RehydrateContextToolCallback.wrap(
            NonEmptyToolCallback.wrap(resolvedCallback), securityContextRehydrator);
        ToolContext toolContext = new ToolContext(toolContextFor(aiHubToolApproval, aiHubChat, workspaceId));

        try {
            return callback.call(aiHubToolApproval.getArguments(), toolContext);
        } catch (RuntimeException exception) {
            aiHubToolApproval.setStatus(AiHubToolApproval.Status.FAILED);
            aiHubToolApproval.setExecutionError(
                exception.getMessage() == null ? exception.toString() : exception.getMessage());

            return null;
        }
    }

    private Optional<ToolCallback> findCallback(AiHubToolApproval aiHubToolApproval) {
        Mode mode = Mode.valueOf(aiHubToolApproval.getMode());

        AiHubSpringAIAgent aiHubSpringAIAgent = aiHubAgents.get(mode);

        List<ToolCallback> toolCallbacks = aiHubSpringAIAgent.getUnwrappedToolCallbacks();

        Optional<ToolCallback> agentCallback = toolCallbacks.stream()
            .filter(callback -> hasName(callback, aiHubToolApproval.getToolName()))
            .findFirst();

        if (agentCallback.isPresent()) {
            return agentCallback;
        }

        String catalogSessionId = mode == Mode.BUILD
            ? ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID
            : ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID;

        Optional<ToolCallback> catalogCallback = globalToolCatalogProvider.orderedStream()
            .filter(globalToolCatalog -> catalogSessionId.equals(globalToolCatalog.sessionId()))
            .flatMap(globalToolCatalog -> globalToolCatalog.toolCallbacks()
                .stream())
            .filter(callback -> hasName(callback, aiHubToolApproval.getToolName()))
            .findFirst();

        if (catalogCallback.isPresent()) {
            return catalogCallback;
        }

        AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks =
            clusterElementToolCallbacksProvider.getIfAvailable();

        if (aiHubClusterElementToolCallbacks == null) {
            return Optional.empty();
        }

        return aiHubClusterElementToolCallbacks.findToolCallback(mode, aiHubToolApproval.getToolName())
            .map(clusterElementToolCallback -> aiHubDisabledToolPolicy.wrap(
                clusterElementToolCallback, clusterElementToolCallback));
    }

    private static boolean hasName(ToolCallback callback, String toolName) {
        ToolDefinition toolDefinition = callback.getToolDefinition();

        return toolName.equals(toolDefinition.name());
    }

    private static Map<String, Object>
        toolContextFor(AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId) {
        long environmentId = aiHubChat.getEnvironmentId();

        Map<String, Object> toolContext = new HashMap<>();

        toolContext.put(ScopedToolContextKeys.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);
        toolContext.put(ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .userId(aiHubToolApproval.getRequestedByUserId())
            .environmentId(environmentId)
            .conversationId(aiHubChat.getThreadId())
            .tenantId(TenantContext.getCurrentTenantId())
            .llmProvider(aiHubToolApproval.getLlmProvider())
            .llmModel(aiHubToolApproval.getLlmModel())
            .llmReasoningEffort(aiHubToolApproval.getLlmReasoningEffort())
            .build();

        toolContext.putAll(agentToolInvocationContext.toToolContext());
        toolContext.put(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, aiHubToolApproval.getMode());

        return toolContext;
    }

    private @Nullable String startContinuation(
        AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId, @Nullable String toolResult) {

        long requesterUserId = aiHubToolApproval.getRequestedByUserId();

        if (isUnknownUser(requesterUserId)) {
            log.warn(
                "Not starting the continuation turn for approval id={}: the security context of requesting user {}"
                    + " could not be established, and the turn must not run as the approver",
                aiHubToolApproval.getId(), requesterUserId);

            return null;
        }

        if (!canRequesterParticipate(requesterUserId, aiHubChat)) {
            log.warn(
                "Not starting the continuation turn for approval id={}: requesting user {} can no longer send in chat"
                    + " id={}",
                aiHubToolApproval.getId(), requesterUserId, aiHubChat.getId());

            aiHubChatService.appendToolApprovalNotice(aiHubToolApproval);

            return null;
        }

        String message = AiHubToolApprovalMessages.outcomeText(aiHubToolApproval, toolResult);

        return securityContextRehydrator.withUserSecurityContext(
            requesterUserId,
            () -> aiHubContinuationStarter.startContinuation(aiHubToolApproval, aiHubChat, workspaceId, message));
    }
}
