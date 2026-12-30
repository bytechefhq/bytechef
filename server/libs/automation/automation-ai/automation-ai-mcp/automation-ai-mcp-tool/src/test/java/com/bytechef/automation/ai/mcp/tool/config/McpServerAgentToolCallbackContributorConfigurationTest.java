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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.tool.McpServerToolCallbacksFactory;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class McpServerAgentToolCallbackContributorConfigurationTest {

    @ParameterizedTest
    @EnumSource(value = AgentToolScope.class, names = {
        "AI_HUB", "AI_HUB_ASK"
    })
    void testHubScopesGetOnlyTheReadTools(AgentToolScope scope) {
        List<ContributedToolCallback> contributedToolCallbacks = contribute(scope);

        assertThat(contributedToolCallbacks).extracting(ContributedToolCallback::name)
            .containsExactlyInAnyOrder("listMcpServers", "listMcpProjectWorkflows")
            .allMatch(ToolApprovalDefaults::isReadOnlyByPrefix);
        assertThat(contributedToolCallbacks).noneMatch(ContributedToolCallback::approvalRequired);
    }

    @Test
    void testOtherScopesGetNothing() {
        EnumSet<AgentToolScope> otherScopes = EnumSet.complementOf(
            EnumSet.of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK));

        for (AgentToolScope scope : otherScopes) {
            assertThat(contribute(scope)).isEmpty();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void testContributesNothingWithoutTheMcpServerModules() {
        AgentToolCallbackContributor contributor = new McpServerAgentToolCallbackContributorConfiguration()
            .mcpServerAgentToolCallbackContributor(mock(ObjectProvider.class));

        assertThat(contributor.getToolCallbacks(AgentToolScope.AI_HUB)).isEmpty();
        assertThat(contributor.getToolCallbacks(AgentToolScope.AI_HUB_ASK)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static List<ContributedToolCallback> contribute(AgentToolScope scope) {
        ObjectProvider<McpServerToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(
            new McpServerToolCallbacksFactory(
                mock(McpProjectFacade.class), mock(McpProjectWorkflowFacade.class),
                mock(ProjectDeploymentFacade.class), mock(WorkspaceMcpServerFacade.class)));

        AgentToolCallbackContributor contributor = new McpServerAgentToolCallbackContributorConfiguration()
            .mcpServerAgentToolCallbackContributor(provider);

        return contributor.getToolCallbacks(scope);
    }
}
