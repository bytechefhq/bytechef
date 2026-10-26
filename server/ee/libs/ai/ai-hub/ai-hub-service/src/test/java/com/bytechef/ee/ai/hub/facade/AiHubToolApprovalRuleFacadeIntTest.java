/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.agui.core.exception.AGUIException;
import com.bytechef.ee.ai.hub.agent.AiHubAgents;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.config.AiHubAgentFixtures;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubToolApprovalRuleFacadeIntTest {

    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubToolApprovalRuleRepository ruleRepository;

    private AiHubSpringAIAgent askAgent;
    private AiHubSpringAIAgent buildAgent;
    private AiHubToolApprovalRuleFacadeImpl facade;
    private List<AiHubGlobalToolCatalog> globalToolCatalogs;
    private AiHubToolApprovalPolicy toolApprovalPolicy;

    @BeforeEach
    public void beforeEach() throws AGUIException {
        AiHubAgentFixtures fixtures = AiHubAgentFixtures.withBuildWorkflow();

        askAgent = fixtures.askAgent();
        buildAgent = fixtures.buildAgent();
        globalToolCatalogs = List.of(fixtures.askGlobalToolCatalog(), fixtures.buildGlobalToolCatalog());

        toolApprovalPolicy = new AiHubToolApprovalPolicy(
            fixtures.agentToolCallbackContributorProvider(), ruleRepository);

        facade = new AiHubToolApprovalRuleFacadeImpl(
            new AiHubAgents(List.of(askAgent, buildAgent)), globalToolCatalogProvider(),
            new AiHubToolApprovalRuleServiceImpl(ruleRepository), toolApprovalPolicy);
    }

    @AfterEach
    public void afterEach() {
        ruleRepository.deleteAll();
    }

    @Test
    public void testGetRulesReturnsTheWorkspaceRulesForAViewer() {
        AiHubToolApprovalRule rule = saveRule(WORKSPACE_ID, "deleteProject");

        saveRule(OTHER_WORKSPACE_ID, "deleteWorkflow");

        assertThat(facade.getRules(WORKSPACE_ID)).extracting(AiHubToolApprovalRule::getId)
            .containsExactly(rule.getId());
    }

    @Test
    public void testCreateRuleRejectsBlankToolName() {
        assertThatThrownBy(() -> facade.createRule(WORKSPACE_ID, "   ", AiHubToolApprovalRule.Mode.REQUIRE))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(ruleRepository.count()).isZero();
    }

    @Test
    public void testCreateRuleSavesACatalogRuleWithTheWorkspaceIdFromTheArgument() {
        AiHubToolApprovalRule savedRule = facade.createRule(
            WORKSPACE_ID, " deleteProject ", AiHubToolApprovalRule.Mode.REQUIRE);

        assertThat(savedRule.getId()).isNotNull();

        AiHubToolApprovalRule persistedRule = ruleRepository.findById(savedRule.getId())
            .orElseThrow();

        assertThat(persistedRule.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(persistedRule.getToolName()).isEqualTo("deleteProject");
        assertThat(persistedRule.getMode()).isEqualTo(AiHubToolApprovalRule.Mode.REQUIRE);
    }

    @Test
    public void testDeleteRuleDeletesTheWorkspaceRule() {
        AiHubToolApprovalRule rule = saveRule(WORKSPACE_ID, "deleteProject");

        facade.deleteRule(WORKSPACE_ID, rule.getId());

        assertThat(ruleRepository.findById(rule.getId())).isEmpty();
    }

    @Test
    public void testDeleteRuleOfAnotherWorkspaceIsNotFound() {
        AiHubToolApprovalRule rule = saveRule(OTHER_WORKSPACE_ID, "deleteProject");

        assertThatThrownBy(() -> facade.deleteRule(WORKSPACE_ID, rule.getId()))
            .isInstanceOf(NotFoundException.class);

        assertThat(ruleRepository.findById(rule.getId())).isPresent();
    }

    @Test
    public void testGetDefaultToolNamesListsOnlyTheRegisteredGatedTools() {
        assertThat(facade.getDefaultToolNames()).containsExactly(
            "createProjectDeployment", "deleteAiAgentChannel", "deleteAiAgentElement", "deleteProject",
            "deleteProjectDeployment", "deleteWorkflow", "promoteWorkflow", "publishProject",
            "rollbackProjectDeployment", "toggleProjectDeployment", "updateProjectDeployment");
    }

    @Test
    public void testGetDefaultToolNamesListsTheGatedToolsOfTheCatalogs() {
        assertThat(toolNames(askAgent.getUnwrappedToolCallbacks()))
            .doesNotContainAnyElementsOf(facade.getDefaultToolNames());
        assertThat(toolNames(buildAgent.getUnwrappedToolCallbacks()))
            .doesNotContainAnyElementsOf(facade.getDefaultToolNames());
        assertThat(facade.getDefaultToolNames()).contains("deleteProject", "promoteWorkflow");
    }

    @Test
    public void testGetDefaultToolNamesIgnoresWorkspaceRules() {
        saveRule(WORKSPACE_ID, "createProject");

        assertThat(facade.getDefaultToolNames()).doesNotContain("createProject");
    }

    @Test
    public void testEveryRegisteredToolTheFormerBuiltInSetGatedIsStillGated() {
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

    private List<String> registeredToolNames() {
        Stream<ToolCallback> catalogToolCallbacks = globalToolCatalogs.stream()
            .flatMap(globalToolCatalog -> globalToolCatalog.toolCallbacks()
                .stream());

        return toolNames(
            Stream.concat(
                Stream.concat(
                    askAgent.getUnwrappedToolCallbacks()
                        .stream(),
                    buildAgent.getUnwrappedToolCallbacks()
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

    private AiHubToolApprovalRule saveRule(long workspaceId, String toolName) {
        AiHubToolApprovalRule rule = new AiHubToolApprovalRule();

        rule.setWorkspaceId(workspaceId);
        rule.setToolName(toolName);
        rule.setMode(AiHubToolApprovalRule.Mode.REQUIRE);

        return ruleRepository.save(rule);
    }
}
