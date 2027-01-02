/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.service.ProjectService;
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
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.ee.platform.component.rule.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.RuleMatch;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.repository.ConnectionRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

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
public class ComponentRuleEnforcerIntTest {

    private static final String COMPONENT_NAME = "slack";
    private static final String OTHER_WORKFLOW_ID = "workflow-in-workspace-2";
    private static final String WORKFLOW_ID = "workflow-in-workspace-1";

    private static final ToolCall SEND_MESSAGE_TO_C05 = new ToolCall(
        COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A", "text", "hello"), 3L,
        42L, 7L, null, null, null);

    private static final ToolCall AUTOMATION_SEND_MESSAGE_TO_C05 = new ToolCall(
        COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A", "text", "hello"), 3L,
        42L, 7L, null, null, PlatformType.AUTOMATION);

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private ComponentRuleEnforcer componentRuleEnforcer;

    @MockitoSpyBean
    private ComponentRuleRepository componentRuleRepository;

    @Autowired
    private ComponentRuleService componentRuleService;

    @Autowired
    private ComponentRuleSettingsService componentRuleSettingsService;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @MockitoSpyBean
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private PropertyRepository propertyRepository;

    @MockitoSpyBean
    private PropertyService propertyService;

    @Autowired
    private TaskExecutionRepository taskExecutionRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long deploymentId;
    private long otherDeploymentId;
    private long otherWorkspaceId;
    private Project otherProject;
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

        Workspace workspace = workspaceRepository.save(new Workspace("rules workspace"));
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other rules workspace"));

        workspaceId = workspace.getId();
        otherWorkspaceId = otherWorkspace.getId();

        project = saveProject("rules project", workspaceId);
        otherProject = saveProject("other rules project", otherWorkspaceId);

        deploymentId = saveProjectDeployment(project);
        otherDeploymentId = saveProjectDeployment(otherProject);

