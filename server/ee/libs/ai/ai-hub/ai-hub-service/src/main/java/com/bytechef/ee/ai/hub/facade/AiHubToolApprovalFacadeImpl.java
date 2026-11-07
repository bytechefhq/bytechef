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
import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditMapper;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.tool.AiHubClusterElementToolCallbacks;
import com.bytechef.ee.ai.hub.tool.NonEmptyToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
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
import java.util.Locale;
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

    private final AiHubToolApprovalService approvalService;
    private final AiHubChatService chatService;
    private final UserService userService;
    private final AiHubAgents agents;
    private final ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider;
    private final ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider;
    private final AiHubContinuationStarter continuationStarter;
    private final SecurityContextRehydrator securityContextRehydrator;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Autowired
    @SuppressFBWarnings("EI")
    public AiHubToolApprovalFacadeImpl(
        AiHubToolApprovalService approvalService, AiHubChatService chatService, UserService userService,
        AiHubAgents agents, ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider,
        AiHubContinuationStarter continuationStarter,
        SecurityContextRehydrator securityContextRehydrator, PlatformTransactionManager transactionManager) {

        this(
            approvalService, chatService, userService, agents, globalToolCatalogProvider,
            clusterElementToolCallbacksProvider, continuationStarter, securityContextRehydrator, transactionManager,
            Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    AiHubToolApprovalFacadeImpl(
        AiHubToolApprovalService approvalService, AiHubChatService chatService, UserService userService,
        AiHubAgents agents, ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider,
        AiHubContinuationStarter continuationStarter,
        SecurityContextRehydrator securityContextRehydrator, PlatformTransactionManager transactionManager,
        Clock clock) {

        this.approvalService = approvalService;
        this.chatService = chatService;
        this.userService = userService;
        this.agents = agents;
        this.globalToolCatalogProvider = globalToolCatalogProvider;
        this.clusterElementToolCallbacksProvider = clusterElementToolCallbacksProvider;
        this.continuationStarter = continuationStarter;
        this.securityContextRehydrator = securityContextRehydrator;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    @PreAuthorize("hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#chatId, 'AiHubChat')")
    public List<AiHubToolApproval> list(long workspaceId, long chatId) {
        chatService.getChat(chatId, workspaceId);

        return approvalService.list(chatId);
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

        AiHubToolApproval approval = approvalService.get(approvalId);
        AiHubChat chat = getChat(approval, workspaceId);

        if (chat.getUserId() != currentUserId) {
            throw new ForbiddenException("Only the chat owner can resolve a tool approval");
        }

        if (approval.getStatus() != AiHubToolApproval.Status.PENDING) {
            throw new ConflictException("Approval " + approvalId + " is already " + approval.getStatus());
        }

        supersedeIfToolCallDropped(approval, chat);

        expireIfPastDeadline(approval);

        Optional<Runnable> threadReleaseOptional = continuationStarter.holdThread(chat.getThreadId());

        AiHubToolApproval decided;
        String toolResult;

        try {
            decided = persistDecision(approval, currentUserId, approved, comment);

            toolResult = approved ? executeAndPersistOutcome(decided, chat, workspaceId) : null;
        } finally {
            threadReleaseOptional.ifPresent(Runnable::run);
        }

        String runId = startContinuation(decided, chat, workspaceId, toolResult);

        return new Resolution(decided, runId);
    }

    private long currentUserId() {
        User currentUser = userService.getCurrentUser();

        return currentUser.getId();
    }

    private AiHubChat getChat(AiHubToolApproval approval, long workspaceId) {
        try {
            return chatService.getChat(approval.getChatId(), workspaceId);
        } catch (NotFoundException exception) {
            throw new NotFoundException("AiHubToolApproval not found: " + approval.getId());
        }
    }

    private void supersedeIfToolCallDropped(AiHubToolApproval approval, AiHubChat chat) {
        if (chatService.containsActiveToolCall(
            chat.getThreadId(), approval.getToolCallId(), approval.getToolName(), approval.getArguments())) {

            return;
        }

        approval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

        approvalService.save(approval);

        throw new ConflictException(
            "Approval " + approval.getId() + " no longer matches a tool call in this chat; it was edited or reloaded");
    }

    private void expireIfPastDeadline(AiHubToolApproval approval) {
        if (!approval.isExpired(Instant.now(clock))) {
            return;
        }

        approval.setStatus(AiHubToolApproval.Status.EXPIRED);

        approvalService.save(approval);

        throw new ConflictException("Approval " + approval.getId() + " has expired");
    }

    private AiHubToolApproval persistDecision(
        AiHubToolApproval approval, long currentUserId, boolean approved, @Nullable String comment) {

        approval.setDecidedByUserId(currentUserId);
        approval.setComment(comment);
        approval.setStatus(approved ? AiHubToolApproval.Status.APPROVED : AiHubToolApproval.Status.REJECTED);

        try {
            return transactionTemplate.execute(status -> approvalService.save(approval));
        } catch (OptimisticLockingFailureException exception) {
            throw new NotFoundException("AiHubToolApproval not found: " + approval.getId());
        }
    }

    private @Nullable String executeAndPersistOutcome(AiHubToolApproval decided, AiHubChat chat, long workspaceId) {
        String toolResult = execute(decided, chat, workspaceId);

        if (decided.getStatus() == AiHubToolApproval.Status.FAILED) {
            approvalService.save(decided);
        }

        return toolResult;
    }

    private @Nullable String execute(AiHubToolApproval approval, AiHubChat chat, long workspaceId) {
        Optional<ToolCallback> callbackOptional = findCallback(approval);

        if (callbackOptional.isEmpty()) {
            approval.setStatus(AiHubToolApproval.Status.FAILED);
            approval.setExecutionError("Tool " + approval.getToolName() + " is no longer available in this chat");

            return null;
        }

        long requesterUserId = approval.getRequestedByUserId();

        if (isUnknownUser(requesterUserId)) {
            approval.setStatus(AiHubToolApproval.Status.FAILED);
            approval.setExecutionError(
                "Tool " + approval.getToolName() + " cannot run: the security context of user " + requesterUserId
                    + " could not be established");

            return null;
        }

        return call(approval, chat, workspaceId, callbackOptional.get());
    }

    private boolean isUnknownUser(long userId) {
        Optional<User> userOptional = userService.fetchUser(userId);

        return userOptional.isEmpty();
    }

    private @Nullable String call(
        AiHubToolApproval approval, AiHubChat chat, long workspaceId, ToolCallback resolvedCallback) {

        ToolCallback callback = RehydrateContextToolCallback.wrap(
            NonEmptyToolCallback.wrap(resolvedCallback), securityContextRehydrator);
        ToolContext toolContext = new ToolContext(toolContextFor(approval, chat, workspaceId));

        try {
            return callback.call(approval.getArguments(), toolContext);
        } catch (RuntimeException exception) {
            approval.setStatus(AiHubToolApproval.Status.FAILED);
            approval.setExecutionError(
                exception.getMessage() == null ? exception.toString() : exception.getMessage());

            return null;
        }
    }

    private Optional<ToolCallback> findCallback(AiHubToolApproval approval) {
        Mode mode = Mode.valueOf(approval.getMode());

        AiHubSpringAIAgent agent = agents.get(mode);

        List<ToolCallback> toolCallbacks = agent.getUnwrappedToolCallbacks();

        Optional<ToolCallback> agentCallback = toolCallbacks.stream()
            .filter(callback -> hasName(callback, approval.getToolName()))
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
            .filter(callback -> hasName(callback, approval.getToolName()))
            .findFirst();

        if (catalogCallback.isPresent()) {
            return catalogCallback;
        }

        AiHubClusterElementToolCallbacks clusterElementToolCallbacks =
            clusterElementToolCallbacksProvider.getIfAvailable();

        if (clusterElementToolCallbacks == null) {
            return Optional.empty();
        }

        return clusterElementToolCallbacks.findToolCallback(mode, approval.getToolName())
            .map(ToolCallback.class::cast);
    }

    private static boolean hasName(ToolCallback callback, String toolName) {
        ToolDefinition toolDefinition = callback.getToolDefinition();

        return toolName.equals(toolDefinition.name());
    }

    private static Map<String, Object> toolContextFor(AiHubToolApproval approval, AiHubChat chat, long workspaceId) {
        long environmentId = chat.getEnvironmentId();

        Map<String, Object> toolContext = new HashMap<>();

        toolContext.put(ScopedToolContextKeys.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);
        toolContext.put(ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .userId(approval.getRequestedByUserId())
            .environmentId(environmentId)
            .conversationId(chat.getThreadId())
            .tenantId(TenantContext.getCurrentTenantId())
            .llmProvider(approval.getLlmProvider())
            .llmModel(approval.getLlmModel())
            .build();

        toolContext.putAll(agentToolInvocationContext.toToolContext());
        toolContext.put(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, approval.getMode());

        return toolContext;
    }

    private @Nullable String startContinuation(
        AiHubToolApproval approval, AiHubChat chat, long workspaceId, @Nullable String toolResult) {

        long requesterUserId = approval.getRequestedByUserId();

        if (isUnknownUser(requesterUserId)) {
            log.warn(
                "Not starting the continuation turn for approval id={}: the security context of requesting user {}"
                    + " could not be established, and the turn must not run as the approver",
                approval.getId(), requesterUserId);

            return null;
        }

        String message = continuationText(approval, toolResult);

        Optional<String> runIdOptional = securityContextRehydrator.withUserSecurityContext(
            requesterUserId, () -> continuationStarter.startContinuation(approval, chat, workspaceId, message));

        return runIdOptional.orElse(null);
    }

    static String continuationText(AiHubToolApproval approval, @Nullable String toolResult) {
        String decision = switch (approval.getStatus()) {
            case APPROVED -> "approved and executed";
            case REJECTED -> "rejected";
            case FAILED -> "approved but the tool failed";
            default -> {
                AiHubToolApproval.Status status = approval.getStatus();

                yield status.name()
                    .toLowerCase(Locale.ROOT);
            }
        };

        StringBuilder text = new StringBuilder()
            .append(AiHubContinuationStarter.CONTINUATION_PREFIX)
            .append(approval.getId())
            .append(' ')
            .append(decision)
            .append("]\nTool: ")
            .append(approval.getToolName());

        String comment = approval.getComment();

        if (comment != null && !comment.isBlank()) {
            text.append("\nComment: ")
                .append(comment);
        }

        if (toolResult != null) {
            text.append("\nResult:\n")
                .append(toolResult);
        }

        if (approval.getExecutionError() != null) {
            text.append("\nError: ")
                .append(approval.getExecutionError());
        }

        return text.toString();
    }
}
