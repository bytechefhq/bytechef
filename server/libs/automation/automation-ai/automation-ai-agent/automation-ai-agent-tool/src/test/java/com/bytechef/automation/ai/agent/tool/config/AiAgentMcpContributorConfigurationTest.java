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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentMcpContributorConfigurationTest {

    private final AiAgentMcpContributorConfiguration configuration =
        new AiAgentMcpContributorConfiguration();
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @Test
    @SuppressWarnings("unchecked")
    void testDescribesTheAgentToolsWhenAllAreServed() {
        Set<String> toolNames = new HashSet<>(AiAgentMcpContributorConfiguration.AI_AGENT_TOOL_NAMES);

        toolNames.add("listConnections");

        List<String> instructions = configuration.aiAgentFlatCrudMcpContributor(
            mock(ObjectProvider.class), workspaceFacade)
            .getInstructions(toolNames);

        assertThat(instructions)
            .singleElement()
            .asString()
            .contains("listAiAgents and createAiAgent take a workspaceId", "searchAiAgentTools",
                "needs a connectionId; find one with listConnections");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testOmitsTheAgentToolsParagraphWhenNotAllAreServed() {
        List<String> instructions = configuration.aiAgentFlatCrudMcpContributor(
            mock(ObjectProvider.class), workspaceFacade)
            .getInstructions(Set.of("listAiAgents", "createAiAgent"));

        assertThat(instructions).isEmpty();
    }

    @Test
    void testBuildAiAgentPointsToTheAgentToolsOnlyWhenTheyAreServed() {
        assertThat(
            AiAgentMcpContributorConfiguration.buildAiAgentInstructions(
                Set.copyOf(AiAgentMcpContributorConfiguration.AI_AGENT_TOOL_NAMES)))
                    .contains("createProject (if needed) → buildAiAgent with a plain-language instruction")
                    .contains("the projectId for a new agent or the aiAgentId for an existing one")
                    .contains("build the agent yourself with the agent tools");
        assertThat(AiAgentMcpContributorConfiguration.buildAiAgentInstructions(Set.of("buildAiAgent")))
            .contains("needs an AI provider enabled.")
            .doesNotContain("build the agent yourself", "createAiAgent");
    }

    @Nested
    class AiAgentCrudContributorTest {

        private final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
        private final WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade =
            mock(WorkspaceKnowledgeBaseFacade.class);

        @Test
        void testContributesTheAgentBuilderTools() {
            assertThat(getToolCallbacks())
                .extracting(toolCallback -> toolCallback.getToolDefinition()
                    .name())
                .containsExactlyInAnyOrder(
                    "listAiAgents", "getAiAgent", "searchAiAgentTools", "searchAiAgentReferences", "createAiAgent",
                    "updateAiAgent",
                    "addAiAgentChannel", "deleteAiAgentChannel", "addAiAgentElement", "updateAiAgentElement",
                    "deleteAiAgentElement", "updateAiAgentSettings");
        }

        @Test
        void testOnlyListCreateAndSearchReferencesAcceptWorkspaceId() {
            Set<String> workspaceScopedNames = Set.of("listAiAgents", "createAiAgent", "searchAiAgentReferences");

            assertThat(getToolCallbacks())
                .allSatisfy(toolCallback -> {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    String inputSchema = toolDefinition.inputSchema();

                    if (workspaceScopedNames.contains(toolDefinition.name())) {
                        assertThat(inputSchema).contains("workspaceId");
                    } else {
                        assertThat(inputSchema).doesNotContain("workspaceId");
                    }
                });
        }

        @Test
        void testListAiAgentsListsTheGivenWorkspace() {
            when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(7L, "Workspace")));

            String result = getToolCallbacks().stream()
                .filter(toolCallback -> "listAiAgents".equals(toolCallback.getToolDefinition()
                    .name()))
                .findFirst()
                .orElseThrow()
                .call("{\"workspaceId\": 7, \"environment\": \"DEVELOPMENT\"}");

            assertThat(result).isEqualTo("[]");
            verify(aiAgentFacade).getAgents(7L);
        }

        @Test
        void testSearchAiAgentReferencesFindsKnowledgeBasesOfTheGivenWorkspace() {
            when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(7L, "Workspace")));

            String result = getToolCallbacks().stream()
                .filter(toolCallback -> "searchAiAgentReferences".equals(toolCallback.getToolDefinition()
                    .name()))
                .findFirst()
                .orElseThrow()
                .call("{\"kind\": \"KNOWLEDGE_BASE\", \"workspaceId\": 7, \"environment\": \"DEVELOPMENT\"}");

            assertThat(result).isEqualTo("[]");
            verify(workspaceKnowledgeBaseFacade).getWorkspaceKnowledgeBases(eq(7L), anyLong());
        }

        @SuppressWarnings("unchecked")
        private List<ToolCallback> getToolCallbacks() {
            ObjectProvider<AiAgentToolCallbacksFactory> provider = mock(ObjectProvider.class);

            when(provider.getIfAvailable()).thenReturn(
                new AiAgentToolCallbacksFactory(aiAgentFacade, mock(ClusterElementDefinitionService.class), null,
                    workspaceKnowledgeBaseFacade));

            return configuration.aiAgentFlatCrudMcpContributor(provider, workspaceFacade)
                .getToolCallbacks();
        }
    }
}
