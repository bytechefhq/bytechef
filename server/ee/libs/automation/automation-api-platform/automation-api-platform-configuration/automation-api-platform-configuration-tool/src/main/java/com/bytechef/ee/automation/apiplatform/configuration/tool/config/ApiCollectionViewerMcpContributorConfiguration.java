/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.tool.GetApiCollectionToolCallback;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ListApiCollectionsToolCallback;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class ApiCollectionViewerMcpContributorConfiguration {

    static final String API_COLLECTION_VIEWER_URI = "ui://bytechef/api-collection-viewer";

    @Bean
    McpServerToolCallbackContributor apiCollectionViewerMcpContributor(
        ApiCollectionFacade apiCollectionFacade, ProjectWorkflowFacade projectWorkflowFacade,
        WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.API_PLATFORM;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(
                    new WorkspaceScopedFlatToolCallback(
                        new ListApiCollectionsToolCallback(apiCollectionFacade), workspaceFacade),
                    new WorkspaceScopedFlatToolCallback(
                        new GetApiCollectionToolCallback(apiCollectionFacade, projectWorkflowFacade),
                        workspaceFacade));
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    "getApiCollection",
                    new McpAppUiDescriptor(
                        API_COLLECTION_VIEWER_URI, "ByteChef API Collection Viewer",
                        "Read-only API collection endpoints rendered while API collections are read via MCP tools",
                        "getApiCollection shows an API collection's endpoints with their HTTP method, path, linked workflow and enabled state by its apiCollectionId (it takes a workspaceId and an environment; listApiCollections finds the id)",
                        ApiCollectionViewerMcpContributorConfiguration::shapeApiCollection));
            }
        };
    }

    static @Nullable Map<String, Object> shapeApiCollection(String resultText) {
        Object result = JsonUtils.read(resultText);

        if (!(result instanceof Map<?, ?> resultMap) || !(resultMap.get("endpoints") instanceof List<?>)) {
            return null;
        }

        Map<String, Object> structuredContent = new LinkedHashMap<>();

        resultMap.forEach((key, value) -> structuredContent.put(String.valueOf(key), value));

        return structuredContent;
    }
}
