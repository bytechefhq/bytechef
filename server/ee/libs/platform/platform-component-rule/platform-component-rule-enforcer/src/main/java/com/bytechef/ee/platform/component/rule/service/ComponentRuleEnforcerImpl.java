/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.service;

import com.bytechef.ee.platform.component.rule.approval.ComponentRuleApprovalRouteResolver;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditEvents;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleEnforcementAuditMapper;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ComponentRuleEnforcerImpl implements ComponentRuleEnforcer {

    private static final String CONDITION_KEY = "condition";
    private static final String FORMULA_PREFIX = "=";
    private static final Decision ALLOW = new Decision.Allow();

    private static final Logger log = LoggerFactory.getLogger(ComponentRuleEnforcerImpl.class);

    private record MatchedComponentRule(ComponentRule componentRule, boolean strictFallback) {
    }

    private record MatchResult(boolean matched, boolean strictFallback) {

        private static final MatchResult NO_MATCH = new MatchResult(false, false);
        private static final MatchResult MATCHED = new MatchResult(true, false);
        private static final MatchResult STRICT_FALLBACK = new MatchResult(true, true);
    }

    private final ComponentRuleApprovalRouteResolver componentRuleApprovalRouteResolver;
    private final ComponentRuleService componentRuleService;
    private final ComponentRuleSettingsService componentRuleSettingsService;
    private final Evaluator evaluator;
    private final JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver;

    @SuppressFBWarnings("EI2")
    public ComponentRuleEnforcerImpl(
        ComponentRuleApprovalRouteResolver componentRuleApprovalRouteResolver,
        ComponentRuleService componentRuleService, Evaluator evaluator,
        ComponentRuleSettingsService componentRuleSettingsService,
        JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver) {

        this.componentRuleApprovalRouteResolver = componentRuleApprovalRouteResolver;
        this.componentRuleService = componentRuleService;
        this.evaluator = evaluator;
        this.componentRuleSettingsService = componentRuleSettingsService;
        this.jobPrincipalWorkspaceResolver = jobPrincipalWorkspaceResolver;
    }

    @Override
    @Audited(
        event = ComponentRuleAuditEvents.COMPONENT_RULE_MATCHED, mapper = ComponentRuleEnforcementAuditMapper.class,
        strict = false)
    public Decision enforceBeforeCall(ToolCall toolCall) {
        Long workspaceId;
        List<ComponentRule> componentRules;

        try {
            workspaceId = resolveWorkspaceId(toolCall);

            componentRules = componentRuleService.getEnabledComponentRules(toolCall.componentName(), workspaceId);
        } catch (RuntimeException exception) {
            log.error(
                "Could not look up the component rules for {}#{}; denying the call", toolCall.componentName(),
                toolCall.toolName(), exception);

            return new Decision.Block(
                "Tool '%s' of component '%s' was denied because its administrator rules could not be checked."
                    .formatted(toolCall.toolName(), toolCall.componentName()));
        }

        if (componentRules.isEmpty()) {
            return ALLOW;
        }

        List<MatchedComponentRule> matchingComponentRules = getMatchingComponentRules(
            toolCall, componentRules, RulePhase.BEFORE, buildEvaluationContext(toolCall, null));

        if (matchingComponentRules.isEmpty()) {
            return ALLOW;
        }

        ComponentRuleSettings componentRuleSettings = componentRuleSettingsService.getSettings(workspaceId);

        if (componentRuleSettings.observeMode()) {
            return new Decision.Allow(toRuleMatches(matchingComponentRules), true);
        }

        for (MatchedComponentRule matchedComponentRule : matchingComponentRules) {
            ComponentRule componentRule = matchedComponentRule.componentRule();

            if (componentRule.getRuleAction() == RuleAction.BLOCK) {
                return new Decision.Block(
                    "Tool '%s' of component '%s' was blocked by an administrator rule."
                        .formatted(toolCall.toolName(), toolCall.componentName()),
                    toRuleMatches(List.of(matchedComponentRule)));
            }
        }

        List<MatchedComponentRule> approvalComponentRules = filter(
            matchingComponentRules, RuleAction.REQUIRE_APPROVAL);

        if (!approvalComponentRules.isEmpty() && toolCall.approvedBy() == null) {
            List<RuleMatch> approvalRuleMatches = toRuleMatches(approvalComponentRules);

            String triggeredBy;

            try {
                triggeredBy = componentRuleApprovalRouteResolver.resolveTriggeredBy(toolCall.jobId());
            } catch (RuntimeException exception) {
                log.error(
                    "Could not look up who started job id={}; denying the call to {}#{}", toolCall.jobId(),
                    toolCall.componentName(), toolCall.toolName(), exception);

                return new Decision.Block(
                    ("Tool '%s' of component '%s' was denied because it requires approval and the person who started " +
                        "the run could not be checked.").formatted(toolCall.toolName(), toolCall.componentName()),
                    approvalRuleMatches);
            }

            List<ComponentRule> componentRulesRequiringApproval = approvalComponentRules.stream()
                .map(MatchedComponentRule::componentRule)
                .toList();

            List<Long> approvalRuleIds = approvalRuleMatches.stream()
                .map(RuleMatch::ruleId)
                .toList();

            Instant expiresAt = Instant.now()
                .plus(Duration.ofHours(componentRuleSettings.approvalExpiresInHours()));

            return new Decision.RequireApproval(
                approvalRuleIds, "Approve tool call: " + toolCall.toolCallName(),
                buildApprovalDescription(matchingComponentRules, toolCall), expiresAt, approvalRuleMatches,
                componentRuleApprovalRouteResolver.resolveApprovalChannels(componentRulesRequiringApproval),
                componentRuleApprovalRouteResolver.resolveApproverWorkspaceId(
                    componentRulesRequiringApproval, workspaceId),
                triggeredBy);
        }

        List<MatchedComponentRule> tagComponentRules = filter(matchingComponentRules, RuleAction.TAG);

        if (tagComponentRules.isEmpty()) {
            return ALLOW;
        }

        return new Decision.Allow(toRuleMatches(tagComponentRules), false);
    }

    @Override
    @Audited(
        event = ComponentRuleAuditEvents.COMPONENT_RULE_MATCHED, mapper = ComponentRuleEnforcementAuditMapper.class,
        strict = false)
    public List<RuleMatch> recordAfterCall(ToolCall toolCall, @Nullable Object output) {
        try {
            Long workspaceId = resolveWorkspaceId(toolCall);

            List<ComponentRule> componentRules = componentRuleService.getEnabledComponentRules(
                toolCall.componentName(), workspaceId);

            List<MatchedComponentRule> matchingComponentRules = getMatchingComponentRules(
                toolCall, componentRules, RulePhase.AFTER, buildEvaluationContext(toolCall, output));

            return toRuleMatches(matchingComponentRules);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not evaluate AFTER-phase rules for {}#{}", toolCall.componentName(), toolCall.toolName(),
                exception);

            return List.of();
        }
    }

    @Override
    @Audited(
        event = ComponentRuleAuditEvents.COMPONENT_RULE_APPROVAL_DECIDED,
        mapper = ComponentRuleEnforcementAuditMapper.class, strict = false)
    public void recordApprovalResolution(
        List<Long> ruleIds, ToolCall toolCall, boolean approved, @Nullable String approvedBy,
        @Nullable String rejectionReason) {
    }

    private @Nullable Long resolveWorkspaceId(ToolCall toolCall) {
        if (toolCall.workspaceId() != null) {
            return toolCall.workspaceId();
        }

        Long workspaceId = jobPrincipalWorkspaceResolver.resolve(toolCall.platformType(), toolCall.jobPrincipalId());

        if (workspaceId != null) {
            return workspaceId;
        }

        return jobPrincipalWorkspaceResolver.resolveByWorkflowId(toolCall.platformType(), toolCall.workflowId());
    }

    private List<MatchedComponentRule> getMatchingComponentRules(
        ToolCall toolCall, List<ComponentRule> componentRules, RulePhase rulePhase,
        Map<String, Object> evaluationContext) {

        List<MatchedComponentRule> matchingComponentRules = new ArrayList<>();

        for (ComponentRule componentRule : componentRules) {
            if (componentRule.getPhase() != rulePhase || !componentRule.appliesToTool(toolCall.toolName())) {
                continue;
            }

            MatchResult matchResult = matches(componentRule, evaluationContext);

            if (matchResult.matched()) {
                matchingComponentRules.add(new MatchedComponentRule(componentRule, matchResult.strictFallback()));
            }
        }

        return matchingComponentRules;
    }

    private MatchResult matches(ComponentRule componentRule, Map<String, Object> evaluationContext) {
        try {
            Map<String, ?> evaluated = evaluator.evaluate(
                Map.of(CONDITION_KEY, FORMULA_PREFIX + componentRule.getCondition()), evaluationContext, true);

            Object condition = evaluated.get(CONDITION_KEY);

            if (Boolean.TRUE.equals(condition)) {
                return MatchResult.MATCHED;
            }

            if (Boolean.FALSE.equals(condition)) {
                return MatchResult.NO_MATCH;
            }

            return componentRule.isStrict() ? MatchResult.STRICT_FALLBACK : MatchResult.NO_MATCH;
        } catch (RuntimeException exception) {
            log.warn(
                "Could not evaluate the condition of component rule id={}", componentRule.getId(), exception);

            return componentRule.isStrict() ? MatchResult.STRICT_FALLBACK : MatchResult.NO_MATCH;
        }
    }

    private static Map<String, Object> buildEvaluationContext(ToolCall toolCall, @Nullable Object output) {
        Map<String, Object> evaluationContext = new HashMap<>();

        evaluationContext.put("inputParameters", toolCall.inputParameters());
        evaluationContext.put("componentName", toolCall.componentName());
        evaluationContext.put("toolName", toolCall.toolName());
        evaluationContext.put("toolCallName", toolCall.toolCallName());
        evaluationContext.put("connectionId", toolCall.connectionId());

        if (output != null) {
            evaluationContext.put("output", output);
        }

        return evaluationContext;
    }

    private static String buildApprovalDescription(
        List<MatchedComponentRule> matchingComponentRules, ToolCall toolCall) {

        String reasons = matchingComponentRules.stream()
            .map(MatchedComponentRule::componentRule)
            .filter(componentRule -> componentRule.getRuleAction() == RuleAction.REQUIRE_APPROVAL)
            .map(ComponentRuleEnforcerImpl::describeReason)
            .collect(Collectors.joining("; "));

        return "Tool '%s' of component '%s' requires approval: %s"
            .formatted(toolCall.toolName(), toolCall.componentName(), reasons);
    }

    private static String describeReason(ComponentRule componentRule) {
        String description = componentRule.getDescription();

        if (StringUtils.isBlank(description)) {
            return componentRule.getCondition();
        }

        return description;
    }

    private static List<MatchedComponentRule> filter(
        List<MatchedComponentRule> matchedComponentRules, RuleAction ruleAction) {

        return matchedComponentRules.stream()
            .filter(matchedComponentRule -> matchedComponentRule.componentRule()
                .getRuleAction() == ruleAction)
            .toList();
    }

    private static List<RuleMatch> toRuleMatches(List<MatchedComponentRule> matchedComponentRules) {
        return matchedComponentRules.stream()
            .map(ComponentRuleEnforcerImpl::toRuleMatch)
            .toList();
    }

    private static RuleMatch toRuleMatch(MatchedComponentRule matchedComponentRule) {
        ComponentRule componentRule = matchedComponentRule.componentRule();

        RuleAction ruleAction = componentRule.getRuleAction();

        return new RuleMatch(
            Objects.requireNonNull(componentRule.getId()), ruleAction.name(), matchedComponentRule.strictFallback());
    }
}
