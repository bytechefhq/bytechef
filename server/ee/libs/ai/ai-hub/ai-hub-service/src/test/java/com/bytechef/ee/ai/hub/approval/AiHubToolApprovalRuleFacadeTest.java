/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.approval.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.ee.ai.hub.config.AiHubAgentFixtures;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.util.Mode;
import com.bytechef.platform.security.constant.AuthorityConstants;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubToolApprovalRuleFacadeTest {

    private static final long WORKSPACE_ID = 7L;

    private final AiHubToolApprovalRuleService ruleService = mock(AiHubToolApprovalRuleService.class);
    private final WorkspaceAccessChecker workspaceAccessChecker = mock(WorkspaceAccessChecker.class);

    private AiHubSpringAIAgent askAgent;
    private AiHubSpringAIAgent buildAgent;
    private List<AiHubGlobalToolCatalog> globalToolCatalogs;
    private AiHubToolApprovalRuleFacadeImpl facade;
    private AiHubToolApprovalPolicy toolApprovalPolicy;

    @BeforeEach
    void setUp() throws AGUIException {
        AiHubAgentFixtures fixtures = AiHubAgentFixtures.withBuildWorkflow();

        askAgent = fixtures.askAgent();
        buildAgent = fixtures.buildAgent();
        globalToolCatalogs = List.of(fixtures.askGlobalToolCatalog(), fixtures.buildGlobalToolCatalog());

        toolApprovalPolicy = new AiHubToolApprovalPolicyImpl(
            fixtures.agentToolCallbackContributorProvider(), mock(AiHubToolApprovalRuleRepository.class));

        facade = new AiHubToolApprovalRuleFacadeImpl(
            mode -> mode == Mode.BUILD ? buildAgent.pinnedToolCallbacks() : askAgent.pinnedToolCallbacks(),
            globalToolCatalogProvider(), ruleService, workspaceAccessChecker, toolApprovalPolicy);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testGetRulesRequiresTheWorkspaceViewerRole() {
        when(workspaceAccessChecker.hasWorkspaceRole(WORKSPACE_ID, "VIEWER")).thenReturn(false);

        assertThatThrownBy(() -> facade.getRules(WORKSPACE_ID)).isInstanceOf(AccessDeniedException.class);

        verify(ruleService, never()).getRules(anyLong());
    }

    @Test
    void testGetRulesReturnsTheWorkspaceRulesForAViewer() {
        AiHubToolApprovalRule rule = new AiHubToolApprovalRule();

        when(workspaceAccessChecker.hasWorkspaceRole(WORKSPACE_ID, "VIEWER")).thenReturn(true);
        when(ruleService.getRules(WORKSPACE_ID)).thenReturn(List.of(rule));

        assertThat(facade.getRules(WORKSPACE_ID)).containsExactly(rule);
    }

    @Test
    void testCreateRuleRequiresTheAdminAuthority() {
        authenticate("user");

        assertThatThrownBy(
            () -> facade.createRule(
                WORKSPACE_ID, AiHubToolApproval.ToolKind.CATALOG, "deleteProject",
                AiHubToolApprovalRule.Mode.EXEMPT))
                    .isInstanceOf(AccessDeniedException.class);

        verify(ruleService, never()).save(any());
    }

    @Test
    void testCreateRuleRejectsBlankToolName() {
        authenticate(AuthorityConstants.ADMIN);

        assertThatThrownBy(
            () -> facade.createRule(
                WORKSPACE_ID, AiHubToolApproval.ToolKind.CATALOG, "   ", AiHubToolApprovalRule.Mode.REQUIRE))
                    .isInstanceOf(IllegalArgumentException.class);

        verify(ruleService, never()).save(any());
    }

    @Test
    void testCreateRuleRejectsAComponentRule() {
        authenticate(AuthorityConstants.ADMIN);

        assertThatThrownBy(
            () -> facade.createRule(
                WORKSPACE_ID, AiHubToolApproval.ToolKind.COMPONENT, "sendMessage",
                AiHubToolApprovalRule.Mode.EXEMPT))
                    .isInstanceOf(IllegalArgumentException.class);

        verify(ruleService, never()).save(any());
    }

    @Test
    void testCreateRuleSavesACatalogRuleWithTheWorkspaceIdFromTheArgument() {
        authenticate(AuthorityConstants.ADMIN);

        when(ruleService.save(any(AiHubToolApprovalRule.class))).thenAnswer(invocation -> {
            AiHubToolApprovalRule savedRule = invocation.getArgument(0);

            savedRule.setId(42L);

            return savedRule;
        });

        AiHubToolApprovalRule savedRule = facade.createRule(
            WORKSPACE_ID, AiHubToolApproval.ToolKind.CATALOG, " deleteProject ", AiHubToolApprovalRule.Mode.REQUIRE);

        assertThat(savedRule.getId()).isEqualTo(42L);

        ArgumentCaptor<AiHubToolApprovalRule> ruleCaptor = ArgumentCaptor.forClass(AiHubToolApprovalRule.class);

        verify(ruleService).save(ruleCaptor.capture());

        AiHubToolApprovalRule capturedRule = ruleCaptor.getValue();

        assertThat(capturedRule.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(capturedRule.getToolKind()).isEqualTo(AiHubToolApproval.ToolKind.CATALOG);
        assertThat(capturedRule.getComponentName()).isNull();
        assertThat(capturedRule.getToolName()).isEqualTo("deleteProject");
        assertThat(capturedRule.getMode()).isEqualTo(AiHubToolApprovalRule.Mode.REQUIRE);
    }

    @Test
    void testDeleteRuleRequiresTheAdminAuthority() {
        authenticate("user");

        assertThatThrownBy(() -> facade.deleteRule(WORKSPACE_ID, 42L)).isInstanceOf(AccessDeniedException.class);

        verify(ruleService, never()).delete(anyLong(), anyLong());
    }

    @Test
    void testDeleteRuleDelegatesToRuleService() {
        authenticate(AuthorityConstants.ADMIN);

        facade.deleteRule(WORKSPACE_ID, 42L);

        verify(ruleService).delete(WORKSPACE_ID, 42L);
    }

    @Test
    void testGetDefaultToolNamesListsOnlyTheRegisteredGatedTools() {
        assertThat(facade.getDefaultToolNames()).containsExactly(
            "createProjectDeployment", "deleteAiAgentChannel", "deleteAiAgentElement", "deleteDataTableRow",
            "deleteKnowledgeBase", "deleteKnowledgeBaseDocument", "deleteProject", "deleteProjectDeployment",
            "deleteWorkflow", "dropDataTable", "promoteWorkflow", "publishProject", "rollbackProjectDeployment",
            "toggleProjectDeployment", "updateProjectDeployment");
    }

    @Test
    void testEveryRegisteredToolTheFormerBuiltInSetGatedIsStillGated() {
        List<String> formerBuiltInToolNames = List.of(
            "deleteProject", "deleteWorkflow", "deleteProjectDeployment", "dropDataTable", "deleteDataTableRow",
            "deleteKnowledgeBase", "deleteKnowledgeBaseDocument", "aiAgentUtils_deleteAiSkill", "deleteContextStore",
            "deleteContextStoreSource", "deleteAiAgentChannel", "deleteAiAgentElement", "rollbackProjectDeployment",
            "promoteWorkflow");

        List<String> registeredToolNames = registeredToolNames();

        assertThat(registeredToolNames).isNotEmpty();
        assertThat(registeredToolNames)
            .filteredOn(formerBuiltInToolNames::contains)
            .allMatch(toolApprovalPolicy::isGatedByDefault)
            .allMatch(facade.getDefaultToolNames()::contains);
    }

    @Test
    void testGetDefaultToolNamesListsTheGatedToolsOfTheCatalogs() {
        assertThat(toolNames(askAgent.pinnedToolCallbacks()))
            .doesNotContainAnyElementsOf(facade.getDefaultToolNames());
        assertThat(toolNames(buildAgent.pinnedToolCallbacks()))
            .doesNotContainAnyElementsOf(facade.getDefaultToolNames());
        assertThat(facade.getDefaultToolNames()).contains("deleteProject", "promoteWorkflow");
    }

    private List<String> registeredToolNames() {
        Stream<ToolCallback> catalogToolCallbacks = globalToolCatalogs.stream()
            .flatMap(globalToolCatalog -> globalToolCatalog.toolCallbacks()
                .stream());

        return toolNames(
            Stream.concat(
                Stream.concat(
                    askAgent.pinnedToolCallbacks()
                        .stream(),
                    buildAgent.pinnedToolCallbacks()
                        .stream()),
                catalogToolCallbacks)
                .toList());
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(ToolCallback::getToolDefinition)
            .map(ToolDefinition::name)
            .toList();
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider() {
        ObjectProvider<AiHubGlobalToolCatalog> provider = mock(ObjectProvider.class);

        when(provider.orderedStream()).thenAnswer(invocation -> globalToolCatalogs.stream());

        return provider;
    }

    private static void authenticate(String authority) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "login", "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }
}
