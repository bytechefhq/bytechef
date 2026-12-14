/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditEvents;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleAuditIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.security.constant.AuthorityConstants;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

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
public class ComponentRuleFacadeAuditIntTest {

    @Autowired
    private ComponentRuleFacade componentRuleFacade;

    @Autowired
    private ComponentRuleRepository componentRuleRepository;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long workspaceId;

    @BeforeEach
    public void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        Workspace workspace = workspaceRepository.save(new Workspace("audited rules workspace"));

        workspaceId = workspace.getId();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "alice", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        componentRuleRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
        propertyRepository.deleteAll();
        workspaceRepository.deleteById(workspaceId);
    }

    @Test
    public void testSaveComponentRuleRecordsTheCreatedRule() {
        ComponentRule componentRule = componentRuleFacade.saveComponentRule(
            createComponentRule(ComponentRule.RulePhase.BEFORE, ComponentRule.RuleAction.BLOCK));

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_CHANGED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "created")
            .containsEntry("ruleId", String.valueOf(componentRule.getId()))
            .containsEntry("componentName", "slack")
            .containsEntry("toolName", "sendMessage")
            .containsEntry("workspaceId", String.valueOf(workspaceId))
            .containsEntry("phase", "BEFORE")
            .containsEntry("ruleAction", "BLOCK")
            .containsEntry("enabled", "true")
            .containsEntry("strict", "false")
            .doesNotContainKeys("condition", "description", "captureError", "dataError", "mapperError");
    }

    @Test
    public void testSaveComponentRuleRecordsTheApprovalChannelsWithoutTheirSettings() {
        ComponentRule componentRule = createComponentRule(
            ComponentRule.RulePhase.BEFORE, ComponentRule.RuleAction.REQUIRE_APPROVAL);

        componentRule.setApprovalChannels(
            List.of(
                new ComponentRuleApprovalChannel(
                    "slack", 1, "approvalRequest", Map.of("channel", "C-ADMINS"), null)));

        componentRuleFacade.saveComponentRule(componentRule);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getData())
            .containsEntry("approvalChannels", "slack/approvalRequest")
            .doesNotContainValue("C-ADMINS");
    }

    @Test
    public void testSaveComponentRuleRecordsTheUpdatedRule() {
        ComponentRule componentRule = componentRuleRepository.save(
            createComponentRule(ComponentRule.RulePhase.BEFORE, ComponentRule.RuleAction.BLOCK));

        componentRule.setRuleAction(ComponentRule.RuleAction.TAG);
        componentRule.setEnabled(false);

        componentRuleFacade.saveComponentRule(componentRule);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "updated")
            .containsEntry("ruleId", String.valueOf(componentRule.getId()))
            .containsEntry("ruleAction", "TAG")
            .containsEntry("enabled", "false")
            .doesNotContainKeys("captureError", "dataError", "mapperError");
    }

    @Test
    public void testSaveComponentRuleRecordsARejectedRule() {
        assertThatThrownBy(() -> componentRuleFacade.saveComponentRule(
            createComponentRule(ComponentRule.RulePhase.AFTER, ComponentRule.RuleAction.BLOCK)))
                .isInstanceOf(ConfigurationException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("action", "created")
            .containsEntry("componentName", "slack")
            .containsEntry("phase", "AFTER")
            .containsEntry("ruleAction", "BLOCK")
            .doesNotContainKey("ruleId");
    }

    @Test
    public void testDeleteComponentRuleRecordsTheDeletedRule() {
        ComponentRule componentRule = componentRuleRepository.save(
            createComponentRule(ComponentRule.RulePhase.BEFORE, ComponentRule.RuleAction.REQUIRE_APPROVAL));

        componentRuleFacade.deleteComponentRule(componentRule.getId());

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "deleted")
            .containsEntry("ruleId", String.valueOf(componentRule.getId()))
            .containsEntry("componentName", "slack")
            .containsEntry("toolName", "sendMessage")
            .containsEntry("ruleAction", "REQUIRE_APPROVAL")
            .doesNotContainKeys("captureError", "dataError", "mapperError");
    }

    @Test
    public void testDeleteComponentRuleOfAMissingRuleRecordsOnlyItsId() {
        componentRuleFacade.deleteComponentRule(999_999L);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "deleted")
            .containsEntry("ruleId", "999999")
            .doesNotContainKeys("componentName", "captureError", "dataError", "mapperError");
    }

    @Test
    public void testSaveSettingsRecordsThePlatformSettings() {
        componentRuleFacade.saveSettings(new ComponentRuleSettings(true, 48), null);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_SETTINGS_UPDATED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("scope", "platform")
            .containsEntry("action", "updated")
            .containsEntry("observeMode", "true")
            .containsEntry("approvalExpiresInHours", "48")
            .doesNotContainKeys("workspaceId", "captureError", "dataError", "mapperError");
    }

    @Test
    public void testSaveSettingsRecordsTheWorkspaceSettings() {
        componentRuleFacade.saveSettings(new ComponentRuleSettings(false, 24), workspaceId);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("scope", "workspace")
            .containsEntry("workspaceId", String.valueOf(workspaceId))
            .containsEntry("observeMode", "false")
            .containsEntry("approvalExpiresInHours", "24")
            .doesNotContainKeys("captureError", "dataError", "mapperError");
    }

    @Test
    public void testResetSettingsRecordsTheResetWorkspace() {
        componentRuleFacade.resetSettings(workspaceId);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_SETTINGS_UPDATED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("action", "reset")
            .containsEntry("scope", "workspace")
            .containsEntry("workspaceId", String.valueOf(workspaceId))
            .doesNotContainKeys("observeMode", "approvalExpiresInHours", "captureError", "dataError", "mapperError");
    }

    private PersistentAuditEvent findSingleEvent() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    private ComponentRule createComponentRule(
        ComponentRule.RulePhase rulePhase, ComponentRule.RuleAction ruleAction) {

        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setWorkspaceId(workspaceId);
        componentRule.setPhase(rulePhase);
        componentRule.setRuleAction(ruleAction);
        componentRule.setCondition("true");
        componentRule.setDescription("Block Slack messages");

        return componentRule;
    }
}
