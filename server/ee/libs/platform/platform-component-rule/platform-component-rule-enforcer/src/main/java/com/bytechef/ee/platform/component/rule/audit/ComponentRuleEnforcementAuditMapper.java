/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.audit;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.RuleMatch;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.constant.PlatformType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ComponentRuleEnforcementAuditMapper implements AuditMapper {

    private static final String APPROVED = "approved";
    private static final String APPROVED_BY = "approvedBy";
    private static final String REJECTION_REASON = "rejectionReason";
    private static final String RULE_IDS = "ruleIds";
    private static final String TOOL_CALL = "toolCall";

    @Override
    public boolean shouldRecord(AuditInvocation auditInvocation) {
        if (ComponentRuleAuditEvents.COMPONENT_RULE_APPROVAL_DECIDED.equals(auditInvocation.event())) {
            return auditInvocation.argument(RULE_IDS) instanceof List<?> ruleIds && !ruleIds.isEmpty();
        }

        Object result = auditInvocation.result();

        return result instanceof Decision.Block || !getRuleMatches(result).isEmpty();
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        if (auditInvocation.argument(TOOL_CALL) instanceof ToolCall toolCall) {
            putToolCall(data, toolCall);
        }

        if (ComponentRuleAuditEvents.COMPONENT_RULE_APPROVAL_DECIDED.equals(auditInvocation.event())) {
            data.put("decision", Boolean.TRUE.equals(auditInvocation.argument(APPROVED)) ? "APPROVED" : "REJECTED");

            if (auditInvocation.argument(RULE_IDS) instanceof List<?> ruleIds) {
                data.put(RULE_IDS, join(ruleIds));
            }

            if (auditInvocation.argument(APPROVED_BY) instanceof String approvedBy) {
                data.put(APPROVED_BY, approvedBy);
            }

            if (auditInvocation.argument(REJECTION_REASON) instanceof String rejectionReason) {
                data.put(REJECTION_REASON, rejectionReason);
            }

            return data;
        }

        Object result = auditInvocation.result();

        List<RuleMatch> ruleMatches = getRuleMatches(result);

        data.put("phase", result instanceof Decision ? "BEFORE" : "AFTER");
        data.put("outcome", getOutcome(result));
        data.put(RULE_IDS, join(ruleMatches.stream()
            .map(RuleMatch::ruleId)
            .toList()));

        if (result instanceof Decision.Allow allow && allow.observed()) {
            data.put("wouldHave", join(ruleMatches.stream()
                .map(RuleMatch::ruleAction)
                .toList()));
        }

        List<Long> strictFallbackRuleIds = ruleMatches.stream()
            .filter(RuleMatch::strictFallback)
            .map(RuleMatch::ruleId)
            .toList();

        if (!strictFallbackRuleIds.isEmpty()) {
            data.put("strictFallbackRuleIds", join(strictFallbackRuleIds));
        }

        return data;
    }

    @Override
    public @Nullable PlatformType platform(AuditInvocation auditInvocation) {
        if (auditInvocation.argument(TOOL_CALL) instanceof ToolCall toolCall) {
            return toolCall.platformType();
        }

        return null;
    }

    private static String getOutcome(@Nullable Object result) {
        if (result instanceof Decision.Block) {
            return "BLOCKED";
        }

        if (result instanceof Decision.RequireApproval) {
            return "APPROVAL_REQUESTED";
        }

        if (result instanceof Decision.Allow allow && allow.observed()) {
            return "OBSERVED";
        }

        return "TAGGED";
    }

    private static List<RuleMatch> getRuleMatches(@Nullable Object result) {
        if (result instanceof Decision decision) {
            return decision.ruleMatches();
        }

        if (result instanceof List<?> list) {
            return list.stream()
                .filter(RuleMatch.class::isInstance)
                .map(RuleMatch.class::cast)
                .toList();
        }

        return List.of();
    }

    private static String join(List<?> values) {
        return values.stream()
            .map(String::valueOf)
            .collect(Collectors.joining(","));
    }

    private static void putToolCall(Map<String, String> data, ToolCall toolCall) {
        data.put("componentName", toolCall.componentName());
        data.put("toolName", toolCall.toolName());
        data.put("toolCallName", toolCall.toolCallName());

        Long jobId = toolCall.jobId();

        if (jobId != null) {
            data.put("jobId", String.valueOf(jobId));
        }

        Long taskExecutionId = toolCall.taskExecutionId();

        if (taskExecutionId != null) {
            data.put("taskExecutionId", String.valueOf(taskExecutionId));
        }

        Long workspaceId = toolCall.workspaceId();

        if (workspaceId != null) {
            data.put("workspaceId", String.valueOf(workspaceId));
        }
    }
}
