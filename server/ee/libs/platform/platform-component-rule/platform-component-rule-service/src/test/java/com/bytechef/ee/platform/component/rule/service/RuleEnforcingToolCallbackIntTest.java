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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.component.ai.llm.tool.RuleEnforcingToolCallback;
import com.bytechef.component.ai.llm.util.ToolApprovalRequestUtils;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleAuditIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;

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
public class RuleEnforcingToolCallbackIntTest {

    private static final String BLOCKED_C05_CONDITION = "inputParameters['channel'] == 'C05QG7RF30A'";
    private static final ClusterElement CLUSTER_ELEMENT = new ClusterElement(
        null, null, Map.of(), null, "slack/v1/sendMessage", Map.of(), "slack_1");
    private static final String COMPONENT_NAME = "slack";
    private static final String GENERAL_CHANNEL_INPUT = "{\"channel\": \"C01GENERAL\", \"text\": \"hello\"}";
    private static final String RESTRICTED_CHANNEL_INPUT = "{\"channel\": \"C05QG7RF30A\", \"text\": \"hello\"}";
    private static final String SENT_RESULT = "{\"ok\": true}";
    private static final String TOOL_CALL_NAME = "SLACK_SEND_MESSAGE";
    private static final String TOOL_NAME = "sendMessage";
    private static final String UNEVALUABLE_CONDITION = "missingRoot['whatever'] == 1";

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
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private ActionContextAware actionContext;
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private long deploymentId;
    private RecordingToolCallback delegate;
    private long otherDeploymentId;
    private Project otherProject;
    private long otherWorkspaceId;
    private Project project;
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

        Workspace workspace = workspaceRepository.save(new Workspace("tool callback workspace"));
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other tool callback workspace"));

        workspaceId = workspace.getId();
        otherWorkspaceId = otherWorkspace.getId();

        project = saveProject("tool callback project", workspaceId);
        otherProject = saveProject("other tool callback project", otherWorkspaceId);

        deploymentId = saveProjectDeployment(project);
        otherDeploymentId = saveProjectDeployment(otherProject);

        actionContext = mock(ActionContextAware.class);

