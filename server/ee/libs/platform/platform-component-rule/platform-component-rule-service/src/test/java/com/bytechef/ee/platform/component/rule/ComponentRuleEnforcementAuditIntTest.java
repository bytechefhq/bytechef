/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.component.rule.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditEvents;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleAuditIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ComponentRuleIntTestConfiguration.class,
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee"
    })
@Import({
    ComponentRuleAuditIntTestConfiguration.class,
    PostgreSQLContainerConfiguration.class
})
public class ComponentRuleEnforcementAuditIntTest {

    private static final ToolCall TOOL_CALL = new ToolCall(
        "slack", "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A", "text", "hello"), 3L, 42L, 7L,
        null, null, PlatformType.AUTOMATION);

    @Autowired
    private ComponentRuleEnforcer componentRuleEnforcer;

    @Autowired
    private ComponentRuleRepository componentRuleRepository;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @BeforeEach
    public void beforeEach() {
        persistenceAuditEventRepository.deleteAll();
    }

    @AfterEach
    public void afterEach() {
        componentRuleRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    public void testCheckBeforeCallRecordsABlockedCall() {
        ComponentRule componentRule = saveComponentRule(RulePhase.BEFORE, RuleAction.BLOCK);

        assertThat(componentRuleEnforcer.checkBeforeCall(TOOL_CALL)).isInstanceOf(Decision.Block.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_MATCHED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("SYSTEM");
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("phase", "BEFORE")
            .containsEntry("outcome", "BLOCKED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()))
            .containsEntry("componentName", "slack")
            .containsEntry("toolName", "sendMessage")
            .containsEntry("toolCallName", "SLACK_SEND_MESSAGE")
            .containsEntry("jobId", "42")
            .containsEntry("taskExecutionId", "7")
            .doesNotContainKeys(
                "inputParameters", "channel", "text", "wouldHave", "strictFallbackRuleIds", "captureError",
                "dataError", "mapperError");
    }

    @Test
    public void testCheckBeforeCallRecordsEveryApprovalRuleInOneEntry() {
        ComponentRule firstComponentRule = saveComponentRule(RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL);
        ComponentRule secondComponentRule = saveComponentRule(RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL);

        assertThat(componentRuleEnforcer.checkBeforeCall(TOOL_CALL)).isInstanceOf(Decision.RequireApproval.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        Map<String, String> data = persistentAuditEvent.getData();

        assertThat(data).containsEntry("outcome", "APPROVAL_REQUESTED");

        String ruleIds = data.get("ruleIds");

        assertThat(ruleIds.split(","))
            .containsExactlyInAnyOrder(
                String.valueOf(firstComponentRule.getId()), String.valueOf(secondComponentRule.getId()));
    }

    @Test
    public void testCheckBeforeCallRecordsATaggedCall() {
        ComponentRule componentRule = saveComponentRule(RulePhase.BEFORE, RuleAction.TAG);

        assertThat(componentRuleEnforcer.checkBeforeCall(TOOL_CALL)).isInstanceOf(Decision.Allow.class);

        assertThat(findSingleEvent().getData())
            .containsEntry("outcome", "TAGGED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()));
    }

    @Test
    public void testCheckBeforeCallRecordsNothingWhenNoRuleMatches() {
        ComponentRule componentRule = createComponentRule(RulePhase.BEFORE, RuleAction.BLOCK);

        componentRule.setCondition("inputParameters['channel'] == 'C99NOMATCH'");

        componentRuleRepository.save(componentRule);

        assertThat(componentRuleEnforcer.checkBeforeCall(TOOL_CALL)).isEqualTo(new Decision.Allow());

        assertThat(findEvents()).isEmpty();
    }

    @Test
    public void testRecordAfterCallRecordsATaggedOutput() {
        ComponentRule componentRule = saveComponentRule(RulePhase.AFTER, RuleAction.TAG);

        componentRuleEnforcer.recordAfterCall(TOOL_CALL, Map.of("ok", true));

        assertThat(findSingleEvent().getData())
            .containsEntry("phase", "AFTER")
            .containsEntry("outcome", "TAGGED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()))
            .doesNotContainKeys("output", "ok");
    }

    @Test
    public void testRecordApprovalResolutionRecordsTheDecision() {
        componentRuleEnforcer.recordApprovalResolution(List.of(1L, 2L), TOOL_CALL, false, "jane");

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_APPROVAL_DECIDED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("decision", "REJECTED")
            .containsEntry("ruleIds", "1,2")
            .containsEntry("approvedBy", "jane")
            .containsEntry("toolCallName", "SLACK_SEND_MESSAGE");
    }

    private List<PersistentAuditEvent> findEvents() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        return page.getContent();
    }

    private PersistentAuditEvent findSingleEvent() {
        List<PersistentAuditEvent> persistentAuditEvents = findEvents();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    private ComponentRule saveComponentRule(RulePhase rulePhase, RuleAction ruleAction) {
        return componentRuleRepository.save(createComponentRule(rulePhase, ruleAction));
    }

    private static ComponentRule createComponentRule(RulePhase rulePhase, RuleAction ruleAction) {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setPhase(rulePhase);
        componentRule.setRuleAction(ruleAction);
        componentRule.setCondition("true");

        return componentRule;
    }
}
