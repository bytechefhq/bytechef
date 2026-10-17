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

package com.bytechef.automation.configuration.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.tool.ClusterElementTools;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ScriptTools;
import com.bytechef.automation.configuration.tool.WorkspaceTools;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * @author Ivica Cardic
 */
@Configuration
public class ProjectMcpContributorConfiguration {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    McpServerToolCallbackContributor projectMcpContributor(
        ObjectProvider<ProjectTools> projectToolsProvider,
        ObjectProvider<ProjectWorkflowLifecycleTools> projectWorkflowLifecycleToolsProvider,
        ObjectProvider<ComponentTools> componentToolsProvider, ObjectProvider<TaskTools> taskToolsProvider,
        ObjectProvider<TaskDispatcherTools> taskDispatcherToolsProvider,
        ObjectProvider<ScriptTools> scriptToolsProvider,
        ObjectProvider<ClusterElementTools> clusterElementToolsProvider,
        ObjectProvider<WorkspaceTools> workspaceToolsProvider) {

        return () -> {
            List<Object> tools = new ArrayList<>();

            projectToolsProvider.ifAvailable(tools::add);
            projectWorkflowLifecycleToolsProvider.ifAvailable(tools::add);
            componentToolsProvider.ifAvailable(tools::add);
            taskToolsProvider.ifAvailable(tools::add);
            taskDispatcherToolsProvider.ifAvailable(tools::add);
            scriptToolsProvider.ifAvailable(tools::add);
            clusterElementToolsProvider.ifAvailable(tools::add);
            workspaceToolsProvider.ifAvailable(tools::add);

            if (tools.isEmpty()) {
                return List.of();
            }

            return List.of(ToolCallbacks.from(tools.toArray()));
        };
    }
}
