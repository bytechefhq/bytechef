/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.platform.component.rule.ComponentRuleErrorType;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ComponentRuleIntTestConfiguration.class, properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
public class ComponentRuleServiceIntTest {

    @Autowired
    private ComponentRuleRepository componentRuleRepository;

    @Autowired
    private ComponentRuleService componentRuleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long otherWorkspaceId;
    private long workspaceId;

    @BeforeEach
    public void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("rules workspace"));
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other rules workspace"));

        workspaceId = workspace.getId();
        otherWorkspaceId = otherWorkspace.getId();
    }

    @AfterEach
    public void afterEach() {
        componentRuleRepository.deleteAll();
        workspaceRepository.deleteAllById(List.of(workspaceId, otherWorkspaceId));
    }

    @Test
    public void testSaveRejectsBlockInAfterPhase() {
        ComponentRule componentRule = createComponentRule(RulePhase.AFTER, RuleAction.BLOCK, "output['ok'] == false");

        assertThatThrownBy(() -> componentRuleService.saveComponentRule(componentRule))
            .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                assertThat(configurationException.getMessage()).contains("AFTER");
                assertThat(configurationException.getEntityClass()).isEqualTo(ComponentRule.class);
                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ComponentRuleErrorType.BLOCK_AFTER_UNSUPPORTED.getErrorKey());
            });

        assertThat(componentRuleRepository.count()).isZero();
    }

    @Test
    public void testSaveRejectsRequireApprovalInAfterPhase() {
        ComponentRule componentRule = createComponentRule(RulePhase.AFTER, RuleAction.REQUIRE_APPROVAL, "true");

        assertThatThrownBy(() -> componentRuleService.saveComponentRule(componentRule))
            .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                assertThat(configurationException.getEntityClass()).isEqualTo(ComponentRule.class);
                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ComponentRuleErrorType.APPROVAL_AFTER_UNSUPPORTED.getErrorKey());
            });

        assertThat(componentRuleRepository.count()).isZero();
    }

    @Test
    public void testSaveRejectsAnInvalidCondition() {
        for (String condition : List.of(
            "inputParameters[[[", "inputParameters['channel'].startsWith('C05')",
            "frobnicate(inputParameters['channel'], 'C05')", " ")) {

            ComponentRule componentRule = createComponentRule(RulePhase.BEFORE, RuleAction.TAG, condition);

            assertThatThrownBy(() -> componentRuleService.saveComponentRule(componentRule))
                .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                    assertThat(configurationException.getMessage()).contains("condition");
                    assertThat(configurationException.getErrorKey())
                        .isEqualTo(ComponentRuleErrorType.INVALID_CONDITION.getErrorKey());
                });
        }

        assertThat(componentRuleRepository.count()).isZero();
    }

    @Test
    public void testSaveAcceptsAConditionOnNestedValues() {
        for (String condition : List.of(
            "inputParameters['payload']['channel'] == 'restricted'", "inputParameters.payload.channel == 'restricted'",
            "contains(inputParameters['recipients'][0]['email'], '@example.com')",
            "size(inputParameters['items']) > 10", "output['result']['count'] > 100")) {

            ComponentRule componentRule = componentRuleService.saveComponentRule(
                createComponentRule(RulePhase.BEFORE, RuleAction.TAG, condition));

            assertThat(componentRule.getCondition()).isEqualTo(condition);
        }
    }

    @Test
    public void testSaveStoresAValidRule() {
        ComponentRule savedComponentRule = componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.TAG, "contains(inputParameters['channel'], 'C05')"));

        ComponentRule reloadedComponentRule = componentRuleRepository.findById(savedComponentRule.getId())
            .orElseThrow();

        assertThat(reloadedComponentRule.getRuleAction()).isEqualTo(RuleAction.TAG);
        assertThat(reloadedComponentRule.getCondition()).isEqualTo("contains(inputParameters['channel'], 'C05')");

        componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.BLOCK, "inputParameters['recordId'] != null"));

        assertThat(componentRuleRepository.count()).isEqualTo(2);
    }

    @Test
    public void testSaveWithAnIdUpdatesThePersistedRuleInPlace() {
        ComponentRule savedComponentRule = componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.BLOCK, "true"));

        ComponentRule detachedComponentRule = createComponentRule(
            RulePhase.BEFORE, RuleAction.TAG, "contains(inputParameters['channel'], 'C05')");

        detachedComponentRule.setId(savedComponentRule.getId());
        detachedComponentRule.setDescription("Now a tag rule");
        detachedComponentRule.setEnabled(false);
        detachedComponentRule.setStrict(true);

        componentRuleService.saveComponentRule(detachedComponentRule);

        assertThat(componentRuleRepository.findAllByComponentName("slack")).hasSize(1);

        ComponentRule reloadedComponentRule = componentRuleRepository.findById(savedComponentRule.getId())
            .orElseThrow();

        assertThat(reloadedComponentRule.getRuleAction()).isEqualTo(RuleAction.TAG);
        assertThat(reloadedComponentRule.getCondition()).isEqualTo("contains(inputParameters['channel'], 'C05')");
        assertThat(reloadedComponentRule.getDescription()).isEqualTo("Now a tag rule");
        assertThat(reloadedComponentRule.isEnabled()).isFalse();
        assertThat(reloadedComponentRule.isStrict()).isTrue();
    }

    @Test
    public void testApprovalChannelsRoundTripAndAreReplacedOnUpdate() {
        ComponentRuleApprovalChannel slackApprovalChannel = new ComponentRuleApprovalChannel(
            "slack", 1, "approvalRequest", Map.of("channel", "C-ADMINS"), 3L);
        ComponentRuleApprovalChannel emailApprovalChannel = new ComponentRuleApprovalChannel(
            "email", 1, "approvalRequest", Map.of("to", List.of("admin@example.com")), null);

        ComponentRule componentRule = createComponentRule(RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        componentRule.setApprovalChannels(List.of(slackApprovalChannel, emailApprovalChannel));

        ComponentRule savedComponentRule = componentRuleService.saveComponentRule(componentRule);

        assertThat(componentRuleService.getComponentRule(savedComponentRule.getId()))
            .extracting(ComponentRule::getApprovalChannels)
            .isEqualTo(List.of(slackApprovalChannel, emailApprovalChannel));

        ComponentRule detachedComponentRule = createComponentRule(
            RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        detachedComponentRule.setId(savedComponentRule.getId());
        detachedComponentRule.setApprovalChannels(List.of(emailApprovalChannel));

        componentRuleService.saveComponentRule(detachedComponentRule);

        assertThat(componentRuleService.getComponentRule(savedComponentRule.getId()))
            .extracting(ComponentRule::getApprovalChannels)
            .isEqualTo(List.of(emailApprovalChannel));
    }

    @Test
    public void testSaveRejectsAnApprovalChannelThatCannotCarryARuleApproval() {
        for (String componentName : List.of("chat", "approvalTask", " ")) {
            ComponentRule componentRule = createComponentRule(RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

            componentRule.setApprovalChannels(
                List.of(new ComponentRuleApprovalChannel(componentName, 1, "approvalRequest", Map.of(), null)));

            assertThatThrownBy(() -> componentRuleService.saveComponentRule(componentRule))
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    configurationException -> assertThat(configurationException.getErrorKey())
                        .isEqualTo(ComponentRuleErrorType.INVALID_APPROVAL_CHANNEL.getErrorKey()));
        }

        assertThat(componentRuleRepository.count()).isZero();
    }

    @Test
    public void testSaveWithAnUnknownIdThrowsRatherThanInserting() {
        ComponentRule componentRule = createComponentRule(RulePhase.BEFORE, RuleAction.TAG, "true");

        componentRule.setId(999_999L);

        assertThatThrownBy(() -> componentRuleService.saveComponentRule(componentRule))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ComponentRuleErrorType.COMPONENT_RULE_NOT_FOUND.getErrorKey()));

        assertThat(componentRuleRepository.count()).isZero();
    }

    @Test
    public void testGetEnabledComponentRulesReturnsTheWorkspacesRulesAndTheTenantWideOnes() {
        ComponentRule tenantWideComponentRule = componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.TAG, "true"));
        ComponentRule workspaceComponentRule = componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.BLOCK, "true", workspaceId));

        componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.BLOCK, "true", otherWorkspaceId));

        assertThat(componentRuleService.getEnabledComponentRules("slack", workspaceId))
            .extracting(ComponentRule::getId)
            .containsExactlyInAnyOrder(tenantWideComponentRule.getId(), workspaceComponentRule.getId());
        assertThat(componentRuleService.getEnabledComponentRules("slack", null))
            .extracting(ComponentRule::getId)
            .containsExactly(tenantWideComponentRule.getId());
    }

    @Test
    public void testGetComponentRuleReturnsTheStoredRule() {
        ComponentRule savedComponentRule = componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.BLOCK, "true"));

        assertThat(componentRuleService.getComponentRule(savedComponentRule.getId()))
            .extracting(ComponentRule::getId, ComponentRule::getRuleAction)
            .containsExactly(savedComponentRule.getId(), RuleAction.BLOCK);
    }

    @Test
    public void testGetComponentRuleThrowsWhenTheIdDoesNotExist() {
        assertThatThrownBy(() -> componentRuleService.getComponentRule(999_999L))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ComponentRuleErrorType.COMPONENT_RULE_NOT_FOUND.getErrorKey()));
    }

    @Test
    public void testDeleteComponentRuleRemovesTheRow() {
        ComponentRule savedComponentRule = componentRuleService.saveComponentRule(
            createComponentRule(RulePhase.BEFORE, RuleAction.BLOCK, "true"));

        componentRuleService.deleteComponentRule(savedComponentRule.getId());

        assertThat(componentRuleRepository.findById(savedComponentRule.getId())).isEmpty();
    }

    @Test
    public void testTheRuleLookupAndTheWorkspaceCascadeAreIndexed() {
        List<String> indexDefinitions = jdbcTemplate.queryForList(
            "SELECT indexdef FROM pg_indexes WHERE tablename = 'component_rule'", String.class);

        assertThat(indexDefinitions)
            .anyMatch(indexDefinition -> indexDefinition.endsWith("(component_name, workspace_id)"))
            .anyMatch(indexDefinition -> indexDefinition.endsWith("(workspace_id)"));
    }

    private static ComponentRule createComponentRule(RulePhase rulePhase, RuleAction ruleAction, String condition) {
        return createComponentRule(rulePhase, ruleAction, condition, null);
    }

    private static ComponentRule createComponentRule(
        RulePhase rulePhase, RuleAction ruleAction, String condition, @Nullable Long workspaceId) {

        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setPhase(rulePhase);
        componentRule.setRuleAction(ruleAction);
        componentRule.setCondition(condition);
        componentRule.setEnabled(true);
        componentRule.setWorkspaceId(workspaceId);

        return componentRule;
    }
}
