/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionToolCallbacksFactory;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class ApiCollectionMcpContributorConfiguration {

    private static final Set<String> VIEWER_TOOL_NAMES = Set.of("getApiCollection", "listApiCollections");

    @Bean
    McpServerToolCallbackContributor apiCollectionFlatCrudMcpContributor(
        ObjectProvider<ApiCollectionToolCallbacksFactory> apiCollectionToolCallbacksFactoryProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.API_PLATFORM;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory =
                    apiCollectionToolCallbacksFactoryProvider.getIfAvailable();

                if (apiCollectionToolCallbacksFactory == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : apiCollectionToolCallbacksFactory.writeToolCallbacks()) {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    if (VIEWER_TOOL_NAMES.contains(toolDefinition.name())) {
                        continue;
                    }

                    toolCallbacks.add(toolCallback);
                }

                return toolCallbacks;
            }
        };
    }
}
