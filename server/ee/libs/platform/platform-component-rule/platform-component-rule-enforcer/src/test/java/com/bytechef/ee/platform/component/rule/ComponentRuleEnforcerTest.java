/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.ee.platform.component.rule.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.ComponentRule.RulePhase;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.RuleMatch;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ComponentRuleEnforcerTest {

    private static final ToolCall SEND_MESSAGE_TO_C05 = new ToolCall(
        "slack", "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A", "text", "hello"), 3L, 42L, 7L,
        null, null, null);

    private final ComponentRuleService componentRuleService = mock(ComponentRuleService.class);
    private final ComponentRuleSettingsService componentRuleSettingsService = mock(ComponentRuleSettingsService.class);
    private final JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver = mock(
        JobPrincipalWorkspaceResolver.class);
    private final Evaluator evaluator = SpelEvaluator.builder()
        .build();
    private final ComponentRuleEnforcerImpl componentRuleEnforcer = new ComponentRuleEnforcerImpl(
        componentRuleService, evaluator, componentRuleSettingsService,
        jobPrincipalWorkspaceResolver);

    @BeforeEach
    void setUp() {
        when(componentRuleSettingsService.getSettings(any())).thenReturn(ComponentRuleSettings.DEFAULT);

        when(jobPrincipalWorkspaceResolver.resolve(any(), any())).thenReturn(null);
    }

    @Test
    void testNoRulesAllows() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(List.of());

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    void testMatchingBeforeBlockRuleReturnsABlockDecision() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK,
                    "inputParameters['channel'] == 'C05QG7RF30A'")));

        Decision decision = componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05);

        assertThat(decision).isInstanceOfSatisfying(
            Decision.Block.class, block -> assertThat(block.reason()).contains("blocked by an administrator rule"));
        assertThat(decision.ruleMatches()).containsExactly(new RuleMatch(1L, "BLOCK", false));
    }

    @Test
    void testNonMatchingBeforeBlockRuleAllowsTheCall() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK,
                    "inputParameters['channel'] == 'C99NOMATCH'")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    void testMatchingBeforeTagRuleAllowsTheCallAndReportsTheRule() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    2L, "sendMessage", RulePhase.BEFORE, RuleAction.TAG,
                    "contains(inputParameters['channel'], 'C05')")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow(List.of(new RuleMatch(2L, "TAG", false)), false));
    }

    @Test
    void testBlockWinsOverTagOnTheSameCall() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(2L, "sendMessage", RulePhase.BEFORE, RuleAction.TAG, "true"),
                createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        Decision decision = componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05);

        assertThat(decision).isInstanceOf(Decision.Block.class);
        assertThat(decision.ruleMatches()).containsExactly(new RuleMatch(1L, "BLOCK", false));
    }

    @Test
    void testNullToolNameRuleAppliesToEveryTool() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(3L, null, RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    void testRuleScopedToAnotherToolDoesNotFire() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(4L, "deleteMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    void testToolCallNameIsAvailableInTheConditionContext() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    13L, null, RulePhase.BEFORE, RuleAction.BLOCK, "toolCallName == 'SLACK_SEND_MESSAGE'")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    void testAfterRuleSeesOutputInItsContext() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    5L, "sendMessage", RulePhase.AFTER, RuleAction.TAG, "output['ok'] == false")));

        assertThat(componentRuleEnforcer.recordAfterCall(SEND_MESSAGE_TO_C05, Map.of("ok", false)))
            .containsExactly(new RuleMatch(5L, "TAG", false));
    }

    @Test
    void testOutputIsNotAvailableInTheBeforePhase() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    11L, "sendMessage", RulePhase.BEFORE, RuleAction.TAG, "output['ok'] == false")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    void testBeforeRuleIsNotEvaluatedInTheAfterPhase() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(6L, "sendMessage", RulePhase.BEFORE, RuleAction.TAG, "true")));

        assertThat(componentRuleEnforcer.recordAfterCall(SEND_MESSAGE_TO_C05, Map.of())).isEmpty();
    }

    @Test
    void testAfterPhaseNeverThrows() {
        when(componentRuleService.getEnabledComponentRules("slack", null))
            .thenThrow(new IllegalStateException("database is down"));

        assertThatCode(() -> assertThat(componentRuleEnforcer.recordAfterCall(SEND_MESSAGE_TO_C05, Map.of())).isEmpty())
            .doesNotThrowAnyException();
    }

    @Test
    void testUnresolvableConditionDoesNotBlock() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    7L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "missingRoot['whatever'] == 1")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    void testMatchingApprovalRuleReturnsEveryMatchingRuleId() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true"),
                createComponentRule(2L, null, RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true")));

        Decision decision = componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05);

        assertThat(decision).isInstanceOfSatisfying(
            Decision.RequireApproval.class,
            requireApproval -> assertThat(requireApproval.ruleIds()).containsExactlyInAnyOrder(1L, 2L));
        assertThat(decision.ruleMatches())
            .containsExactlyInAnyOrder(
                new RuleMatch(1L, "REQUIRE_APPROVAL", false), new RuleMatch(2L, "REQUIRE_APPROVAL", false));
    }

    @Test
    void testBlockWinsOverApproval() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true"),
                createComponentRule(2L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    void testAnApprovedCallDoesNotRaiseTheApprovalAgain() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true")));

        ToolCall approvedToolCall = new ToolCall(
            "slack", "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, 42L, 7L, "@jane",
            null, null);

        assertThat(componentRuleEnforcer.checkBeforeCall(approvedToolCall)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    void testAnApprovedCallStillBlocks() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        ToolCall approvedToolCall = new ToolCall(
            "slack", "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, 42L, 7L, "@jane",
            null, null);

        assertThat(componentRuleEnforcer.checkBeforeCall(approvedToolCall)).isInstanceOf(Decision.Block.class);
    }

    @Test
    void testObserveModeAllowsAndReportsAWouldBeBlock() {
        when(componentRuleSettingsService.getSettings(null)).thenReturn(new ComponentRuleSettings(true, 1440));
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow(List.of(new RuleMatch(1L, "BLOCK", false)), true));
    }

    @Test
    void testObserveModeNeverRaisesAnApproval() {
        when(componentRuleSettingsService.getSettings(null)).thenReturn(new ComponentRuleSettings(true, 1440));
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow(List.of(new RuleMatch(1L, "REQUIRE_APPROVAL", false)), true));
    }

    @Test
    void testAStrictRuleFiresWhenItsConditionCannotBeResolved() {
        ComponentRule componentRule = createComponentRule(
            7L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "missingRoot['whatever'] == 1");

        componentRule.setStrict(true);

        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(List.of(componentRule));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    void testAStrictFallbackIsMarkedOnTheRuleMatch() {
        ComponentRule componentRule = createComponentRule(
            8L, "sendMessage", RulePhase.BEFORE, RuleAction.TAG, "missingRoot['whatever'] == 1");

        componentRule.setStrict(true);

        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(List.of(componentRule));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow(List.of(new RuleMatch(8L, "TAG", true)), false));
    }

    @Test
    void testANonStrictRuleStillFailsOpen() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(
                createComponentRule(
                    9L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "missingRoot['whatever'] == 1")));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    void testAStrictRuleWithALegitimatelyFalseConditionDoesNotFire() {
        ComponentRule componentRule = createComponentRule(
            10L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "inputParameters['channel'] == 'C99NOMATCH'");

        componentRule.setStrict(true);

        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(List.of(componentRule));

        assertThat(componentRuleEnforcer.checkBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    void testRulesAreFetchedForTheResolvedWorkspace() {
        when(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, 5L)).thenReturn(42L);
        when(componentRuleService.getEnabledComponentRules("slack", 42L)).thenReturn(
            List.of(createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        assertThat(componentRuleEnforcer.checkBeforeCall(inWorkspace(5L))).isInstanceOf(Decision.Block.class);
    }

    @Test
    void testAnUnresolvableWorkspaceStillEvaluatesTenantWideRules() {
        when(jobPrincipalWorkspaceResolver.resolve(any(), any())).thenReturn(null);
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(
            List.of(createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));

        assertThat(componentRuleEnforcer.checkBeforeCall(inWorkspace(5L))).isInstanceOf(Decision.Block.class);
    }

    @Test
    void testRulesAreFetchedPerWorkspace() {
        when(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, 5L)).thenReturn(42L);
        when(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, 6L)).thenReturn(99L);
        when(componentRuleService.getEnabledComponentRules("slack", 42L)).thenReturn(
            List.of(createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true")));
        when(componentRuleService.getEnabledComponentRules("slack", 99L)).thenReturn(List.of());

        assertThat(componentRuleEnforcer.checkBeforeCall(inWorkspace(5L))).isInstanceOf(Decision.Block.class);
        assertThat(componentRuleEnforcer.checkBeforeCall(inWorkspace(6L))).isInstanceOf(Decision.Allow.class);
    }

    @Test
    void testObserveModeInOneWorkspaceDoesNotSuppressEnforcementInAnother() {
        long observingWorkspaceId = 201L;
        long enforcingWorkspaceId = 202L;

        when(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, 11L)).thenReturn(observingWorkspaceId);
        when(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, 12L)).thenReturn(enforcingWorkspaceId);

        ComponentRule blockingRule = createComponentRule(1L, "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        when(componentRuleService.getEnabledComponentRules("slack", observingWorkspaceId))
            .thenReturn(List.of(blockingRule));
        when(componentRuleService.getEnabledComponentRules("slack", enforcingWorkspaceId))
            .thenReturn(List.of(blockingRule));

        when(componentRuleSettingsService.getSettings(observingWorkspaceId))
            .thenReturn(new ComponentRuleSettings(true, 1440));
        when(componentRuleSettingsService.getSettings(enforcingWorkspaceId))
            .thenReturn(new ComponentRuleSettings(false, 1440));

        assertThat(componentRuleEnforcer.checkBeforeCall(inWorkspace(11L))).isInstanceOf(Decision.Allow.class);
        assertThat(componentRuleEnforcer.checkBeforeCall(inWorkspace(12L))).isInstanceOf(Decision.Block.class);
    }

    private static ToolCall inWorkspace(long jobPrincipalId) {
        return new ToolCall(
            "slack", "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, 42L, null, null,
            jobPrincipalId, PlatformType.AUTOMATION);
    }

    private static ComponentRule createComponentRule(
        long id, String toolName, RulePhase rulePhase, RuleAction ruleAction, String condition) {

        ComponentRule componentRule = new ComponentRule();

        componentRule.setId(id);
        componentRule.setComponentName("slack");
        componentRule.setToolName(toolName);
        componentRule.setPhase(rulePhase);
        componentRule.setRuleAction(ruleAction);
        componentRule.setCondition(condition);
        componentRule.setEnabled(true);

        return componentRule;
    }
}
