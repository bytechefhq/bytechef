/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.tool.ToolArgumentCheck;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.llm.tool.DelegatingToolCallback;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.exception.ConflictException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubApprovalGateToolCallback implements DelegatingToolCallback {

    public static final String ENVELOPE_KIND = "tool-approval-request";
    public static final String TOOL_CONTEXT_MODE_KEY = "bytechef.aiHub.mode";

    private static final Logger log = LoggerFactory.getLogger(AiHubApprovalGateToolCallback.class);

    private static final String DEFERRED_RESULT =
        "{\"deferred\":true,\"reason\":\"Another tool call is awaiting approval. Retry after it is resolved.\"}";
    private static final String NO_OBJECT_PROBLEM = "The arguments must be a JSON object. Call the tool again.";
    private static final String REFUSED_RESULT =
        "{\"error\":\"approval could not be recorded; the tool was not executed\"}";
    private static final String CHAT_MISSING_RESULT =
        "{\"error\":\"the chat no longer exists; the tool was not executed\"}";

    private final ToolCallback delegate;
    private final AiHubToolApprovalPolicy aiHubToolApprovalPolicy;
    private final AiHubToolApprovalService aiHubToolApprovalService;
    private final AiHubChatService aiHubChatService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubApprovalGateToolCallback(
        ToolCallback delegate, AiHubToolApprovalPolicy aiHubToolApprovalPolicy,
        AiHubToolApprovalService aiHubToolApprovalService,
        AiHubChatService aiHubChatService) {

        this.delegate = delegate;
        this.aiHubToolApprovalPolicy = aiHubToolApprovalPolicy;
        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.aiHubChatService = aiHubChatService;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolCallback getDelegate() {
        return delegate;
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null) {
            return REFUSED_RESULT;
        }

        String threadId = invocationContext.conversationId();
        Long workspaceId = invocationContext.workspaceId();
        Long userId = invocationContext.userId();

        if (threadId == null || workspaceId == null || userId == null) {
            return REFUSED_RESULT;
        }

        ToolDefinition toolDefinition = getToolDefinition();

        String toolName = toolDefinition.name();

        AiHubToolApprovalPolicy.Decision decision = aiHubToolApprovalPolicy.decide(workspaceId);

        ClusterElementToolCallback clusterElementToolCallback = clusterElementToolCallback();

        boolean gated = clusterElementToolCallback == null
            ? decision.isGated(toolName)
            : decision.isComponentToolGated(toolName, clusterElementToolCallback.getClusterElementName());

        if (!gated) {
            return delegate.call(toolInput, toolContext);
        }

        if (clusterElementToolCallback != null) {
            Optional<String> refusalOptional = clusterElementToolCallback.fetchRefusal();

            if (refusalOptional.isPresent()) {
                return refusalOptional.get();
            }
        }

        Optional<AiHubChat> chatOptional = aiHubChatService.findNotDeletedByThreadId(threadId);

        if (chatOptional.isEmpty()) {
            log.warn("Refusing gated tool={} for thread={}: the chat no longer exists", toolName, threadId);

            return CHAT_MISSING_RESULT;
        }

        AiHubChat aiHubChat = chatOptional.get();

        String arguments = ToolArgumentNormalizer.normalize(toolDefinition.inputSchema(), toolInput);

        String argumentProblem = clusterElementToolCallback == null ? findArgumentProblem(toolName, arguments) : null;

        if (argumentProblem != null) {
            return JsonUtils.write(Map.of("error", argumentProblem));
        }

        AiHubToolApproval aiHubToolApproval;

        try {
            aiHubToolApproval = aiHubToolApprovalService.createPending(
                toApproval(
                    aiHubChat, userId, toolName, arguments, invocationContext, toolContext,
                    clusterElementToolCallback));
        } catch (ConflictException conflictException) {
            return DEFERRED_RESULT;
        } catch (RuntimeException exception) {
            log.warn("Could not record a tool approval for tool={} chat={}", toolName, aiHubChat.getId(), exception);

            return REFUSED_RESULT;
        }

        try {
            return JsonUtils.write(toEnvelope(aiHubToolApproval));
        } catch (RuntimeException exception) {
            log.warn(
                "Tool approval id={} for tool={} chat={} was persisted but its response envelope could not be "
                    + "built; marking it SUPERSEDED so an unseen row does not block the chat for its full expiry",
                aiHubToolApproval.getId(), toolName, aiHubChat.getId(), exception);

            aiHubToolApproval.setStatus(AiHubToolApproval.Status.SUPERSEDED);

            try {
                aiHubToolApprovalService.save(aiHubToolApproval);
            } catch (RuntimeException saveException) {
                log.warn(
                    "Tool approval id={} for tool={} chat={} could not be marked SUPERSEDED; it may remain PENDING",
                    aiHubToolApproval.getId(), toolName, aiHubChat.getId(), saveException);
            }

            return REFUSED_RESULT;
        }
    }

    private @Nullable ClusterElementToolCallback clusterElementToolCallback() {
        ToolCallback unwrapped = DelegatingToolCallback.unwrap(delegate);

        return unwrapped instanceof ClusterElementToolCallback clusterElementToolCallback
            ? clusterElementToolCallback : null;
    }

    private @Nullable String findArgumentProblem(String toolName, @Nullable String arguments) {
        ToolArgumentCheck toolArgumentCheck = aiHubToolApprovalPolicy.getArgumentCheck(toolName);

        if (toolArgumentCheck == null) {
            return null;
        }

        Map<String, Object> argumentMap = readArguments(arguments);

        return argumentMap == null ? NO_OBJECT_PROBLEM : toolArgumentCheck.findProblem(argumentMap);
    }

    private static @Nullable Map<String, Object> readArguments(@Nullable String arguments) {
        if (arguments == null) {
            return Map.of();
        }

        try {
            return JsonUtils.read(arguments, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException exception) {
            return null;
        }
    }

    private static AiHubToolApproval toApproval(
        AiHubChat aiHubChat, long userId, String toolName, @Nullable String toolInput,
        AgentToolInvocationContext invocationContext, @Nullable ToolContext toolContext,
        @Nullable ClusterElementToolCallback clusterElementToolCallback) {

        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(aiHubChat.getId());
        aiHubToolApproval.setRequestedByUserId(userId);
        aiHubToolApproval.setToolName(toolName);
        aiHubToolApproval.setArguments(toolInput == null ? "{}" : toolInput);
        aiHubToolApproval.setMode(readMode(toolContext));
        aiHubToolApproval.setLlmProvider(invocationContext.llmProvider());
        aiHubToolApproval.setLlmModel(invocationContext.llmModel());
        aiHubToolApproval.setLlmReasoningEffort(invocationContext.llmReasoningEffort());
        aiHubToolApproval.setAppliedSkillIds(readAppliedSkillIds(toolContext));

        if (clusterElementToolCallback != null) {
            aiHubToolApproval.setComponentName(clusterElementToolCallback.getComponentName());
        }

        return aiHubToolApproval;
    }

    private static String readMode(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return "ASK";
        }

        Map<String, Object> context = toolContext.getContext();

        Object mode = context.get(TOOL_CONTEXT_MODE_KEY);

        return mode instanceof String stringMode && !stringMode.isBlank() ? stringMode : "ASK";
    }

    private static @Nullable List<Long> readAppliedSkillIds(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> context = toolContext.getContext();

        Object appliedSkillIds = context.get(ReadAppliedSkillFileToolCallback.TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY);

        if (!(appliedSkillIds instanceof List<?> values)) {
            return null;
        }

        List<Long> skillIds = new ArrayList<>();

        for (Object value : values) {
            if (value instanceof Number skillId) {
                skillIds.add(skillId.longValue());
            }
        }

        return skillIds;
    }

    private static Map<String, Object> toEnvelope(AiHubToolApproval aiHubToolApproval) {
        Map<String, Object> envelope = new LinkedHashMap<>();

        envelope.put("kind", ENVELOPE_KIND);
        envelope.put("approvalId", aiHubToolApproval.getId());
        envelope.put("toolName", aiHubToolApproval.getToolName());
        envelope.put("componentName", aiHubToolApproval.getComponentName());
        envelope.put("arguments", JsonUtils.read(aiHubToolApproval.getArguments(), Map.class));
        envelope.put("expiresAt",
            aiHubToolApproval.getExpiresAt() == null ? null : String.valueOf(aiHubToolApproval.getExpiresAt()));
        envelope.put("awaitingApproval", true);

        return envelope;
    }
}