        when(actionContext.getJobId()).thenReturn(null);
        when(actionContext.getJobPrincipalId()).thenReturn(deploymentId);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);

        delegate = new RecordingToolCallback();
    }

    @AfterEach
    public void afterEach() {
        componentRuleRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
        projectDeploymentRepository.deleteAllById(List.of(deploymentId, otherDeploymentId));
        projectRepository.deleteAll(List.of(project, otherProject));
        workspaceRepository.deleteAllById(List.of(workspaceId, otherWorkspaceId));
        propertyRepository.deleteAll();
    }

    @Test
    public void testNoRuleAllowsAndExecutesTheDelegate() {
        String result = createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null);

        assertThat(result).isEqualTo(SENT_RESULT);
        assertThat(delegate.toolInputs).containsExactly(RESTRICTED_CHANNEL_INPUT);
    }

    @Test
    public void testABlockingRuleDeniesTheCallWithoutRunningTheDelegate() {
        saveComponentRule(RuleAction.BLOCK, "true", null, false);

        String result = createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null);

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("blocked by an administrator rule");
        assertThat(delegate.toolInputs).isEmpty();
    }

    @Test
    public void testARequireApprovalRuleInTheEditorReturnsTheEditorResultWithoutRunningTheDelegate() {
        when(actionContext.getJobId()).thenReturn(999_999L);
        when(actionContext.getTaskExecutionId()).thenReturn(999_999L);
        when(actionContext.isEditorEnvironment()).thenReturn(true);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinitionService.getClusterElementDefinition(anyString(), anyInt(), anyString()))
            .thenReturn(clusterElementDefinition);

        saveComponentRule(RuleAction.REQUIRE_APPROVAL, "true", null, false);

        String result = createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null);

        assertThat(result).isEqualTo(ToolApprovalRequestUtils.EDITOR_ENVIRONMENT_RESULT.formatted(TOOL_CALL_NAME));
        assertThat(delegate.toolInputs).isEmpty();

        verify(actionContext, never()).suspend(any());
    }

    @Test
    public void testARequireApprovalRuleInANonSuspendableCallbackDeniesTheCallWithoutRunningTheDelegate() {
        saveComponentRule(RuleAction.REQUIRE_APPROVAL, "true", null, false);

        RuleEnforcingToolCallback toolCallback = new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(componentRuleEnforcer), 3L, actionContext,
            clusterElementDefinitionService, false, inputParameters -> inputParameters);

        String result = toolCallback.call(RESTRICTED_CHANNEL_INPUT, null);

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("subagent cannot pause for an approval");
        assertThat(delegate.toolInputs).isEmpty();

        verify(actionContext, never()).suspend(any());
    }

    @Test
    public void testARuleFiresOnlyWhenItsConditionMatchesTheCallArguments() {
        saveComponentRule(RuleAction.BLOCK, BLOCKED_C05_CONDITION, null, false);

        RuleEnforcingToolCallback toolCallback = createToolCallback();

        assertThat(toolCallback.call(RESTRICTED_CHANNEL_INPUT, null)).contains("\"blocked\":true");
        assertThat(toolCallback.call(GENERAL_CHANNEL_INPUT, null)).isEqualTo(SENT_RESULT);
        assertThat(delegate.toolInputs).containsExactly(GENERAL_CHANNEL_INPUT);
    }

    @Test
    public void testANonStrictRuleWithAnUnevaluableConditionAllowsTheCall() {
        saveComponentRule(RuleAction.BLOCK, UNEVALUABLE_CONDITION, null, false);

        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null)).isEqualTo(SENT_RESULT);
        assertThat(delegate.toolInputs).containsExactly(RESTRICTED_CHANNEL_INPUT);
    }

    @Test
    public void testAStrictRuleWithAnUnevaluableConditionDeniesTheCall() {
        saveComponentRule(RuleAction.BLOCK, UNEVALUABLE_CONDITION, null, true);

        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null)).contains("\"blocked\":true");
        assertThat(delegate.toolInputs).isEmpty();
    }

    @Test
    public void testARuleScopedToAnotherWorkspaceDoesNotApply() {
        saveComponentRule(RuleAction.BLOCK, "true", otherWorkspaceId, false);

        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null)).isEqualTo(SENT_RESULT);

        when(actionContext.getJobPrincipalId()).thenReturn(otherDeploymentId);

        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null)).contains("\"blocked\":true");
        assertThat(delegate.toolInputs).containsExactly(RESTRICTED_CHANNEL_INPUT);
    }

    @Test
    public void testARuleWithoutAWorkspaceAppliesToEveryWorkspace() {
        saveComponentRule(RuleAction.BLOCK, "true", null, false);

        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null)).contains("\"blocked\":true");

        when(actionContext.getJobPrincipalId()).thenReturn(otherDeploymentId);

        assertThat(createToolCallback().call(RESTRICTED_CHANNEL_INPUT, null)).contains("\"blocked\":true");
        assertThat(delegate.toolInputs).isEmpty();
    }

    private RuleEnforcingToolCallback createToolCallback() {
        return new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(componentRuleEnforcer), 3L, actionContext,
            clusterElementDefinitionService, true, inputParameters -> inputParameters);
    }

    private void saveComponentRule(
        RuleAction ruleAction, String condition, @Nullable Long ruleWorkspaceId, boolean strict) {

        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName(COMPONENT_NAME);
        componentRule.setToolName(TOOL_NAME);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(ruleAction);
        componentRule.setCondition(condition);
        componentRule.setEnabled(true);
        componentRule.setStrict(strict);
        componentRule.setWorkspaceId(ruleWorkspaceId);

        componentRuleService.saveComponentRule(componentRule);
    }

    private Project saveProject(String name, long projectWorkspaceId) {
        Project newProject = new Project();

        newProject.setName(name);
        newProject.setWorkspaceId(projectWorkspaceId);

        return projectRepository.save(newProject);
    }

    private long saveProjectDeployment(Project deployedProject) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName(deployedProject.getName());
        projectDeployment.setProjectId(deployedProject.getId());
        projectDeployment.setProjectVersion(1);

        ProjectDeployment savedProjectDeployment = projectDeploymentRepository.save(projectDeployment);

        return savedProjectDeployment.getId();
    }

    private static final class RecordingToolCallback implements ToolCallback {

        private final ToolDefinition toolDefinition = DefaultToolDefinition.builder()
            .name(TOOL_CALL_NAME)
            .description("Send a Slack message")
            .inputSchema("{}")
            .build();
        private final List<String> toolInputs = new ArrayList<>();

        @Override
        public ToolDefinition getToolDefinition() {
            return toolDefinition;
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            toolInputs.add(toolInput);

            return SENT_RESULT;
        }
    }
}
