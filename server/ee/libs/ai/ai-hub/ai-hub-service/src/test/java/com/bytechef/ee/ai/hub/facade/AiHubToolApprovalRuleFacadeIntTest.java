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
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRuleRepository;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalRuleServiceImpl;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.exception.NotFoundException;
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
    private AiHubToolApprovalRuleRepository aiHubToolApprovalRuleRepository;

    private AiHubSpringAIAgent askAgent;
    private AiHubSpringAIAgent buildAgent;
    private AiHubToolApprovalRuleFacadeImpl aiHubToolApprovalRuleFacade;
    private List<AiHubGlobalToolCatalog> globalToolCatalogs;
    private AiHubToolApprovalPolicy aiHubToolApprovalPolicy;

    @BeforeEach
    public void beforeEach() throws AGUIException {
        AiHubAgentFixtures aiHubAgentFixtures = AiHubAgentFixtures.withBuildWorkflow()
            .withToolSearch();

        askAgent = aiHubAgentFixtures.askAgent();
        buildAgent = aiHubAgentFixtures.buildAgent();
        globalToolCatalogs =
            List.of(aiHubAgentFixtures.askGlobalToolCatalog(), aiHubAgentFixtures.buildGlobalToolCatalog());

        aiHubToolApprovalPolicy = new AiHubToolApprovalPolicy(
            aiHubAgentFixtures.agentToolCallbackContributorProvider(), aiHubToolApprovalRuleRepository);

        aiHubToolApprovalRuleFacade = new AiHubToolApprovalRuleFacadeImpl(
            new AiHubAgents(List.of(askAgent, buildAgent)), globalToolCatalogProvider(),
            new AiHubToolApprovalRuleServiceImpl(aiHubToolApprovalRuleRepository), aiHubToolApprovalPolicy);
    }

    @AfterEach
    public void afterEach() {
        aiHubToolApprovalRuleRepository.deleteAll();
    }

    @Test
    public void testGetRulesReturnsTheWorkspaceRulesForAViewer() {
        AiHubToolApprovalRule aiHubToolApprovalRule = saveRule(WORKSPACE_ID, "deleteProject");

        saveRule(OTHER_WORKSPACE_ID, "deleteWorkflow");

        assertThat(aiHubToolApprovalRuleFacade.getRules(WORKSPACE_ID)).extracting(AiHubToolApprovalRule::getId)
            .containsExactly(aiHubToolApprovalRule.getId());
    }

    @Test
    public void testCreateRuleRejectsBlankToolName() {
        assertThatThrownBy(
            () -> aiHubToolApprovalRuleFacade.createRule(WORKSPACE_ID, "   ", AiHubToolApprovalRule.Mode.REQUIRE))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(aiHubToolApprovalRuleRepository.count()).isZero();
    }

    @Test
    public void testCreateRuleSavesACatalogRuleWithTheWorkspaceIdFromTheArgument() {
        AiHubToolApprovalRule savedRule = aiHubToolApprovalRuleFacade.createRule(
            WORKSPACE_ID, " deleteProject ", AiHubToolApprovalRule.Mode.REQUIRE);

        assertThat(savedRule.getId()).isNotNull();

        AiHubToolApprovalRule persistedRule = aiHubToolApprovalRuleRepository.findById(savedRule.getId())
            .orElseThrow();

        assertThat(persistedRule.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(persistedRule.getToolName()).isEqualTo("deleteProject");
        assertThat(persistedRule.getMode()).isEqualTo(AiHubToolApprovalRule.Mode.REQUIRE);
    }

    @Test
    public void testCreateRuleRefusesToExemptAToolThatAlwaysNeedsApproval() {
        for (String toolName : List.of(
            "createByteChefApp", "publishProjectWithApps", "requestByteChefAppChange", "updateByteChefAppPlan",
            " createByteChefApp ")) {

            assertThatThrownBy(
                () -> aiHubToolApprovalRuleFacade.createRule(
                    WORKSPACE_ID, toolName, AiHubToolApprovalRule.Mode.EXEMPT))
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessage(
                            "The tool %s always needs the approval of a person and cannot be exempted",
                            toolName.trim());
        }

        assertThat(aiHubToolApprovalRuleRepository.count()).isZero();
    }

    @Test
    public void testCreateRuleStillExemptsOtherToolsAndRequiresTheAppTools() {
        aiHubToolApprovalRuleFacade.createRule(WORKSPACE_ID, "publishProject", AiHubToolApprovalRule.Mode.EXEMPT);
        aiHubToolApprovalRuleFacade.createRule(WORKSPACE_ID, "createByteChefApp", AiHubToolApprovalRule.Mode.REQUIRE);

        assertThat(aiHubToolApprovalRuleRepository.findAllByWorkspaceId(WORKSPACE_ID))
            .extracting(AiHubToolApprovalRule::getToolName)
            .containsExactlyInAnyOrder("createByteChefApp", "publishProject");
    }

    @Test
    public void testDeleteRuleDeletesTheWorkspaceRule() {
        AiHubToolApprovalRule aiHubToolApprovalRule = saveRule(WORKSPACE_ID, "deleteProject");

        aiHubToolApprovalRuleFacade.deleteRule(WORKSPACE_ID, aiHubToolApprovalRule.getId());

        assertThat(aiHubToolApprovalRuleRepository.findById(aiHubToolApprovalRule.getId())).isEmpty();
    }

    @Test
    public void testDeleteRuleOfAnotherWorkspaceIsNotFound() {
        AiHubToolApprovalRule aiHubToolApprovalRule = saveRule(OTHER_WORKSPACE_ID, "deleteProject");

        assertThatThrownBy(() -> aiHubToolApprovalRuleFacade.deleteRule(WORKSPACE_ID, aiHubToolApprovalRule.getId()))
            .isInstanceOf(NotFoundException.class);

        assertThat(aiHubToolApprovalRuleRepository.findById(aiHubToolApprovalRule.getId())).isPresent();
    }

    @Test
    public void testGetDefaultToolNamesListsOnlyTheRegisteredGatedTools() {
        assertThat(aiHubToolApprovalRuleFacade.getDefaultToolNames()).containsExactly(
            "createByteChefApp", "createComponentRule", "createProjectDeployment", "deleteAiAgentChannel",
            "deleteAiAgentElement",
            "deleteAiAgentEvalItem",
            "deleteDataSync", "deleteDataTableColumn", "deleteDataTableRow", "deleteKnowledgeBase",
            "deleteKnowledgeBaseDocument", "deleteProject",
            "deleteProjectDeployment",
            "deleteWorkflow", "dropDataTable", "promoteWorkflow", "publishProject", "publishProjectWithApps",
            "requestByteChefAppChange", "rollbackProjectDeployment", "runDataSyncDeployment", "startAiAgentEvalRun",
            "toggleProjectDeployment", "updateApiConnector",
            "updateApiConnectorEndpoints", "updateByteChefAppPlan", "updateComponentRule",
            "updateProjectDeployment", "updateProjectDeploymentWorkflow");
    }

    @Test
    public void testGetDefaultToolNamesListsTheGatedToolsOfTheCatalogs() {
        List<String> defaultToolNames = aiHubToolApprovalRuleFacade.getDefaultToolNames();

        assertThat(toolNames(askAgent.getUnwrappedToolCallbacks()))
            .doesNotContainAnyElementsOf(defaultToolNames);
        assertThat(toolNames(buildAgent.getUnwrappedToolCallbacks()))
            .filteredOn(defaultToolNames::contains)
            .containsExactlyInAnyOrder(
                "createByteChefApp", "createComponentRule", "requestByteChefAppChange", "updateComponentRule");
        assertThat(defaultToolNames).contains("deleteProject", "promoteWorkflow");
    }

    @Test
    public void testGetDefaultToolNamesIgnoresWorkspaceRules() {
        saveRule(WORKSPACE_ID, "createProject");

        assertThat(aiHubToolApprovalRuleFacade.getDefaultToolNames()).doesNotContain("createProject");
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
            .allMatch(aiHubToolApprovalPolicy::isGatedByDefault)
            .allMatch(aiHubToolApprovalRuleFacade.getDefaultToolNames()::contains);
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
        AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

        aiHubToolApprovalRule.setWorkspaceId(workspaceId);
        aiHubToolApprovalRule.setToolName(toolName);
        aiHubToolApprovalRule.setMode(AiHubToolApprovalRule.Mode.REQUIRE);

        return aiHubToolApprovalRuleRepository.save(aiHubToolApprovalRule);
    }
}
