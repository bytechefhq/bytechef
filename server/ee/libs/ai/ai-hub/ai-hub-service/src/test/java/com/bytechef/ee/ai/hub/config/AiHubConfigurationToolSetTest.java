/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.automation.ai.tool.WorkspaceScopedSubAgentToolCallback;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.NonEmptyToolCallback;
import com.bytechef.ee.ai.hub.approval.AiHubApprovalGateToolCallback;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubConfigurationToolSetTest {

    @Test
    void testAskPinsOnlyItsCoreTools() throws AGUIException {
        AiHubSpringAIAgent askAgent = AiHubAgentFixtures.withBuildWorkflow()
            .askAgent();

        assertThat(toolNames(askAgent)).containsExactlyInAnyOrder(
            "aggregateDataTable", "askUserQuestion", "checkWorkflow", "describeComponentToolParameters",
            "explainCodeWorkflow", "explainCustomComponent", "getAiAgent", "getAssetFileContent", "getWorkflow",
            "listAiAgents", "listApiCollections", "listAssetFiles", "listComponentRules", "listDataTables",
            "listKnowledgeBases", "listProjects", "listWorkflows", "openAiAgentTab", "openCodeWorkflowTab",
            "openCustomComponentTab", "openWorkflowChatTab", "openWorkflowTab", "proposeComponentRuleCondition",
            "queryDataTable", "queryKnowledgeBase", "searchAiAgentReferences", "searchAiAgentTools", "searchProjects",
            "searchWorkflows");
    }

    @Test
    void testAskCatalogHoldsTheDemotedReadTools() {
        AiHubModeToolCallbacks askToolCallbacks = AiHubAgentFixtures.withBuildWorkflow()
            .askToolCallbacks();

        assertThat(toolNames(askToolCallbacks.unpinned())).contains(
            "getProject", "getProjectStatus", "listWorkflowExecutions", "getWorkflowExecution", "getAction",
            "getTrigger", "getClusterElement", "searchDocs", "listProjectDeployments", "listConnectionsForComponent",
            "lookupActionPropertyOptions", "lookupTriggerPropertyOptions", "lookupClusterElementPropertyOptions");
    }

    @Test
    void testAskToolsAreReadOnly() {
        AiHubModeToolCallbacks askToolCallbacks = AiHubAgentFixtures.withBuildWorkflow()
            .askToolCallbacks();

        assertThat(contributedToolNames(askToolCallbacks.toolCallbacks())).doesNotContain(
            "createProject", "deleteProject", "createProjectDeployment", "selectConnection", "buildWorkflow",
            "updateWorkflow", "listChatWorkflows", "createWorkflowChat", "createAiAgent", "addAiAgentElement",
            "deleteAiAgentChannel", "importWorkflow", "buildCustomComponent",
            "buildCodeWorkflow");
    }

    @Test
    void testAskRequestsOnlyTheReadOnlyDelegatesFromTheAskSubAgents() {
        AiHubAgentFixtures fixtures = AiHubAgentFixtures.withBuildWorkflow();

        fixtures.askToolCallbacks();

        verify(fixtures.agentToolCatalog).getByScope(
            eq(AgentToolScope.AI_HUB_ASK), eq(AgentToolVariant.ASK), any(), any());
        verify(fixtures.agentToolCatalog, never()).getByScope(
            any(AgentToolScope.class), eq(AgentToolVariant.BUILD), any(), any());
    }

    @Test
    void testAskDelegatesAreWorkspaceScoped() throws AGUIException {
        AiHubSpringAIAgent askAgent = AiHubAgentFixtures.withBuildWorkflow()
            .askAgent();

        assertThat(askAgent.pinnedToolCallbacks())
            .filteredOn(
                toolCallback -> Set.of("explainCustomComponent", "explainCodeWorkflow")
                    .contains(toolCallback.getToolDefinition()
                        .name()))
            .hasSize(2)
            .allSatisfy(toolCallback -> assertThat(toolCallback).isInstanceOf(
                WorkspaceScopedSubAgentToolCallback.class));
    }

    @Test
    void testBuildPinsOnlyItsCoreTools() throws AGUIException {
        AiHubSpringAIAgent buildAgent = AiHubAgentFixtures.withBuildWorkflow()
            .buildAgent();

        assertThat(toolNames(buildAgent)).containsExactlyInAnyOrder(
            "addAiAgentChannel", "addAiAgentElement", "addDataTableColumn", "addDataTableRow",
            "addKnowledgeBaseDocument", "aggregateDataTable", "askUserQuestion", "buildCodeWorkflow",
            "buildCustomComponent", "buildWorkflow", "checkWorkflow",
            "cloneAssetFile", "cloneDataTable", "cloneKnowledgeBase", "createAiAgent", "createApiCollection",
            "createAssetFile", "createAssetFileFromUrl", "createBinaryAssetFile", "createComponentRule",
            "createConnection", "createDataTable", "createDataTableFromCsv", "createKnowledgeBase", "createProject",
            "createProjectWorkflow", "describeComponentToolParameters", "getAiAgent", "getAssetFileContent",
            "getWorkflow", "importWorkflow", "listAiAgents", "listApiCollections", "listAssetFiles",
            "listComponentRules", "listConnectionsForComponent", "listDataTables", "listKnowledgeBases", "listProjects",
            "listWorkflows", "openAiAgentTab", "openCodeWorkflowTab", "openCustomComponentTab", "openWorkflowChatTab",
            "openWorkflowTab", "proposeComponentRuleCondition", "queryDataTable", "queryKnowledgeBase",
            "saveWorkflowTestConnection",
            "searchAiAgentReferences", "searchAiAgentTools", "searchProjects", "searchWorkflows",
            "selectClusterElementPropertyOption", "selectConnection", "selectPropertyOption",
            "selectTriggerPropertyOption", "updateAiAgent", "updateAiAgentElement", "updateAiAgentSettings",
            "updateAssetFileContent", "updateDataTableRow");
    }

    @Test
    void testBuildCatalogHoldsTheDemotedTools() {
        AiHubModeToolCallbacks buildToolCallbacks = AiHubAgentFixtures.withBuildWorkflow()
            .buildToolCallbacks();

        assertThat(toolNames(buildToolCallbacks.unpinned())).contains(
            "getProject", "getProjectStatus", "updateProject", "publishProject", "deleteProject", "deleteWorkflow",
            "listWorkflowExecutions", "getWorkflowExecution", "getAction", "getTrigger", "getClusterElement",
            "searchDocs", "listProjectDeployments", "createProjectDeployment", "updateProjectDeployment",
            "deleteProjectDeployment", "rollbackProjectDeployment", "toggleProjectDeployment", "promoteWorkflow",
            "lookupActionPropertyOptions", "lookupTriggerPropertyOptions", "lookupClusterElementPropertyOptions",
            "listChatWorkflows", "createWorkflowChat", "deleteAiAgentChannel", "deleteAiAgentElement",
            "deleteDataTableRow", "deleteKnowledgeBase", "deleteKnowledgeBaseDocument", "dropDataTable");
    }

    @Test
    void testBuildToolsAuthorThroughBuildWorkflowOnly() {
        AiHubModeToolCallbacks buildToolCallbacks = AiHubAgentFixtures.withBuildWorkflow()
            .buildToolCallbacks();

        assertThat(contributedToolNames(buildToolCallbacks.toolCallbacks())).doesNotContain("updateWorkflow");
    }

    @Test
    void testBuildToolsIncludeEveryAskTool() {
        AiHubAgentFixtures fixtures = AiHubAgentFixtures.withBuildWorkflow();

        AiHubModeToolCallbacks askToolCallbacks = fixtures.askToolCallbacks();
        AiHubModeToolCallbacks buildToolCallbacks = fixtures.buildToolCallbacks();

        assertThat(contributedToolNames(buildToolCallbacks.toolCallbacks()))
            .containsAll(withoutAskOnlyDelegates(contributedToolNames(askToolCallbacks.toolCallbacks())));
        assertThat(toolNames(buildToolCallbacks.pinned()))
            .containsAll(withoutAskOnlyDelegates(toolNames(askToolCallbacks.pinned())));
    }

    @Test
    void testBuildReplacesEachAskOnlyDelegateWithItsBuildDelegate() {
        AiHubModeToolCallbacks buildToolCallbacks = AiHubAgentFixtures.withBuildWorkflow()
            .buildToolCallbacks();

        assertThat(toolNames(buildToolCallbacks.pinned()))
            .contains("buildCustomComponent", "buildCodeWorkflow")
            .doesNotContain("explainCustomComponent", "explainCodeWorkflow");
    }

    @Test
    void testToolNamesAreUniquePerAgent() {
        AiHubAgentFixtures fixtures = AiHubAgentFixtures.withBuildWorkflow();

        AiHubModeToolCallbacks askToolCallbacks = fixtures.askToolCallbacks();
        AiHubModeToolCallbacks buildToolCallbacks = fixtures.buildToolCallbacks();

        assertThat(contributedToolNames(askToolCallbacks.toolCallbacks())).doesNotHaveDuplicates();
        assertThat(contributedToolNames(buildToolCallbacks.toolCallbacks())).doesNotHaveDuplicates();
    }

    @Test
    void testAgentToolsAreWorkspaceScoped() throws AGUIException {
        AiHubSpringAIAgent buildAgent = AiHubAgentFixtures.withBuildWorkflow()
            .buildAgent();

        assertThat(buildAgent.pinnedToolCallbacks())
            .filteredOn(
                toolCallback -> Set.of("buildWorkflow", "importWorkflow", "buildCustomComponent", "buildCodeWorkflow")
                    .contains(toolCallback.getToolDefinition()
                        .name()))
            .hasSize(4)
            .allSatisfy(toolCallback -> assertThat(toolCallback).isInstanceOf(
                WorkspaceScopedSubAgentToolCallback.class));
    }

    @Test
    void testEveryBuildToolPassesThroughTheApprovalWrapper() throws Exception {
        AiHubSpringAIAgent buildAgent = AiHubAgentFixtures.withBuildWorkflow()
            .buildAgent();

        List<ToolCallback> toolCallbacks = buildAgent.toolCallbacks();

        assertThat(toolCallbacks).hasSameSizeAs(buildAgent.pinnedToolCallbacks());

        for (ToolCallback toolCallback : toolCallbacks) {
            assertThat(toolCallback).isInstanceOf(RehydrateContextToolCallback.class);

            ToolCallback gated = delegateOf(toolCallback);

            assertThat(gated).isInstanceOf(AiHubApprovalGateToolCallback.class);
            assertThat(((AiHubApprovalGateToolCallback) gated).getDelegate()).isInstanceOf(NonEmptyToolCallback.class);
        }
    }

    @Test
    void testEveryAskToolPassesThroughTheApprovalWrapper() throws Exception {
        AiHubSpringAIAgent askAgent = AiHubAgentFixtures.withBuildWorkflow()
            .askAgent();

        for (ToolCallback toolCallback : askAgent.toolCallbacks()) {
            assertThat(toolCallback).isInstanceOf(RehydrateContextToolCallback.class);
            assertThat(delegateOf(toolCallback)).isInstanceOf(AiHubApprovalGateToolCallback.class);
        }
    }

    @Test
    void testStartupFailsWithoutSubAgentTools() {
        AiHubAgentFixtures fixtures = new AiHubAgentFixtures(Set.of());

        assertThatThrownBy(fixtures::buildAgent)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("bytechef.ai.hub.enabled")
            .hasMessageContaining("bytechef.ai.copilot.enabled");
    }

    private static List<String> withoutAskOnlyDelegates(List<String> toolNames) {
        return toolNames.stream()
            .filter(toolName -> !AiHubAgentFixtures.SCOPED_TOOL_NAMES.get(AgentToolScope.AI_HUB_ASK)
                .contains(toolName))
            .toList();
    }

    private static List<String> toolNames(AiHubSpringAIAgent agent) {
        return toolNames(agent.pinnedToolCallbacks());
    }

    private static List<String> contributedToolNames(List<ContributedToolCallback> contributedToolCallbacks) {
        return contributedToolCallbacks.stream()
            .map(ContributedToolCallback::name)
            .toList();
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }

    private static ToolCallback delegateOf(ToolCallback rehydrateContextToolCallback) throws Exception {
        Field field = RehydrateContextToolCallback.class.getDeclaredField("delegate");

        field.setAccessible(true);

        return (ToolCallback) field.get(rehydrateContextToolCallback);
    }
}
