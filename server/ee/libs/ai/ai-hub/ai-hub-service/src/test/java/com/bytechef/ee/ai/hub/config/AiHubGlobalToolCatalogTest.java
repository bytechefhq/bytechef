/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.agui.core.exception.AGUIException;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.core.io.ByteArrayResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubGlobalToolCatalogTest {

    private final AiHubConfiguration configuration = new AiHubConfiguration(
        new ByteArrayResource(new byte[0]), new ByteArrayResource(new byte[0]));

    @Test
    void testCatalogHoldsTheComponentTaskAndTaskDispatcherTools() {
        assertThat(toolNames(catalogToolCallbacks()))
            .contains(
                "listComponents", "searchComponents", "listActions", "getActionDefinition", "getTask", "listTasks",
                "validateTask", "listTaskDispatchers", "getTaskDispatcherDefinition");
    }

    @Test
    void testCatalogHoldsTheDemotedModeTools() {
        AiHubModeToolCallbacks buildToolCallbacks = AiHubAgentFixtures.withBuildWorkflow()
            .buildToolCallbacks();

        assertThat(toolNames(AiHubConfiguration.catalogToolCallbacks(buildToolCallbacks)))
            .contains("getAction", "getTrigger", "getClusterElement", "deleteProject", "createProjectDeployment")
            .doesNotContainAnyElementsOf(buildToolCallbacks.pinnedToolNames());
    }

    @Test
    void testCatalogHasNoDuplicateToolNames() {
        assertThat(toolNames(catalogToolCallbacks())).doesNotHaveDuplicates();
    }

    @Test
    void testCatalogHasNoToolThatIsPinned() throws AGUIException {
        AiHubAgentFixtures fixtures = AiHubAgentFixtures.withBuildWorkflow();

        List<String> askCatalogToolNames = toolNames(
            AiHubConfiguration.catalogToolCallbacks(fixtures.askToolCallbacks()));
        List<String> buildCatalogToolNames = toolNames(
            AiHubConfiguration.catalogToolCallbacks(fixtures.buildToolCallbacks()));

        assertThat(pinnedToolNames(fixtures.askAgent())).doesNotContainAnyElementsOf(askCatalogToolNames);
        assertThat(pinnedToolNames(fixtures.buildAgent())).doesNotContainAnyElementsOf(buildCatalogToolNames);
    }

    @Test
    void testCatalogIsEmptyWithoutContributions() {
        assertThat(AiHubConfiguration.catalogToolCallbacks(new AiHubModeToolCallbacks(List.of()))).isEmpty();
    }

    @Test
    void testEachModeCatalogUsesItsOwnSession() {
        AiHubAgentFixtures fixtures = AiHubAgentFixtures.withBuildWorkflow();

        AiHubGlobalToolCatalog askCatalog = configuration.aiHubAskGlobalToolCatalog(fixtures.askToolCallbacks());
        AiHubGlobalToolCatalog buildCatalog = configuration.aiHubBuildGlobalToolCatalog(
            fixtures.buildToolCallbacks());

        assertThat(askCatalog.sessionId()).isEqualTo(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID);
        assertThat(buildCatalog.sessionId()).isEqualTo(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID);
        assertThat(toolNames(askCatalog.toolCallbacks()))
            .contains("getProject", "listProjectDeployments")
            .doesNotContain("deleteProject", "createProjectDeployment");
        assertThat(toolNames(buildCatalog.toolCallbacks())).contains("deleteProject", "createProjectDeployment");
    }

    private List<ToolCallback> catalogToolCallbacks() {
        return AiHubConfiguration.catalogToolCallbacks(
            AiHubAgentFixtures.withBuildWorkflow()
                .buildToolCallbacks());
    }

    private static List<String> pinnedToolNames(AiHubSpringAIAgent agent) {
        return toolNames(agent.getUnwrappedToolCallbacks());
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
