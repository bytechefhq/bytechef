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

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.mcp.server.facade.AutomationMcpToolFacade;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.cache.config.CacheConfiguration;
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
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.ObjectProvider;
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
@SuppressWarnings("unchecked")
public class AutomationMcpToolFacadeComponentRuleIntTest {

    private static final String COMPONENT_NAME = "slack";
    private static final long MCP_COMPONENT_ID = 2L;
    private static final long MCP_SERVER_ID = 30L;
    private static final long MCP_TOOL_ID = 3L;
    private static final String RESTRICTED_CHANNEL_INPUT = "{\"channel\": \"C05QG7RF30A\", \"text\": \"hello\"}";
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
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(
        ClusterElementDefinitionFacade.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final McpComponentService mcpComponentService = mock(McpComponentService.class);
    private final McpServerService mcpServerService = mock(McpServerService.class);
    private final McpToolService mcpToolService = mock(McpToolService.class);
    private final WorkspaceMcpServerService workspaceMcpServerService = mock(WorkspaceMcpServerService.class);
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

        Workspace workspace = workspaceRepository.save(new Workspace("mcp workspace"));
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other mcp workspace"));

        workspaceId = workspace.getId();
        otherWorkspaceId = otherWorkspace.getId();

        McpTool mcpTool = new McpTool(TOOL_NAME, Map.of(), MCP_COMPONENT_ID);

        mcpTool.setId(MCP_TOOL_ID);
        mcpTool.setEnabled(true);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn(COMPONENT_NAME);
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn(TOOL_NAME);
        when(clusterElementDefinition.getDescription()).thenReturn("Send a message");
        when(clusterElementDefinitionService.getClusterElementDefinition(COMPONENT_NAME, 1, TOOL_NAME))
            .thenReturn(clusterElementDefinition);
        when(clusterElementDefinitionFacade.executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any()))
                .thenReturn(Map.of("ok", true));
        when(mcpComponentService.getMcpComponent(MCP_COMPONENT_ID))
            .thenReturn(new McpComponent(COMPONENT_NAME, 1, MCP_SERVER_ID, null));
        when(mcpServerService.getMcpServer(MCP_SERVER_ID))
            .thenReturn(new McpServer("rules server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true));
        when(mcpToolService.fetchMcpTool(MCP_TOOL_ID)).thenReturn(Optional.of(mcpTool));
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
        assertThat(callTool(workspaceId)).isEqualTo("{\"ok\":true}");
        verify(clusterElementDefinitionFacade).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any());
    }

    @Test
    public void testABlockingRuleDeniesTheCallWithoutRunningTheToolAndIsAudited() {
        ComponentRule componentRule = saveComponentRule(
            RuleAction.BLOCK, "inputParameters['channel'] == 'C05QG7RF30A'", null);

        assertThat(callTool(workspaceId))
            .contains("\"blocked\":true")
            .contains("blocked by an administrator rule");
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any());

        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        PersistentAuditEvent persistentAuditEvent = persistentAuditEvents.getFirst();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_MATCHED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("outcome", "BLOCKED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()))
            .containsEntry("workspaceId", String.valueOf(workspaceId));
    }

    @Test
    public void testARequireApprovalRuleDeniesTheCallBecauseTheMcpServerCannotPause() {
        saveComponentRule(RuleAction.REQUIRE_APPROVAL, "true", null);

        assertThat(callTool(workspaceId))
            .contains("\"blocked\":true")
            .contains("requires approval")
            .contains("cannot pause for an approval");
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any());
    }

    @Test
    public void testARuleScopedToTheMcpServersWorkspaceAppliesAndOneScopedToAnotherWorkspaceDoesNot() {
        saveComponentRule(RuleAction.BLOCK, "true", otherWorkspaceId);

        assertThat(callTool(workspaceId)).isEqualTo("{\"ok\":true}");
        assertThat(callTool(otherWorkspaceId)).contains("\"blocked\":true");
    }

    private String callTool(long mcpServerWorkspaceId) {
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(MCP_SERVER_ID))
            .thenReturn(Optional.of(mcpServerWorkspaceId));

        McpTool mcpTool = mcpToolService.fetchMcpTool(MCP_TOOL_ID)
            .orElseThrow();

        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback =
            createFacade().getFunctionToolCallback(mcpTool);

        return functionToolCallback.call(RESTRICTED_CHANNEL_INPUT);
    }

    private AutomationMcpToolFacade createFacade() {
        return new AutomationMcpToolFacade(
            (ObjectProvider<ApprovalTokens>) mock(ObjectProvider.class), clusterElementDefinitionFacade,
            clusterElementDefinitionService, mock(ConnectionService.class), mock(Evaluator.class),
            mock(JobCompletionAwaiter.class), mock(JobResumeFacade.class), mock(JobService.class),
            mcpComponentService, mock(McpProjectService.class), mock(McpProjectWorkflowService.class),
            mcpServerService, mcpToolService, mock(PrincipalJobFacade.class),
            mock(ProjectDeploymentWorkflowService.class), "https://example.com", mock(TaskExecutionService.class),
            mock(TaskFileStorage.class), new PassThroughExternalInvocationRecorder(), mock(WorkflowService.class),
            workspaceMcpServerService, Runnable::run, List.of(componentRuleEnforcer));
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

    private static final class PassThroughExternalInvocationRecorder implements ExternalInvocationRecorder {

        @Override
        public <V> V record(
            ExternalInvocationEvent.Builder builder, Supplier<V> execution,
            Function<? super V, ExternalInvocationStatus> statusResolver) {

            return execution.get();
        }

        @Override
        public void record(ExternalInvocationEvent event) {
        }
    }
}
