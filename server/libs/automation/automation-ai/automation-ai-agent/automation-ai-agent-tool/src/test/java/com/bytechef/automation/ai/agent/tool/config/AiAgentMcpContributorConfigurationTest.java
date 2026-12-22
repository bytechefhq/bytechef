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

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.automation.ai.agent.tool.aiagent.GetAiAgentToolCallback;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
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
                    "deleteAiAgentElement");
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

    @Nested
    @SuppressWarnings("unchecked")
    class AiAgentViewerTest {

        private final McpServerToolCallbackContributor contributor = configuration.aiAgentFlatCrudMcpContributor(
            mock(ObjectProvider.class), workspaceFacade);

        @Test
        void testContributesTheViewerDescriptorForGetAiAgent() {
            Map<String, McpAppUiDescriptor> descriptors = contributor.getMcpAppUiDescriptors();

            assertThat(descriptors).containsOnlyKeys("getAiAgent");
            assertThat(descriptors.get("getAiAgent")
                .resourceUri()).isEqualTo(AiAgentMcpContributorConfiguration.AI_AGENT_VIEWER_URI);
            assertThat(descriptors.get("getAiAgent")
                .viewerInstruction()).startsWith("getAiAgent shows");
        }

        @Test
        @SuppressWarnings("unchecked")
        void testShaperGroupsTheElementsOfAGetAiAgentResult() {
            AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);

            AiAgent agent = new AiAgent(42L);

            agent.setName("support_agent");
            agent.setTitle("Support Agent");
            agent.setDescription("Answers questions");
            agent.setInstructions("Be kind.");

            AiAgentChannel channel = new AiAgentChannel(42L, "chat");

            channel.setId(1L);

            when(aiAgentFacade.getAgent(42L)).thenReturn(
                new AiAgentDTO(
                    agent, 7L, List.of(channel),
                    List.of(
                        element(10L, AiAgentElement.KIND_MODEL, null,
                            Map.of("provider", "anthropic", "model", "claude-sonnet-4-5")),
                        element(11L, AiAgentElement.KIND_TOOL, null,
                            Map.of("componentName", "zendesk", "actionName", "createTicket", "requiresApproval", true)),
                        element(12L, AiAgentElement.KIND_SKILL, 4L, Map.of()),
                        element(13L, AiAgentElement.KIND_KNOWLEDGE_BASE, 5L, Map.of()),
                        element(14L, AiAgentElement.KIND_SUB_AGENT, 6L, Map.of()),
                        element(15L, AiAgentElement.KIND_CHAT_MEMORY, null, Map.of()),
                        element(16L, AiAgentElement.KIND_APPROVAL_GATE, null, Map.of())),
                    true, 3, null));

            String resultText = new GetAiAgentToolCallback(aiAgentFacade).call("{\"id\":42}");

            Map<String, Object> structuredContent = shape(resultText);

            assertThat(structuredContent)
                .containsEntry("name", "support_agent")
                .containsEntry("title", "Support Agent")
                .containsEntry("description", "Answers questions")
                .containsEntry("instructions", "Be kind.")
                .containsEntry("lastPublishedVersion", 3)
                .containsEntry("unpublishedChanges", true)
                .containsEntry("model", Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"))
                .containsEntry("chatMemory", true)
                .containsEntry("approvalGate", true)
                .containsEntry("approvalTool", false);
            assertThat((List<Map<String, Object>>) structuredContent.get("channels"))
                .containsExactly(Map.of("id", 1, "channelType", "chat"));
            assertThat((List<Map<String, Object>>) structuredContent.get("tools")).containsExactly(
                Map.of("id", 11, "componentName", "zendesk", "actionName", "createTicket", "requiresApproval", true));
            assertThat((List<Map<String, Object>>) structuredContent.get("skills"))
                .containsExactly(Map.of("id", 12, "referenceId", 4));
            assertThat((List<Map<String, Object>>) structuredContent.get("knowledgeBases"))
                .containsExactly(Map.of("id", 13, "referenceId", 5));
            assertThat((List<Map<String, Object>>) structuredContent.get("subAgents"))
                .containsExactly(Map.of("id", 14, "referenceId", 6));
        }

        @Test
        void testShaperShowsTheToolPermissionsOfAnMcpServer() {
            Map<String, Object> permissions = Map.of(
                "toolFilterType", "permissions", "readOnlyToolsPermission", "allow", "writeToolsPermission", "ask",
                "toolPermissions", Map.of("send", "block"));
            Map<String, Object> toolParameters = new HashMap<>(permissions);

            toolParameters.put("knownReadOnlyTools", List.of("search"));

            assertThat(shapeMcpTool(toolParameters)).containsEntry("toolPermissions", permissions);
        }

        @Test
        void testShaperLeavesOutToolPermissionsOfAnOlderMcpServerElement() {
            assertThat(shapeMcpTool(Map.of("toolFilterType", "all"))).doesNotContainKey("toolPermissions");
            assertThat(shapeMcpTool(Map.of())).doesNotContainKey("toolPermissions");
        }

        @SuppressWarnings("unchecked")
        private static Map<String, Object> shapeMcpTool(Map<String, Object> toolParameters) {
            Map<String, Object> structuredContent = AiAgentMcpContributorConfiguration.shapeAiAgent(
                JsonUtils.write(
                    Map.of(
                        "id", 1, "name", "agent", "elements",
                        List.of(
                            Map.of(
                                "id", 11, "kind", "TOOL", "parameters",
                                Map.of(
                                    "componentName", "mcpClient", "actionName", "mcpTools", "parameters",
                                    toolParameters))))));

            List<Map<String, Object>> tools = (List<Map<String, Object>>) Objects.requireNonNull(structuredContent)
                .get("tools");

            return tools.getFirst();
        }

        @Test
        void testShaperReturnsNullForAnErrorResult() {
            assertThat(shape("{\"error\":\"AI agent 42 not found\"}")).isNull();
            assertThat(shape("{\"id\":42}")).isNull();
        }

        private @Nullable Map<String, Object> shape(String resultText) {
            return contributor.getMcpAppUiDescriptors()
                .get("getAiAgent")
                .structuredContentShaper()
                .apply(resultText);
        }

        private AiAgentElement element(long id, String kind, @Nullable Long referenceId, Map<String, ?> parameters) {
            AiAgentElement element = new AiAgentElement(42L, kind);

            element.setId(id);
            element.setReferenceId(referenceId);
            element.setParameters(parameters);

            return element;
        }
    }
}
