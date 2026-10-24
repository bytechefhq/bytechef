/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.agui.core.exception.AGUIException;
import com.bytechef.automation.ai.tool.WorkspaceScopedSubAgentToolCallback;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.tool.NonEmptyToolCallback;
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
    void testAskToolsAreReadOnly() throws AGUIException {
        AiHubSpringAIAgent askAgent = AiHubAgentFixtures.withBuildWorkflow()
            .askAgent();

        assertThat(toolNames(askAgent))
            .contains(
                "listProjects", "getWorkflow", "listProjectDeployments", "listConnectionsForComponent",
                "askUserQuestion", "openWorkflowTab", "openWorkflowChatTab", "listWorkflowExecutions",
                "getWorkflowExecution", "getAction", "getTrigger", "getClusterElement", "checkWorkflow",
                "searchDocs")
            .doesNotContain(
                "createProject", "deleteProject", "createProjectDeployment", "selectConnection", "buildWorkflow",
                "updateWorkflow", "listChatWorkflows", "createWorkflowChat", "listComponents", "getActionDefinition");
    }

    @Test
    void testBuildToolsAuthorThroughBuildWorkflowOnly() throws AGUIException {
        AiHubSpringAIAgent buildAgent = AiHubAgentFixtures.withBuildWorkflow()
            .buildAgent();

        assertThat(toolNames(buildAgent))
            .contains(
                "createProject", "createProjectWorkflow", "deleteWorkflow", "createProjectDeployment",
                "promoteWorkflow", "selectConnection", "createConnection", "buildWorkflow", "importWorkflow",
                "openWorkflowTab", "openWorkflowChatTab", "listChatWorkflows", "createWorkflowChat")
            .doesNotContain("updateWorkflow");
    }

    @Test
    void testBuildToolsIncludeEveryAskTool() throws AGUIException {
        AiHubAgentFixtures aiHubAgentFixtures = AiHubAgentFixtures.withBuildWorkflow();

        assertThat(toolNames(aiHubAgentFixtures.buildAgent())).containsAll(toolNames(aiHubAgentFixtures.askAgent()));
    }

    @Test
    void testToolNamesAreUniquePerAgent() throws AGUIException {
        AiHubAgentFixtures aiHubAgentFixtures = AiHubAgentFixtures.withBuildWorkflow();

        assertThat(toolNames(aiHubAgentFixtures.askAgent())).doesNotHaveDuplicates();
        assertThat(toolNames(aiHubAgentFixtures.buildAgent())).doesNotHaveDuplicates();
    }

    @Test
    void testAgentToolsAreWorkspaceScoped() throws AGUIException {
        AiHubSpringAIAgent buildAgent = AiHubAgentFixtures.withBuildWorkflow()
            .buildAgent();

        assertThat(buildAgent.getUnwrappedToolCallbacks())
            .filteredOn(toolCallback -> Set.of("buildWorkflow", "importWorkflow")
                .contains(toolCallback.getToolDefinition()
                    .name()))
            .hasSize(2)
            .allSatisfy(toolCallback -> assertThat(toolCallback).isInstanceOf(
                WorkspaceScopedSubAgentToolCallback.class));
    }

    @Test
    void testEveryBuildToolPassesThroughTheApprovalWrapper() throws Exception {
        AiHubSpringAIAgent buildAgent = AiHubAgentFixtures.withBuildWorkflow()
            .buildAgent();

        List<ToolCallback> toolCallbacks = buildAgent.getToolCallbacks();

        assertThat(toolCallbacks).hasSameSizeAs(buildAgent.getUnwrappedToolCallbacks());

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

        for (ToolCallback toolCallback : askAgent.getToolCallbacks()) {
            assertThat(toolCallback).isInstanceOf(RehydrateContextToolCallback.class);
            assertThat(delegateOf(toolCallback)).isInstanceOf(AiHubApprovalGateToolCallback.class);
        }
    }

    @Test
    void testStartupFailsWithoutSubAgentTools() {
        AiHubAgentFixtures aiHubAgentFixtures = new AiHubAgentFixtures(Set.of());

        assertThatThrownBy(aiHubAgentFixtures::buildAgent)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("bytechef.ai.hub.enabled");
    }

    private static List<String> toolNames(AiHubSpringAIAgent aiHubSpringAIAgent) {
        return aiHubSpringAIAgent.getUnwrappedToolCallbacks()
            .stream()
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
