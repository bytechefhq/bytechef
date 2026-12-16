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

package com.bytechef.automation.ai.agent.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class AiAgentAgentToolCallbackContributorConfigurationTest {

    private static final Set<String> EXPECTED_READ_NAMES =
        Set.of("listAiAgents", "getAiAgent", "searchAiAgentTools", "searchAiAgentReferences");

    private static final Set<String> EXPECTED_WRITE_NAMES = Set.of(
        "listAiAgents", "getAiAgent", "searchAiAgentTools", "searchAiAgentReferences", "createAiAgent", "updateAiAgent",
        "addAiAgentChannel",
        "deleteAiAgentChannel", "addAiAgentElement", "updateAiAgentElement", "deleteAiAgentElement");

    @Test
    void testReadModeReturnsExactlyTheReadNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(presentFactory(), AgentToolScope.AI_HUB_ASK);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_READ_NAMES);
    }

    @Test
    void testWriteModeReturnsTheReadAndMutationNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(presentFactory(), AgentToolScope.AI_HUB);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_WRITE_NAMES);
    }

    @Test
    void testWorkflowBuilderOnlyGetsTheAgentList() {
        List<ToolCallback> toolCallbacks = toolCallbacks(presentFactory(), AgentToolScope.WORKFLOW_BUILDER);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactly("listAiAgents");
    }

    @Test
    void testAbsentFactoryReturnsEmptyListForBothModes() {
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB_ASK)).isEmpty();
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
        assertThat(toolCallbacks(absent(), AgentToolScope.WORKFLOW_BUILDER)).isEmpty();
    }

    private static ObjectProvider<AiAgentToolCallbacksFactory> presentFactory() {
        return provider(
            new AiAgentToolCallbacksFactory(mock(AiAgentFacade.class), mock(ClusterElementDefinitionService.class),
                null, null));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(bean);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> absent() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static List<ToolCallback>
        toolCallbacks(ObjectProvider<AiAgentToolCallbacksFactory> provider, AgentToolScope scope) {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new AiAgentAgentToolCallbackContributorConfiguration().aiAgentAgentToolCallbackContributor(provider);

        return agentToolCallbackContributor.getToolCallbacks(scope)
            .stream()
            .map(ContributedToolCallback::toolCallback)
            .toList();
    }
}
