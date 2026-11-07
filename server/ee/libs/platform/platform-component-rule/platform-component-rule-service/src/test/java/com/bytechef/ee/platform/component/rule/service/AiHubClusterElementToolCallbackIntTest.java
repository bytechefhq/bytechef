/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.ee.ai.hub.tool.ClusterElementToolCallback;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditEvents;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleAuditIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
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
    CacheConfiguration.class, ComponentRuleAuditIntTestConfiguration.class, PostgreSQLContainerConfiguration.class
})
public class AiHubClusterElementToolCallbackIntTest {

    private static final String COMPONENT_NAME = "slack";
    private static final long ENVIRONMENT_ID = 1L;
    private static final String RESTRICTED_CHANNEL_INPUT = "{\"channel\": \"C05QG7RF30A\", \"text\": \"hello\"}";
    private static final String TOOL_CALL_NAME = "slack_sendMessage";
    private static final String TOOL_NAME = "sendMessage";

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private ComponentRuleEnforcer componentRuleEnforcer;

    @Autowired
    private ComponentRuleRepository componentRuleRepository;

    @Autowired
    private ComponentRuleService componentRuleService;

    @Autowired
    private ComponentRuleSettingsService componentRuleSettingsService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(
        ClusterElementDefinitionFacade.class);
    private long otherWorkspaceId;
    private long workspaceId;

    @BeforeEach
    public void beforeEach() {
        for (String cacheName : cacheManager.getCacheNames()) {
            Cache cache = cacheManager.getCache(cacheName);

            if (cache != null) {
                cache.clear();
            }
        }

        persistenceAuditEventRepository.deleteAll();

        Workspace workspace = workspaceRepository.save(new Workspace("ai hub workspace"));
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other ai hub workspace"));

        workspaceId = workspace.getId();
        otherWorkspaceId = otherWorkspace.getId();

        when(clusterElementDefinitionFacade.executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any()))
                .thenReturn(Map.of("ok", true));
    }

    @AfterEach
    public void afterEach() {
        componentRuleRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
        workspaceRepository.deleteAllById(List.of(workspaceId, otherWorkspaceId));
        propertyRepository.deleteAll();
    }

    @Test
    public void testNoRuleRunsTheTool() {
        String result = createToolCallback().call(RESTRICTED_CHANNEL_INPUT, toolContext(workspaceId));

        assertThat(result).isEqualTo("{\"ok\":true}");
        verify(clusterElementDefinitionFacade).executeTool(
            COMPONENT_NAME, 1, TOOL_NAME, Map.of("channel", "C05QG7RF30A", "text", "hello"), null, ENVIRONMENT_ID,
            PlatformType.AUTOMATION);
    }

    @Test
    public void testABlockingRuleDeniesTheCallWithoutRunningTheToolAndIsAudited() {
        ComponentRule componentRule = saveComponentRule(
            RuleAction.BLOCK, "inputParameters['channel'] == 'C05QG7RF30A'", null);

        String result = createToolCallback().call(RESTRICTED_CHANNEL_INPUT, toolContext(workspaceId));

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("blocked by an administrator rule");
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any());

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_MATCHED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("outcome", "BLOCKED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()))
            .containsEntry("toolCallName", TOOL_CALL_NAME)
            .containsEntry("workspaceId", String.valueOf(workspaceId));
    }

    @Test
    public void testARequireApprovalRuleDeniesTheCallBecauseTheChatCannotPause() {
        saveComponentRule(RuleAction.REQUIRE_APPROVAL, "true", null);

        String result = createToolCallback().call(RESTRICTED_CHANNEL_INPUT, toolContext(workspaceId));

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("requires approval")
            .contains("cannot pause for an approval");
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any());
    }

    @Test
    public void testObserveModeRunsTheToolAndRecordsTheRuleItWouldHaveApplied() {
        saveComponentRule(RuleAction.BLOCK, "true", null);

        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 24), workspaceId);

        String result = createToolCallback().call(RESTRICTED_CHANNEL_INPUT, toolContext(workspaceId));

        assertThat(result).isEqualTo("{\"ok\":true}");
        assertThat(findSingleEvent().getData())
            .containsEntry("outcome", "OBSERVED")
            .containsEntry("wouldHave", "BLOCK");
    }

    @Test
    public void testARuleScopedToTheChatsWorkspaceAppliesAndOneScopedToAnotherWorkspaceDoesNot() {
        saveComponentRule(RuleAction.BLOCK, "true", otherWorkspaceId);

        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, toolContext(workspaceId)))
            .isEqualTo("{\"ok\":true}");
        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, toolContext(otherWorkspaceId)))
            .contains("\"blocked\":true");
    }

    private ClusterElementToolCallback createToolCallback() {
        ConnectionDefinitionService connectionDefinitionService = mock(ConnectionDefinitionService.class);

        when(connectionDefinitionService.getConnectionDefinition(COMPONENT_NAME, 1))
            .thenThrow(new NoSuchElementException("no connection"));

        return new ClusterElementToolCallback(
            TOOL_CALL_NAME, "Send a Slack message", COMPONENT_NAME, 1, TOOL_NAME,
            mock(ClusterElementDefinitionService.class), clusterElementDefinitionFacade, connectionDefinitionService,
            mock(AgentConnectionLister.class), List.of(componentRuleEnforcer));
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

    private ComponentRule saveComponentRule(
        RuleAction ruleAction, String condition, @Nullable Long ruleWorkspaceId) {

        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName(COMPONENT_NAME);
        componentRule.setToolName(TOOL_NAME);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(ruleAction);
        componentRule.setCondition(condition);
        componentRule.setEnabled(true);
        componentRule.setStrict(false);
        componentRule.setWorkspaceId(ruleWorkspaceId);

        return componentRuleService.saveComponentRule(componentRule);
    }

    private static ToolContext toolContext(long workspaceId) {
        return new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(workspaceId)
                .userId(3L)
                .environmentId(ENVIRONMENT_ID)
                .conversationId("thread-1")
                .build()
                .toToolContext());
    }
}
