/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ComponentRuleIntTestConfiguration.class, properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
public class ComponentRuleRepositoryIntTest {

    @Autowired
    private ComponentRuleRepository componentRuleRepository;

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
    void testInsertRoundTripsEveryColumn() {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setPhase(RulePhase.AFTER);
        componentRule.setRuleAction(RuleAction.TAG);
        componentRule.setCondition("output['ok'] == false");
        componentRule.setDescription("Flag failed sends");
        componentRule.setEnabled(true);
        componentRule.setStrict(true);

        ComponentRule savedComponentRule = componentRuleRepository.save(componentRule);

        assertThat(savedComponentRule.getId()).isNotNull();

        ComponentRule reloadedComponentRule = componentRuleRepository.findById(savedComponentRule.getId())
            .orElseThrow();

        assertThat(reloadedComponentRule.getComponentName()).isEqualTo("slack");
        assertThat(reloadedComponentRule.getToolName()).isEqualTo("sendMessage");
        assertThat(reloadedComponentRule.getPhase()).isEqualTo(RulePhase.AFTER);
        assertThat(reloadedComponentRule.getRuleAction()).isEqualTo(RuleAction.TAG);
        assertThat(reloadedComponentRule.getCondition()).isEqualTo("output['ok'] == false");
        assertThat(reloadedComponentRule.getDescription()).isEqualTo("Flag failed sends");
        assertThat(reloadedComponentRule.isEnabled()).isTrue();
        assertThat(reloadedComponentRule.isStrict()).isTrue();
        assertThat(reloadedComponentRule.getId()).isEqualTo(savedComponentRule.getId());
    }

    @Test
    void testFindAllEnabledForWorkspaceReturnsTheWorkspacesRulesAndTheTenantWideOnesOnly() {
        componentRuleRepository.save(createRule("sendMessage", null, true));
        componentRuleRepository.save(createRule("deleteMessage", workspaceId, true));
        componentRuleRepository.save(createRule("archiveMessage", otherWorkspaceId, true));

        List<ComponentRule> componentRules = componentRuleRepository.findAllEnabledForWorkspace("slack", workspaceId);

        assertThat(componentRules)
            .extracting(ComponentRule::getToolName)
            .containsExactlyInAnyOrder("sendMessage", "deleteMessage");
    }

    @Test
    void testFindAllEnabledForWorkspaceExcludesDisabledRows() {
        componentRuleRepository.save(createRule("sendMessage", null, true));
        componentRuleRepository.save(createRule("deleteMessage", workspaceId, false));

        List<ComponentRule> componentRules = componentRuleRepository.findAllEnabledForWorkspace("slack", workspaceId);

        assertThat(componentRules)
            .extracting(ComponentRule::getToolName)
            .containsExactly("sendMessage");
    }

    @Test
    void testDeletingAWorkspaceDeletesItsRulesOnly() {
        ComponentRule tenantWideComponentRule = componentRuleRepository.save(createRule("sendMessage", null, true));
        ComponentRule otherComponentRule = componentRuleRepository.save(
            createRule("archiveMessage", otherWorkspaceId, true));

        componentRuleRepository.save(createRule("deleteMessage", workspaceId, true));

        workspaceRepository.deleteById(workspaceId);

        assertThat(componentRuleRepository.findAll())
            .extracting(ComponentRule::getId)
            .containsExactlyInAnyOrder(tenantWideComponentRule.getId(), otherComponentRule.getId());
    }

    @Test
    void testARuleCannotBeSavedForAWorkspaceThatDoesNotExist() {
        assertThatThrownBy(() -> componentRuleRepository.save(createRule("sendMessage", 999_999L, true)))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("fk_component_rule_workspace");

        assertThat(componentRuleRepository.count()).isZero();
    }

    private static ComponentRule createRule(String toolName, Long workspaceId, boolean enabled) {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setToolName(toolName);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(RuleAction.TAG);
        componentRule.setCondition("true");
        componentRule.setEnabled(enabled);
        componentRule.setWorkspaceId(workspaceId);

        return componentRule;
    }
}
