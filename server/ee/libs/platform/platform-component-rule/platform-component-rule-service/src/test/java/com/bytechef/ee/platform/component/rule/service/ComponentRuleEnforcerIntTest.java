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

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.ee.platform.component.rule.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.RuleMatch;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ComponentRuleIntTestConfiguration.class, properties = "bytechef.edition=ee")
@Import({
    CacheConfiguration.class, PostgreSQLContainerConfiguration.class
})
public class ComponentRuleEnforcerIntTest {

    private static final String COMPONENT_NAME = "slack";
    private static final String OTHER_WORKFLOW_ID = "workflow-in-workspace-2";
    private static final String WORKFLOW_ID = "workflow-in-workspace-1";

    private static final ToolCall SEND_MESSAGE_TO_C05 = new ToolCall(
        COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A", "text", "hello"), 3L,
        42L, 7L, null, null, null);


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
    private JobPrincipalWorkspaceResolver jobPrincipalWorkspaceResolver;

    @MockitoSpyBean
    private ProjectDeploymentService projectDeploymentService;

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
        projectWorkflowRepository.deleteAll(projectWorkflowRepository.findAllByProjectId(project.getId()));
        projectWorkflowRepository.deleteAll(projectWorkflowRepository.findAllByProjectId(otherProject.getId()));
        projectDeploymentRepository.deleteAllById(List.of(deploymentId, otherDeploymentId));
        projectRepository.deleteAll(List.of(project, otherProject));
        workspaceRepository.deleteAllById(List.of(workspaceId, otherWorkspaceId));
        propertyRepository.deleteAll();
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

        Decision decision = componentRuleEnforcer.enforceBeforeCall(SEND_MESSAGE_TO_C05);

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

        saveComponentRule("sendMessage", RulePhase.BEFORE, RuleAction.BLOCK, "true");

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

        verify(projectDeploymentService, never()).getProjectDeployment(anyLong());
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
            .when(projectDeploymentService)
            .getProjectDeployment(deploymentId);

        assertThatThrownBy(() -> jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, deploymentId))
            .isInstanceOf(IllegalStateException.class);
        assertThat(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, deploymentId))
            .isEqualTo(workspaceId);
        assertThat(jobPrincipalWorkspaceResolver.resolve(PlatformType.AUTOMATION, deploymentId))
            .isEqualTo(workspaceId);

        verify(projectDeploymentService, times(2)).getProjectDeployment(deploymentId);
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

    private static ToolCall createJobToolCall(@Nullable Long jobPrincipalId, @Nullable String workflowId) {
        return new ToolCall(
            COMPONENT_NAME, "sendMessage", "SLACK_SEND_MESSAGE", Map.of("channel", "C05QG7RF30A"), 3L, 42L, null,
            null, jobPrincipalId, PlatformType.AUTOMATION, workflowId);
    }
}
