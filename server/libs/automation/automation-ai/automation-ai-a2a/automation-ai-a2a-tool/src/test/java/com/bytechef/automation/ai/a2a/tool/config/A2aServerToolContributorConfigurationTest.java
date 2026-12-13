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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolCallbacksFactories;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolCallbacksFactory;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class A2aServerToolContributorConfigurationTest {

    private final A2aServerToolCallbacksFactory a2aServerToolCallbacksFactory =
        A2aServerToolCallbacksFactories.create();

    @Test
    void testAiHubGetsTheWriteTools() {
        assertThat(contributedToolNames(AgentToolScope.AI_HUB))
            .contains("updateA2aServer", "createA2aProject", "updateA2aProject", "deleteA2aProject", "updateA2aSkill");
    }

    @Test
    void testAiHubAskGetsOnlyTheReadTools() {
        assertThat(contributedToolNames(AgentToolScope.AI_HUB_ASK))
            .containsExactly("listA2aServers", "getA2aServer", "listA2aEligibleProjects", "listA2aEligibleWorkflows");
    }

    @Test
    void testOtherScopesGetNoTools() {
        assertThat(contributedToolNames(AgentToolScope.WORKFLOW_BUILDER)).isEmpty();
        assertThat(contributedToolNames(AgentToolScope.PROJECT)).isEmpty();
    }

    @Test
    void testAgentToolCallbackContributorIsEmptyWithoutTheFactory() {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new A2aServerAgentToolCallbackContributorConfiguration().a2aServerAgentToolCallbackContributor(
                provider(null));

        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB)).isEmpty();
    }

    @Test
    void testManagementMcpToolsAcceptAWorkspaceId() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new A2aServerMcpContributorConfiguration().a2aServerMcpContributor(
                provider(a2aServerToolCallbacksFactory), provider(mock(WorkspaceFacade.class)));

        List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

        assertThat(toolCallbacks).hasSize(9);
        assertThat(toolCallbacks).allSatisfy(toolCallback -> assertThat(toolCallback.getToolDefinition()
            .inputSchema()).contains("workspaceId"));
    }

    @Test
    void testManagementMcpContributorIsEmptyWithoutTheFactory() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor =
            new A2aServerMcpContributorConfiguration().a2aServerMcpContributor(
                provider(null), provider(mock(WorkspaceFacade.class)));

        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }

    private List<String> contributedToolNames(AgentToolScope agentToolScope) {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new A2aServerAgentToolCallbackContributorConfiguration().a2aServerAgentToolCallbackContributor(
                provider(a2aServerToolCallbacksFactory));

        return agentToolCallbackContributor.getToolCallbacks(agentToolScope)
            .stream()
            .map(ContributedToolCallback::name)
            .toList();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenReturn(value);

        return objectProvider;
    }
}
