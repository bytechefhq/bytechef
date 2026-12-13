/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApiCollectionMcpContributorConfigurationTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ApiCollectionToolCallbacksFactoryConfiguration.class))
        .withUserConfiguration(ApiCollectionAgentConfiguration.class, ApiCollectionMcpContributorConfiguration.class)
        .withBean(ProjectFacade.class, () -> mock(ProjectFacade.class))
        .withBean(WorkspaceFacade.class, () -> mock(WorkspaceFacade.class))
        .withPropertyValues("bytechef.edition=ee");

    @Test
    void testContributesTheToolsWhenCopilotAndAiHubAreDisabled() {
        applicationContextRunner
            .withBean(ApiCollectionFacade.class, () -> mock(ApiCollectionFacade.class))
            .run(context -> {
                assertThat(context).doesNotHaveBean(ApiCollectionAgentConfiguration.class);

                McpServerToolCallbackContributor mcpServerToolCallbackContributor = context.getBean(
                    McpServerToolCallbackContributor.class);

                List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

                assertThat(toolCallbacks)
                    .extracting(ToolCallback::getToolDefinition)
                    .extracting(ToolDefinition::name)
                    .containsExactlyInAnyOrder("createApiCollection", "listApiCollections");

                for (ToolCallback toolCallback : toolCallbacks) {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    if ("listApiCollections".equals(toolDefinition.name())) {
                        assertThat(toolCallback).isInstanceOf(WorkspaceScopedFlatToolCallback.class);
                        assertThat(toolDefinition.inputSchema()).contains("workspaceId");
                    } else {
                        assertThat(toolDefinition.inputSchema()).doesNotContain("workspaceId");
                    }
                }
            });
    }

    @Test
    void testContributesNothingWithoutTheApiCollectionFacade() {
        applicationContextRunner.run(context -> {
            McpServerToolCallbackContributor mcpServerToolCallbackContributor = context.getBean(
                McpServerToolCallbackContributor.class);

            assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
        });
    }
}
