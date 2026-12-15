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

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.DeploymentToolCallbacksFactory;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
final class DeploymentAgentConfigurationTest {

    private final DeploymentAgentConfiguration configuration = new DeploymentAgentConfiguration();

    private final DeploymentToolCallbacksFactory deploymentToolCallbacksFactory =
        new DeploymentToolCallbacksFactory(
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class), mock(ProjectWorkflowService.class));

    private final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

    @Test
    void testBuildToolCallbacksExcludeIrreversibleTools() {
        List<ToolCallback> toolCallbacks = configuration.buildToolCallbacks(
            securityContextRehydrator, deploymentToolCallbacksFactory);

        assertThat(toolNames(toolCallbacks))
            .containsExactlyInAnyOrder(
                "listProjectDeployments", "getProjectDeployment", "createProjectDeployment",
                "updateProjectDeployment", "toggleProjectDeployment", "updateProjectDeploymentWorkflow")
            .doesNotContain("deleteProjectDeployment", "rollbackProjectDeployment", "promoteWorkflow");

        assertThat(toolCallbacks).allMatch(RehydrateContextToolCallback.class::isInstance);
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(ToolCallback::getToolDefinition)
            .map(ToolDefinition::name)
            .toList();
    }
}
