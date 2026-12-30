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

package com.bytechef.automation.ai.mcp.tool.config;

import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.tool.McpServerToolCallbacksFactory;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration
public class McpServerToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean({
        McpProjectFacade.class, McpProjectWorkflowFacade.class, ProjectDeploymentFacade.class,
        WorkspaceMcpServerFacade.class
    })
    McpServerToolCallbacksFactory mcpServerToolCallbacksFactory(
        McpProjectFacade mcpProjectFacade, McpProjectWorkflowFacade mcpProjectWorkflowFacade,
        ProjectDeploymentFacade projectDeploymentFacade, WorkspaceMcpServerFacade workspaceMcpServerFacade) {

        return new McpServerToolCallbacksFactory(
            mcpProjectFacade, mcpProjectWorkflowFacade, projectDeploymentFacade, workspaceMcpServerFacade);
    }
}
