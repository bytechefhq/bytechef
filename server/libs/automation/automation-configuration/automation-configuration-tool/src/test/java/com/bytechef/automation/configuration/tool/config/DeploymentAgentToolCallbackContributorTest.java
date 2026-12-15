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
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.DeploymentToolCallbacksFactory;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class DeploymentAgentToolCallbackContributorTest {

    private static final Set<String> EXPECTED_READ_NAMES = Set.of(
        "listProjectDeployments", "getProjectDeployment");

    private static final Set<String> EXPECTED_WRITE_NAMES = Set.of(
        "listProjectDeployments", "createProjectDeployment", "updateProjectDeployment", "deleteProjectDeployment",
        "rollbackProjectDeployment", "toggleProjectDeployment", "promoteWorkflow", "getProjectDeployment",
        "updateProjectDeploymentWorkflow");

    @Test
    void testReadModeReturnsExactlyTheReadNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB_ASK);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_READ_NAMES);
    }

    @Test
    void testWriteModeReturnsExactlyTheWriteNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_WRITE_NAMES);
    }

    @Test
    void testUpdateProjectDeploymentWorkflowNeedsApproval() {
        AgentToolCallbackContributor agentToolCallbackContributor = contributor(present());

        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB))
            .filteredOn(ContributedToolCallback::approvalRequired)
            .extracting(contributedToolCallback -> contributedToolCallback.toolCallback()
                .getToolDefinition()
                .name())
            .contains("updateProjectDeploymentWorkflow")
            .doesNotContain("getProjectDeployment");
    }

    @Test
    void testAbsentFactoryReturnsEmptyListForBothModes() {
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB_ASK)).isEmpty();
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DeploymentToolCallbacksFactory> present() {
        DeploymentToolCallbacksFactory factory = new DeploymentToolCallbacksFactory(
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class), mock(ProjectWorkflowService.class));

        ObjectProvider<DeploymentToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(factory);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DeploymentToolCallbacksFactory> absent() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static List<ToolCallback>
        toolCallbacks(ObjectProvider<DeploymentToolCallbacksFactory> provider, AgentToolScope scope) {
        AgentToolCallbackContributor agentToolCallbackContributor = contributor(provider);

        return agentToolCallbackContributor.getToolCallbacks(scope)
            .stream()
            .map(ContributedToolCallback::toolCallback)
            .toList();
    }

    @SuppressWarnings("unchecked")
    private static AgentToolCallbackContributor contributor(ObjectProvider<DeploymentToolCallbacksFactory> provider) {
        ProjectAgentToolCallbackContributorConfiguration configuration =
            new ProjectAgentToolCallbackContributorConfiguration();

        return configuration.projectAgentToolCallbackContributor(
            mock(ObjectProvider.class), mock(ObjectProvider.class), mock(ObjectProvider.class),
            mock(ObjectProvider.class), provider);
    }
}
