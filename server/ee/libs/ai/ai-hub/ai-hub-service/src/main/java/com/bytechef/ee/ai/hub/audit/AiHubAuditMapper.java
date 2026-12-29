/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.audit;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade.Resolution;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleService;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import com.bytechef.platform.audit.AuditOutcome;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubAuditMapper implements AuditMapper {

    private static final String RULE_ID = "ruleId";

    private final AiHubChatService aiHubChatService;
    private final AiHubToolApprovalRuleService aiHubToolApprovalRuleService;

    @SuppressFBWarnings("EI")
    public AiHubAuditMapper(AiHubChatService aiHubChatService,
        AiHubToolApprovalRuleService aiHubToolApprovalRuleService) {
        this.aiHubChatService = aiHubChatService;
        this.aiHubToolApprovalRuleService = aiHubToolApprovalRuleService;
    }

    @Override
    public @Nullable Object capture(AuditInvocation auditInvocation) {
        return switch (auditInvocation.event()) {
            case AiHubAuditEvents.AI_HUB_CHAT_CREATED -> fetchExistingChatId(auditInvocation);
            case AiHubAuditEvents.AI_HUB_CHAT_DELETED -> fetchThreadId(
                (Long) auditInvocation.requireArgument("chatId"));
            case AiHubAuditEvents.AI_HUB_CHAT_VISIBILITY_CHANGED -> aiHubChatService
                .fetchChat((Long) auditInvocation.requireArgument("chatId"))
                .map(AiHubChat::getVisibility)
                .orElse(null);
            case AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_RULE_CHANGED -> fetchRule(auditInvocation);
            default -> null;
        };
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        switch (auditInvocation.event()) {
            case AiHubAuditEvents.AI_HUB_CHAT_DELETED -> {
                if (auditInvocation.captured() instanceof String threadId) {
                    data.put("threadId", threadId);
                }
            }
            case AiHubAuditEvents.AI_HUB_CHAT_VISIBILITY_CHANGED -> {
                if (auditInvocation.captured() instanceof ResourceVisibility fromVisibility) {
                    data.put("fromVisibility", fromVisibility.name());
                }
            }
            case AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_DECIDED -> putDecision(data, auditInvocation.result());
            case AiHubAuditEvents.AI_HUB_TOOL_APPROVAL_RULE_CHANGED -> {
                if (auditInvocation.captured() instanceof AiHubToolApprovalRule aiHubToolApprovalRule) {
                    data.put("toolName", aiHubToolApprovalRule.getToolName());

                    AiHubToolApprovalRule.Mode mode = aiHubToolApprovalRule.getMode();

                    data.put("mode", mode.name());
                }
            }
            default -> {
            }
        }

        return data;
    }

    @Override
    public boolean shouldRecord(AuditInvocation auditInvocation) {
        if (!AiHubAuditEvents.AI_HUB_CHAT_CREATED.equals(auditInvocation.event())) {
            return true;
        }

        return auditInvocation.captured() == null || auditInvocation.outcome() != AuditOutcome.SUCCESS;
    }

    private @Nullable Long fetchExistingChatId(AuditInvocation auditInvocation) {
        Object threadId = auditInvocation.argument("threadId");

        if (threadId == null) {
            return null;
        }

        return aiHubChatService.findByThreadId((String) threadId)
            .map(AiHubChat::getId)
            .orElse(null);
    }

    private @Nullable String fetchThreadId(long chatId) {
        try {
            return aiHubChatService.getThreadId(chatId);
        } catch (NotFoundException notFoundException) {
            return null;
        }
    }

    private @Nullable AiHubToolApprovalRule fetchRule(AuditInvocation auditInvocation) {
        Object ruleId = auditInvocation.argument(RULE_ID);

        if (ruleId == null) {
            return null;
        }

        Optional<AiHubToolApprovalRule> ruleOptional = aiHubToolApprovalRuleService
            .getRules((Long) auditInvocation.requireArgument("workspaceId"))
            .stream()
            .filter(aiHubToolApprovalRule -> Objects.equals(aiHubToolApprovalRule.getId(), ruleId))
            .findFirst();

        return ruleOptional.orElse(null);
    }

    private static void putDecision(Map<String, String> data, @Nullable Object result) {
        if (!(result instanceof Resolution resolution)) {
            return;
        }

        AiHubToolApproval aiHubToolApproval = resolution.approval();

        data.put("chatId", String.valueOf(aiHubToolApproval.getChatId()));
        data.put("toolName", aiHubToolApproval.getToolName());

        data.put("requestedByUserId", String.valueOf(aiHubToolApproval.getRequestedByUserId()));

        Long decidedByUserId = aiHubToolApproval.getDecidedByUserId();

        if (decidedByUserId != null) {
            data.put("decidedByUserId", String.valueOf(decidedByUserId));
        }
    }
}