        projectWorkflowRepository.save(new ProjectWorkflow(project.getId(), 1, WORKFLOW_ID, UUID.randomUUID()));
        projectWorkflowRepository.save(
            new ProjectWorkflow(otherProject.getId(), 1, OTHER_WORKFLOW_ID, UUID.randomUUID()));
    }

    @AfterEach
    public void afterEach() {
        componentRuleRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
        projectWorkflowRepository.deleteAll(projectWorkflowRepository.findAllByProjectId(project.getId()));
        projectWorkflowRepository.deleteAll(projectWorkflowRepository.findAllByProjectId(otherProject.getId()));
        projectDeploymentRepository.deleteAllById(List.of(deploymentId, otherDeploymentId));
        projectRepository.deleteAll(List.of(project, otherProject));
        workspaceRepository.deleteAllById(List.of(workspaceId, otherWorkspaceId));
        propertyRepository.deleteAll();
        connectionRepository.deleteAll();
        jdbcTemplate.update("UPDATE job SET parent_task_execution_id = NULL");
        jdbcTemplate.update("DELETE FROM task_execution");
        jdbcTemplate.update("DELETE FROM job");
    }

    @Test
    public void testNoRulesAllows() {
        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    public void testMatchingBeforeBlockRuleReturnsABlockDecision() {
        ComponentRule componentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "inputParameters['channel'] == 'C05QG7RF30A'");

        Decision decision = componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05);

        assertThat(decision).isInstanceOfSatisfying(
            Decision.Block.class, block -> assertThat(block.reason()).contains("blocked by an administrator rule"));
        assertThat(decision.ruleMatches()).containsExactly(new RuleMatch(componentRule.getId(), "BLOCK", false));
    }

    @Test
    public void testNonMatchingBeforeBlockRuleAllowsTheCall() {
        saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "inputParameters['channel'] == 'C99NOMATCH'");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    public void testMatchingBeforeTagRuleAllowsTheCallAndReportsTheRule() {
        ComponentRule componentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.TAG, "contains(inputParameters['channel'], 'C05')");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow(List.of(new RuleMatch(componentRule.getId(), "TAG", false)), false));
    }

    @Test
    public void testBlockWinsOverTagOnTheSameCall() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.TAG, "true");

        ComponentRule blockComponentRule = saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        Decision decision = componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05);

        assertThat(decision).isInstanceOf(Decision.Block.class);
        assertThat(decision.ruleMatches())
            .containsExactly(new RuleMatch(blockComponentRule.getId(), "BLOCK", false));
    }

    @Test
    public void testNullToolNameRuleAppliesToEveryTool() {
        saveComponentRule(null, RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    public void testRuleScopedToAnotherToolDoesNotFire() {
        saveComponentRule("deleteMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    public void testToolCallNameIsAvailableInTheConditionContext() {
        saveComponentRule(null, RulePhase.BEFORE, RuleAction.BLOCK, "toolCallName == 'SLACK_SEND_MESSAGE'");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    public void testConditionReadsNestedInputParameters() {
        saveComponentRule(
            null, RulePhase.BEFORE, RuleAction.BLOCK, "inputParameters['payload']['channel'] == 'restricted'");

        assertThat(
            componentRuleEnforcer.enforceBeforeCall(
                createToolCall(Map.of("payload", Map.of("channel", "restricted"))))).isInstanceOf(Decision.Block.class);
        assertThat(
            componentRuleEnforcer.enforceBeforeCall(createToolCall(Map.of("payload", Map.of("channel", "general")))))
                .isInstanceOf(Decision.Allow.class);
        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    public void testAfterRuleSeesOutputInItsContext() {
        ComponentRule componentRule = saveComponentRule(
            "sendMessage", RulePhase.AFTER, RuleAction.TAG, "output['ok'] == false");

        assertThat(componentRuleEnforcer.recordAfterCall(SEND_MESSAGE_TO_C05, Map.of("ok", false)))
            .containsExactly(new RuleMatch(componentRule.getId(), "TAG", false));
    }

    @Test
    public void testOutputIsNotAvailableInTheBeforePhase() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.TAG, "output['ok'] == false");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    public void testBeforeRuleIsNotEvaluatedInTheAfterPhase() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.TAG, "true");

        assertThat(componentRuleEnforcer.recordAfterCall(SEND_MESSAGE_TO_C05, Map.of())).isEmpty();
    }

    @Test
    public void testAfterPhaseNeverThrows() {
        saveComponentRule("sendMessage", RulePhase.AFTER, RuleAction.TAG, "true");

        doThrow(new IllegalStateException("database is down"))
            .when(componentRuleRepository)
            .findAllEnabledForWorkspace(anyString(), any());

        assertThat(componentRuleEnforcer.recordAfterCall(SEND_MESSAGE_TO_C05, Map.of())).isEmpty();
    }

    @Test
    public void testUnresolvableConditionDoesNotBlock() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "missingRoot['whatever'] == 1");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    public void testMatchingApprovalRuleReturnsEveryMatchingRuleIdAndExpiresPerTheSettings() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(false, 24), null);

        ComponentRule firstComponentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");
        ComponentRule secondComponentRule = saveComponentRule(
            null, RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        Decision decision = componentRuleEnforcer.enforceBeforeCall(createWorkspaceToolCall(workspaceId));

        assertThat(decision).isInstanceOfSatisfying(Decision.RequireApproval.class, requireApproval -> {
            assertThat(requireApproval.ruleIds())
                .containsExactlyInAnyOrder(firstComponentRule.getId(), secondComponentRule.getId());

            Instant expiresAt = requireApproval.expiresAt();

            assertThat(expiresAt).isBetween(
                Instant.now()
                    .plus(Duration.ofHours(23)),
                Instant.now()
                    .plus(Duration.ofHours(25)));
        });
        assertThat(decision.ruleMatches())
            .containsExactlyInAnyOrder(
                new RuleMatch(firstComponentRule.getId(), "REQUIRE_APPROVAL", false),
                new RuleMatch(secondComponentRule.getId(), "REQUIRE_APPROVAL", false));
    }

    @Test
    public void testBlockWinsOverApproval() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    public void testAnApprovedCallDoesNotRaiseTheApprovalAgain() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(createApprovedToolCall()))
            .isInstanceOf(Decision.Allow.class);
    }

    @Test
    public void testAnApprovedCallStillBlocks() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(createApprovedToolCall()))
            .isInstanceOf(Decision.Block.class);
    }

    @Test
    public void testObserveModeAllowsAndReportsAWouldBeBlock() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 1440), null);

        ComponentRule componentRule = saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow(List.of(new RuleMatch(componentRule.getId(), "BLOCK", false)), true));
    }

    @Test
    public void testObserveModeNeverRaisesAnApproval() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 1440), null);

        ComponentRule componentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(
                new Decision.Allow(List.of(new RuleMatch(componentRule.getId(), "REQUIRE_APPROVAL", false)), true));
    }

    @Test
    public void testAStrictRuleFiresWhenItsConditionCannotBeResolved() {
        saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "missingRoot['whatever'] == 1", null, true);

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Block.class);
    }

    @Test
    public void testAStrictFallbackIsMarkedOnTheRuleMatch() {
        ComponentRule componentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.TAG, "missingRoot['whatever'] == 1", null, true);

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow(List.of(new RuleMatch(componentRule.getId(), "TAG", true)), false));
    }

    @Test
    public void testAStrictRuleWithALegitimatelyFalseConditionDoesNotFire() {
        saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "inputParameters['channel'] == 'C99NOMATCH'", null,
            true);

        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isEqualTo(new Decision.Allow());
    }

    @Test
    public void testRulesAreFetchedForTheJobPrincipalWorkspace() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true", workspaceId, false);

        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(deploymentId, null)))
            .isInstanceOf(Decision.Block.class);
        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(otherDeploymentId, null)))
            .isInstanceOf(Decision.Allow.class);
        assertThat(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05)).isInstanceOf(Decision.Allow.class);
    }

    @Test
    public void testAnUnresolvableJobPrincipalDeniesTheCall() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.TAG, "true");

        assertDeniedForAFailedLookup(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(999_999L, null)));
    }

    @Test
    public void testAFailingWorkspaceLookupDeniesTheCall() {
        doThrow(new IllegalStateException("configuration-app is down"))
            .when(projectService)
            .fetchWorkflowProject(WORKFLOW_ID);

        assertDeniedForAFailedLookup(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(null, WORKFLOW_ID)));
    }

    @Test
    public void testAFailingRuleLookupDeniesTheCall() {
        doThrow(new IllegalStateException("database is down"))
            .when(componentRuleRepository)
            .findAllEnabledForWorkspace(anyString(), any());

        assertDeniedForAFailedLookup(componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05));
    }

    @Test
    public void testObserveModeInOneWorkspaceDoesNotSuppressEnforcementInAnother() {
        componentRuleSettingsService.saveSettings(new ComponentRuleSettings(true, 1440), workspaceId);

        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(deploymentId, null)))
            .isInstanceOfSatisfying(Decision.Allow.class, allow -> assertThat(allow.observed()).isTrue());
        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(otherDeploymentId, null)))
            .isInstanceOf(Decision.Block.class);
    }

    @Test
    public void testAnEditorRunEnforcesTheRulesOfItsWorkflowWorkspace() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true", workspaceId, false);

        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(null, WORKFLOW_ID)))
            .isInstanceOf(Decision.Block.class);
        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(null, OTHER_WORKFLOW_ID)))
            .isEqualTo(new Decision.Allow());
    }

    @Test
    public void testAnEditorRunWithoutAWorkflowIdEnforcesOnlyTenantWideRules() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true", workspaceId, false);

        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(null, null)))
            .isEqualTo(new Decision.Allow());

        componentRuleService.saveComponentRule(
            createComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true", null, false));

        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(null, null)))
            .isInstanceOf(Decision.Block.class);
    }

    @Test
    public void testTheJobPrincipalWorkspaceWinsOverTheWorkflowWorkspace() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true", workspaceId, false);

        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(deploymentId, OTHER_WORKFLOW_ID)))
            .isInstanceOf(Decision.Block.class);
        assertThat(componentRuleEnforcer.enforceBeforeCall(createJobToolCall(otherDeploymentId, WORKFLOW_ID)))
            .isEqualTo(new Decision.Allow());
    }

    @Test
    public void testAnExplicitWorkspaceIdScopesTheRulesWithoutResolvingAPrincipal() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true", workspaceId, false);

        assertThat(componentRuleEnforcer.enforceBeforeCall(createWorkspaceToolCall(workspaceId)))
            .isInstanceOf(Decision.Block.class);
        assertThat(componentRuleEnforcer.enforceBeforeCall(createWorkspaceToolCall(otherWorkspaceId)))
            .isEqualTo(new Decision.Allow());

        verify(projectService, never()).getProjectDeploymentProject(anyLong());
        verify(projectService, never()).fetchWorkflowProject(anyString());
    }

    @Test
    public void testAfterPhaseRulesUseTheWorkflowWorkspaceWithoutAJobPrincipal() {
        ComponentRule componentRule = saveComponentRule(
            "sendMessage", RulePhase.AFTER, RuleAction.TAG, "true", workspaceId, false);

        assertThat(componentRuleEnforcer.recordAfterCall(createJobToolCall(null, WORKFLOW_ID), Map.of()))
            .containsExactly(new RuleMatch(componentRule.getId(), "TAG", false));
    }

    @Test
    public void testTheResolverReadsTheWorkspaceOfAnAutomationJobPrincipalOrWorkflow() {
        assertThat(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, deploymentId))
            .isEqualTo(workspaceId);
        assertThat(jobPrincipalWorkspaceResolver.resolveByWorkflowId(PlatformType.AUTOMATION, OTHER_WORKFLOW_ID))
            .isEqualTo(otherWorkspaceId);
        assertThat(jobPrincipalWorkspaceResolver.resolveByWorkflowId(null, WORKFLOW_ID)).isEqualTo(workspaceId);
        assertThat(jobPrincipalWorkspaceResolver.resolveByWorkflowId(PlatformType.AUTOMATION, "unknown-workflow"))
            .isNull();
    }

    @Test
    public void testTheResolverIgnoresNonAutomationRunsAndMissingIdentifiers() {
        assertThat(jobPrincipalWorkspaceResolver.resolve(PlatformType.EMBEDDED, deploymentId)).isNull();
        assertThat(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, null)).isNull();
        assertThat(jobPrincipalWorkspaceResolver.resolveByWorkflowId(PlatformType.EMBEDDED, WORKFLOW_ID)).isNull();
        assertThat(jobPrincipalWorkspaceResolver.resolveByWorkflowId(PlatformType.AUTOMATION, null)).isNull();

        verify(projectService, never()).getProjectDeploymentProject(anyLong());
        verify(projectService, never()).fetchWorkflowProject(anyString());
    }

    @Test
    public void testTheResolverPropagatesAWorkflowLookupFailure() {
        doThrow(new IllegalStateException("database is down"))
            .when(projectService)
            .fetchWorkflowProject(WORKFLOW_ID);

        assertThatThrownBy(
            () -> jobPrincipalWorkspaceResolver.resolveByWorkflowId(PlatformType.AUTOMATION, WORKFLOW_ID))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void testTheJobPrincipalLookupIsCachedButAFailedLookupIsRetried() {
        doThrow(new IllegalStateException("database is down"))
            .doCallRealMethod()
            .when(projectService)
            .getProjectDeploymentProject(deploymentId);

        assertThatThrownBy(() -> jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, deploymentId))
            .isInstanceOf(IllegalStateException.class);
        assertThat(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, deploymentId))
            .isEqualTo(workspaceId);
        assertThat(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, deploymentId))
            .isEqualTo(workspaceId);

        verify(projectService, times(2)).getProjectDeploymentProject(deploymentId);
        verify(projectService, never()).getProject(anyLong());
    }

    @Test
    public void testTheWorkflowLookupIsCachedPerWorkflow() {
        assertThat(jobPrincipalWorkspaceResolver.resolveByWorkflowId(PlatformType.AUTOMATION, WORKFLOW_ID))
            .isEqualTo(workspaceId);
        assertThat(jobPrincipalWorkspaceResolver.resolveByWorkflowId(PlatformType.AUTOMATION, WORKFLOW_ID))
            .isEqualTo(workspaceId);

        verify(projectService, times(1)).fetchWorkflowProject(WORKFLOW_ID);
    }

    @Test
    public void testARuleChangedOnAnotherNodeAppliesToTheNextToolCall() {
        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow());

        ComponentRule componentRule = componentRuleRepository.save(
            createComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true", null, false));

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isInstanceOf(Decision.Block.class);

        componentRuleRepository.deleteById(componentRule.getId());

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow());
    }

    @Test
    public void testSettingsChangedOnAnotherNodeApplyToTheNextToolCall() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isInstanceOf(Decision.Block.class);

        propertyService.save(
            ComponentRuleSettings.PROPERTY_KEY, Map.of("observeMode", true, "approvalExpiresInHours", 12),
            Scope.PLATFORM, null);

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isInstanceOf(Decision.Allow.class);
    }

    @Test
    public void testEnforceBeforeCallRecordsABlockedCall() {
        ComponentRule componentRule = saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isInstanceOf(Decision.Block.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_MATCHED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("SYSTEM");
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("phase", "BEFORE")
            .containsEntry("outcome", "BLOCKED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()))
            .containsEntry("componentName", COMPONENT_NAME)
            .containsEntry("toolName", "sendMessage")
            .containsEntry("toolCallName", "SLACK_SEND_MESSAGE")
            .containsEntry("jobId", "42")
            .containsEntry("taskExecutionId", "7")
            .doesNotContainKeys(
                "inputParameters", "channel", "text", "wouldHave", "strictFallbackRuleIds", "captureError",
                "dataError", "mapperError");
    }

    @Test
    public void testEnforceBeforeCallRecordsEveryApprovalRuleInOneEntry() {
        ComponentRule firstComponentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");
        ComponentRule secondComponentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(createWorkspaceToolCall(workspaceId)))
            .isInstanceOf(Decision.RequireApproval.class);

        Map<String, String> data = findSingleEvent().getData();

        assertThat(data).containsEntry("outcome", "APPROVAL_REQUESTED");

        String ruleIds = data.get("ruleIds");

        assertThat(ruleIds.split(","))
            .containsExactlyInAnyOrder(
                String.valueOf(firstComponentRule.getId()), String.valueOf(secondComponentRule.getId()));
    }

    @Test
    public void testEnforceBeforeCallRecordsATaggedCall() {
        ComponentRule componentRule = saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.TAG, "true");

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isInstanceOf(Decision.Allow.class);

        assertThat(findSingleEvent().getData())
            .containsEntry("outcome", "TAGGED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()));
    }

    @Test
    public void testEnforceBeforeCallRecordsNothingWhenNoRuleMatches() {
        saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "inputParameters['channel'] == 'C99NOMATCH'");

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isEqualTo(new Decision.Allow());

        assertThat(findEvents()).isEmpty();
    }

    @Test
    public void testRecordAfterCallRecordsATaggedOutput() {
        ComponentRule componentRule = saveComponentRule("sendMessage", RulePhase.AFTER, RuleAction.TAG, "true");

        componentRuleEnforcer.recordAfterCall(AUTOMATION_SEND_MESSAGE_TO_C05, Map.of("ok", true));

        assertThat(findSingleEvent().getData())
            .containsEntry("phase", "AFTER")
            .containsEntry("outcome", "TAGGED")
            .containsEntry("ruleIds", String.valueOf(componentRule.getId()))
            .doesNotContainKeys("output", "ok");
    }

    @Test
    public void testEnforceBeforeCallRecordsADenialForAFailedLookup() {
        doThrow(new IllegalStateException("database is down"))
            .when(componentRuleRepository)
            .findAllEnabledForWorkspace(anyString(), any());

        assertThat(componentRuleEnforcer.enforceBeforeCall(AUTOMATION_SEND_MESSAGE_TO_C05))
            .isInstanceOf(Decision.Block.class);

        assertThat(findSingleEvent().getData())
            .containsEntry("phase", "BEFORE")
            .containsEntry("outcome", "BLOCKED")
            .containsEntry("ruleIds", "")
            .containsEntry("toolCallName", "SLACK_SEND_MESSAGE");
    }

    @Test
    public void testRecordApprovalResolutionRecordsTheDecision() {
        componentRuleEnforcer.recordApprovalResolution(
            List.of(1L, 2L), AUTOMATION_SEND_MESSAGE_TO_C05, false, "jane", null);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType())
            .isEqualTo(ComponentRuleAuditEvents.COMPONENT_RULE_APPROVAL_DECIDED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("decision", "REJECTED")
            .containsEntry("ruleIds", "1,2")
            .containsEntry("approvedBy", "jane")
            .containsEntry("toolCallName", "SLACK_SEND_MESSAGE")
            .doesNotContainKey("rejectionReason");
    }

    @Test
    public void testRecordApprovalResolutionRecordsWhyAnApprovalWasRejected() {
        componentRuleEnforcer.recordApprovalResolution(
            List.of(1L), AUTOMATION_SEND_MESSAGE_TO_C05, false, null, ComponentRuleEnforcer.ANONYMOUS_REVIEWER);

        assertThat(findSingleEvent().getData())
            .containsEntry("decision", "REJECTED")
            .containsEntry("rejectionReason", "ANONYMOUS_REVIEWER")
            .doesNotContainKey("approvedBy");
    }

    @Test
    public void testAnApprovalNamesTheUserWhoStartedTheRootRun() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long rootJobId = saveJob("jane@example.com", null);
        long childJobId = saveJob("system", saveTaskExecution(rootJobId));
        long grandchildJobId = saveJob("system", saveTaskExecution(childJobId));

        assertThat(enforceApproval(createRunToolCall(rootJobId)).triggeredBy()).isEqualTo("jane@example.com");
        assertThat(enforceApproval(createRunToolCall(grandchildJobId)).triggeredBy()).isEqualTo("jane@example.com");
    }

    @Test
    public void testAnApprovalInAWorkflowAnAgentCallsNamesTheUserWhoStartedTheAgentRun() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long agentJobId = saveJob("jane@example.com", null);
        long toolJobId = saveJob("system", null);

        AgentSubflowLink agentSubflowLink = new AgentSubflowLink(agentJobId, "resume-id", null);

        saveJobMetadata(toolJobId, agentSubflowLink.toMetadata());

        long toolChildJobId = saveJob("system", saveTaskExecution(toolJobId));

        assertThat(enforceApproval(createRunToolCall(toolJobId)).triggeredBy()).isEqualTo("jane@example.com");
        assertThat(enforceApproval(createRunToolCall(toolChildJobId)).triggeredBy()).isEqualTo("jane@example.com");
    }

    @Test
    public void testAnApprovalOfARestartedRunNamesTheUserWhoRestartedIt() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long rootJobId = saveJob("system", null);
        long childJobId = saveJob("system", saveTaskExecution(rootJobId));

        saveJobMetadata(rootJobId, Map.of(MetadataConstants.RESTARTED_BY, "bob@example.com"));

        assertThat(enforceApproval(createRunToolCall(rootJobId)).triggeredBy()).isEqualTo("bob@example.com");
        assertThat(enforceApproval(createRunToolCall(childJobId)).triggeredBy()).isEqualTo("bob@example.com");
    }

    @Test
    public void testAnAppRunIsTriggeredByThePersonWhoStartedIt() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long rootJobId = saveJob("system", null);
        long childJobId = saveJob("system", saveTaskExecution(rootJobId));

        saveJobMetadata(rootJobId, Map.of("startedFromApp", true, "startedBy", "ada"));

        assertThat(enforceApproval(createRunToolCall(rootJobId)).triggeredBy()).isEqualTo("ada");
        assertThat(enforceApproval(createRunToolCall(childJobId)).triggeredBy()).isEqualTo("ada");
    }

    @Test
    public void testAWorkflowAnAgentOfAnAppRunCallsIsTriggeredByThePersonWhoStartedTheAppRun() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long agentJobId = saveJob("system", null);
        long toolJobId = saveJob("system", null);

        saveJobMetadata(agentJobId, Map.of("startedFromApp", true, "startedBy", "ada"));

        AgentSubflowLink agentSubflowLink = new AgentSubflowLink(agentJobId, "resume-id", null);

        Map<String, Object> toolJobMetadata = new HashMap<>(agentSubflowLink.toMetadata());

        toolJobMetadata.put("startedFromApp", true);

        saveJobMetadata(toolJobId, toolJobMetadata);

        assertThat(enforceApproval(createRunToolCall(toolJobId)).triggeredBy()).isEqualTo("ada");
    }

    @Test
    public void testARestartedAppRunIsTriggeredByWhoRestartedIt() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long jobId = saveJob("system", null);

        saveJobMetadata(
            jobId, Map.of("startedFromApp", true, "startedBy", "ada", MetadataConstants.RESTARTED_BY, "bob"));

        assertThat(enforceApproval(createRunToolCall(jobId)).triggeredBy()).isEqualTo("bob");
    }

    @Test
    public void testACalledRunFollowsARestartOfItsRoot() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long rootJobId = saveJob("system", null);
        long childJobId = saveJob("system", saveTaskExecution(rootJobId));

        saveJobMetadata(
            rootJobId, Map.of("startedFromApp", true, "startedBy", "ada", MetadataConstants.RESTARTED_BY, "bob"));
        saveJobMetadata(childJobId, Map.of("startedFromApp", true, "startedBy", "ada"));

        assertThat(enforceApproval(createRunToolCall(childJobId)).triggeredBy()).isEqualTo("bob");
    }

    @Test
    public void testAnAppRunWithoutAPersonHasNoTriggeringUser() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        long jobId = saveJob("system", null);

        saveJobMetadata(jobId, Map.of("startedFromApp", true));

        assertThat(enforceApproval(createRunToolCall(jobId)).triggeredBy()).isNull();
    }

    @Test
    public void testAnApprovalOfARunNoUserStartedNamesNobody() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        assertThat(enforceApproval(createRunToolCall(saveJob("system", null))).triggeredBy()).isNull();
        assertThat(enforceApproval(createRunToolCall(saveJob("anonymousUser", null))).triggeredBy()).isNull();
        assertThat(enforceApproval(createWorkspaceToolCall(workspaceId)).triggeredBy()).isNull();
    }

    @Test
    public void testAnApprovalIsDeniedWhenTheRunCannotBeLookedUp() {
        ComponentRule componentRule = saveComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true");

        Decision decision = componentRuleEnforcer.enforceBeforeCall(createRunToolCall(999_999L));

        assertThat(decision).isInstanceOfSatisfying(
            Decision.Block.class,
            block -> assertThat(block.reason()).contains("the person who started the run could not be checked"));
        assertThat(decision.ruleMatches())
            .containsExactly(new RuleMatch(componentRule.getId(), "REQUIRE_APPROVAL", false));
    }

    @Test
    public void testAnApprovalCarriesTheChannelsOfEveryMatchingRuleOnce() {
        Connection connection = connectionService.create(
            Connection.builder()
                .componentName("slack")
                .name("Admin Slack")
                .parameters(Map.of("token", "secret"))
                .type(PlatformType.AUTOMATION)
                .build());

        ComponentRuleApprovalChannel slackApprovalChannel = new ComponentRuleApprovalChannel(
            "slack", 1, "approvalRequest", Map.of("channel", "C-ADMINS"), connection.getId());
        ComponentRuleApprovalChannel discordApprovalChannel = new ComponentRuleApprovalChannel(
            "discord", 1, "approvalRequest", Map.of(), null);
        ComponentRuleApprovalChannel brokenApprovalChannel = new ComponentRuleApprovalChannel(
            "telegram", 1, "approvalRequest", Map.of(), 999_999L);

        saveApprovalRule(List.of(slackApprovalChannel, brokenApprovalChannel));
        saveApprovalRule(List.of(slackApprovalChannel, discordApprovalChannel));

        Decision.RequireApproval requireApproval = enforceApproval(createWorkspaceToolCall(workspaceId));

        assertThat(requireApproval.approvalChannels())
            .extracting(ApprovalChannel::componentName)
            .containsExactlyInAnyOrder("slack", "discord");
        assertThat(requireApproval.approvalChannels())
            .filteredOn(approvalChannel -> "slack".equals(approvalChannel.componentName()))
            .singleElement()
            .satisfies(approvalChannel -> {
                ComponentConnection componentConnection = Objects.requireNonNull(
                    approvalChannel.componentConnection());

                assertThat(approvalChannel.parameters()
                    .get("channel")).isEqualTo("C-ADMINS");
                assertThat(componentConnection.connectionId()).isEqualTo(connection.getId());
                assertThat(componentConnection.getParameters()
                    .get("token")).isEqualTo("secret");
            });
    }

    @Test
    public void testOnlyWorkspaceRulesLetTheWorkspaceAdminsApprove() {
        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true", workspaceId, false);

        assertThat(enforceApproval(createWorkspaceToolCall(workspaceId)).approverWorkspaceId())
            .isEqualTo(workspaceId);

        componentRuleService.saveComponentRule(
            createComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true", null, false));

        assertThat(enforceApproval(createWorkspaceToolCall(workspaceId)).approverWorkspaceId()).isNull();
    }

    private Decision.RequireApproval enforceApproval(ToolCall toolCall) {
        Decision decision = componentRuleEnforcer.enforceBeforeCall(toolCall);

        assertThat(decision).isInstanceOf(Decision.RequireApproval.class);

        return (Decision.RequireApproval) decision;
    }

    private void saveApprovalRule(List<ComponentRuleApprovalChannel> approvalChannels) {
        ComponentRule componentRule = createComponentRule(
            "sendMessage", RulePhase.BEFORE, RuleAction.REQUIRE_APPROVAL, "true", null, false);

        componentRule.setApprovalChannels(approvalChannels);

        componentRuleService.saveComponentRule(componentRule);
    }

    private long saveJob(String createdBy, @Nullable Long parentTaskExecutionId) {
        Job job = new Job();

        job.setStatus(Job.Status.STARTED);
        job.setWorkflowId(WORKFLOW_ID);

        if (parentTaskExecutionId != null) {
            job.setParentTaskExecutionId(parentTaskExecutionId);
        }

        Job savedJob = jobRepository.save(job);

        long jobId = Objects.requireNonNull(savedJob.getId());

        jdbcTemplate.update("UPDATE job SET created_by = ? WHERE id = ?", createdBy, jobId);

        return jobId;
    }

    private void saveJobMetadata(long jobId, Map<String, ?> metadata) {
        Optional<Job> jobOptional = jobRepository.findById(jobId);

        Job job = jobOptional.orElseThrow();

        job.setMetadata(metadata);

        jobRepository.save(job);
    }

    private long saveTaskExecution(long jobId) {
        TaskExecution taskExecution = taskExecutionRepository.save(
            TaskExecution.builder()
                .jobId(jobId)
                .taskNumber(1)
                .workflowTask(new WorkflowTask(Map.of("name", "subflow1", "type", "subflow/v1")))
                .build());

        return Objects.requireNonNull(taskExecution.getId());
    }

    private static ToolCall createRunToolCall(long jobId) {
        return new ToolCall(
            COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, jobId, 7L, null,
            null, null);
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

    private static void assertDeniedForAFailedLookup(Decision decision) {
        assertThat(decision).isInstanceOfSatisfying(
            Decision.Block.class, block -> assertThat(block.reason()).contains("could not be checked"));
        assertThat(decision.ruleMatches()).isEmpty();
    }

    private ComponentRule saveComponentRule(
        @Nullable String toolName, RulePhase rulePhase, RuleAction ruleAction, String condition) {

        return saveComponentRule(toolName, rulePhase, ruleAction, condition, null, false);
    }

    private ComponentRule saveComponentRule(
        @Nullable String toolName, RulePhase rulePhase, RuleAction ruleAction, String condition,
        @Nullable Long ruleWorkspaceId, boolean strict) {

        return componentRuleRepository.save(
            createComponentRule(toolName, rulePhase, ruleAction, condition, ruleWorkspaceId, strict));
    }

    private Project saveProject(String name, long projectWorkspaceId) {
        return projectRepository.save(
            Project.builder()
                .name(name)
                .workspaceId(projectWorkspaceId)
                .build());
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

    private static ToolCall createToolCall(Map<String, Object> inputParameters) {
        return new ToolCall(
            COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", inputParameters, 3L, 42L, 7L, null, null, null);
    }

    private static ToolCall createApprovedToolCall() {
        return new ToolCall(
            COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, 42L, 7L,
            "@jane", null, null);
    }

    private static ComponentRule createComponentRule(
        @Nullable String toolName, RulePhase rulePhase, RuleAction ruleAction, String condition,
        @Nullable Long ruleWorkspaceId, boolean strict) {

        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName(COMPONENT_NAME);
        componentRule.setToolName(toolName);
        componentRule.setPhase(rulePhase);
        componentRule.setRuleAction(ruleAction);
        componentRule.setCondition(condition);
        componentRule.setEnabled(true);
        componentRule.setStrict(strict);
        componentRule.setWorkspaceId(ruleWorkspaceId);

        return componentRule;
    }

    private static ToolCall createWorkspaceToolCall(long toolCallWorkspaceId) {
        return new ToolCall(
            COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, null, null,
            null, null, PlatformType.AUTOMATION, null, toolCallWorkspaceId);
    }

    private static ToolCall createJobToolCall(@Nullable Long jobPrincipalId, @Nullable String workflowId) {
        return new ToolCall(
            COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, 42L, null,
            null, jobPrincipalId, PlatformType.AUTOMATION, workflowId, null);
    }
}
