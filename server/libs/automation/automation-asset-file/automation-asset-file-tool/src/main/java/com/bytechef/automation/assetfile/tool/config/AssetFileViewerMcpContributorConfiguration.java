/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.assetfile.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.automation.assetfile.tool.AssetFileToolCallbacksFactory;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class AssetFileViewerMcpContributorConfiguration {

    static final String FILE_VIEWER_URI = "ui://bytechef/file-viewer";

    @Bean
    McpServerToolCallbackContributor assetFileViewerMcpContributor(
        ObjectProvider<AssetFileFacade> assetFileFacadeProvider,
        ObjectProvider<AssetFileToolChangeGuard> assetFileToolChangeGuardProvider,
        ObjectProvider<WorkspaceFacade> workspaceFacadeProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.ASSET_FILES;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                AssetFileFacade assetFileFacade = assetFileFacadeProvider.getIfAvailable();
                WorkspaceFacade workspaceFacade = workspaceFacadeProvider.getIfAvailable();

                if (assetFileFacade == null || workspaceFacade == null) {
                    return List.of();
                }

                AssetFileToolCallbacksFactory assetFileToolCallbacksFactory = new AssetFileToolCallbacksFactory(
                    assetFileFacade, null, assetFileToolChangeGuardProvider);

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : assetFileToolCallbacksFactory.writeToolCallbacks()) {
                    toolCallbacks.add(new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade));
                }

                return toolCallbacks;
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                if (assetFileFacadeProvider.getIfAvailable() == null) {
                    return Map.of();
                }

                return Map.of(
                    "getAssetFileContent",
                    new McpAppUiDescriptor(
                        FILE_VIEWER_URI, "ByteChef File Viewer",
                        "Read-only file content rendered while asset files are read via MCP tools",
                        "getAssetFileContent shows the content of a text file by its id (listAssetFiles finds the id; both take a workspaceId and an environment)",
                        AssetFileViewerMcpContributorConfiguration::shapeFile));
            }
        };
    }

    private static @Nullable Map<String, Object> shapeFile(String resultText) {
        Map<String, ?> result = JsonUtils.readMap(resultText);

        if (result.containsKey("error") || !result.containsKey("content")) {
            return null;
        }

        Map<String, Object> structuredContent = new LinkedHashMap<>();

        structuredContent.put("name", result.get("name"));
        structuredContent.put("mimeType", result.get("mimeType"));
        structuredContent.put("content", result.get("content"));

        return structuredContent;
    }
}
