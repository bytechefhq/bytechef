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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.tool.ClusterElementTools;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ScriptTools;
import com.bytechef.automation.configuration.tool.WorkspaceTools;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ProjectMcpContributorConfigurationTest {

    private final ProjectMcpContributorConfiguration configuration = new ProjectMcpContributorConfiguration();

    @Test
    void testContributesTheToolsOfEveryPresentToolBean() {
        List<String> toolNames = getToolNames(createContributor(true));

        assertThat(toolNames).contains("listProjects", "getWorkflow", "getComponent", "listTaskDispatchers",
            "listWorkspaces");
    }

    @Test
    void testContributesNothingWhenNoProjectToolBeanIsPresent() {
        assertThat(createContributor(false).getToolCallbacks()).isEmpty();
    }

    private McpServerToolCallbackContributor createContributor(boolean withTools) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        if (withTools) {
            beanFactory.registerSingleton("projectTools", mock(ProjectTools.class));
            beanFactory.registerSingleton("projectWorkflowLifecycleTools", mock(ProjectWorkflowLifecycleTools.class));
            beanFactory.registerSingleton("componentTools", mock(ComponentTools.class));
            beanFactory.registerSingleton("taskTools", mock(TaskTools.class));
            beanFactory.registerSingleton("taskDispatcherTools", mock(TaskDispatcherTools.class));
            beanFactory.registerSingleton("scriptTools", mock(ScriptTools.class));
            beanFactory.registerSingleton("clusterElementTools", mock(ClusterElementTools.class));
            beanFactory.registerSingleton("workspaceTools", mock(WorkspaceTools.class));
        }

        return configuration.projectMcpContributor(
            beanFactory.getBeanProvider(ProjectTools.class),
            beanFactory.getBeanProvider(ProjectWorkflowLifecycleTools.class),
            beanFactory.getBeanProvider(ComponentTools.class),
            beanFactory.getBeanProvider(TaskTools.class),
            beanFactory.getBeanProvider(TaskDispatcherTools.class),
            beanFactory.getBeanProvider(ScriptTools.class),
            beanFactory.getBeanProvider(ClusterElementTools.class),
            beanFactory.getBeanProvider(WorkspaceTools.class));
    }

    private static List<String> getToolNames(McpServerToolCallbackContributor contributor) {
        return contributor.getToolCallbacks()
            .stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
