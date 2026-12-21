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

package com.bytechef.automation.ai.a2a.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolCallbacksFactory;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class A2aServerMcpContributorConfiguration {

    @Bean
    McpServerToolCallbackContributor a2aServerMcpContributor(
        ObjectProvider<A2aServerToolCallbacksFactory> a2aServerToolCallbacksFactoryProvider,
        ObjectProvider<WorkspaceFacade> workspaceFacadeProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.MCP_AND_A2A_SERVERS;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                A2aServerToolCallbacksFactory a2aServerToolCallbacksFactory =
                    a2aServerToolCallbacksFactoryProvider.getIfAvailable();
                WorkspaceFacade workspaceFacade = workspaceFacadeProvider.getIfAvailable();

                if (a2aServerToolCallbacksFactory == null || workspaceFacade == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : a2aServerToolCallbacksFactory.writeToolCallbacks()) {
                    toolCallbacks.add(new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade));
                }

                return toolCallbacks;
            }
        };
    }
}
