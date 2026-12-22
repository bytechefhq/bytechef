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

package com.bytechef.automation.ai.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.tool.catalog.AgentToolCatalogImpl;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ai.tool.ask.SubAgentQuestionRenderer;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.automation.ai.tool.WorkspaceScopedSubAgentToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.AutomationConfigurationAgentType;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.automation.configuration.workflow.WorkflowKindChecker;
import com.bytechef.platform.ai.skill.tool.ReadSkillsTools;
import com.bytechef.platform.ai.skill.tool.SkillsTools;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CopilotAgentMcpContributorConfigurationTest {

    private final CopilotAgentMcpContributorConfiguration configuration =
        new CopilotAgentMcpContributorConfiguration();
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @Test
    void contributesAgentCallbacksWhenChatClientsPresent() {
        AgentToolCatalog agentToolCatalog = catalogOf(
            intelligentDefinition("buildWorkflow", AgentToolScope.MANAGEMENT_MCP, AgentToolScope.PROJECT),
            intelligentDefinition("writeScript"),
            intelligentDefinition("authorSkill", AgentToolScope.MANAGEMENT_MCP),
            intelligentDefinition("debugWorkflowExecution", AgentToolScope.MANAGEMENT_MCP),
            intelligentDefinition("importWorkflow", AgentToolScope.MANAGEMENT_MCP, AgentToolScope.PROJECT));

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, emptyProvider(), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder("buildWorkflow", "authorSkill", "debugWorkflowExecution", "importWorkflow");
    }

    @Test
    void testCopilotAgentContributorContributesOnlyTheSkillReadTools() {
        ReadSkillsTools readSkillsTools = new ReadSkillsTools(mock(SkillsTools.class));

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("readSkillsTools", readSkillsTools));

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            beanFactory.getBeanProvider(ReadSkillsTools.class),
            catalogOf(intelligentDefinition("authorSkill", AgentToolScope.MANAGEMENT_MCP)),
            emptyProvider(), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "getAiSkills", "getAiSkill", "getAiSkillFilePaths", "getAiSkillFileContent", "authorSkill");
    }

    @Test
    void testSpecialistsThatBuildAgentsComponentsAndMcpServersBelongToTheirAreas() {
        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), mock(AgentToolCatalog.class), emptyProvider(), workspaceFacade);

        assertThat(contributor.getToolArea("buildAiAgent")).isEqualTo(ManagementMcpToolArea.AI_AGENTS);
        assertThat(contributor.getToolArea("buildCustomComponent")).isEqualTo(ManagementMcpToolArea.CUSTOM_COMPONENTS);
        assertThat(contributor.getToolArea("configureMcpServer")).isEqualTo(ManagementMcpToolArea.MCP_AND_A2A_SERVERS);
        assertThat(contributor.getToolArea("buildWorkflow")).isEqualTo(ManagementMcpToolArea.CORE);
        assertThat(contributor.getToolArea("authorSkill")).isEqualTo(ManagementMcpToolArea.CORE);
    }

    @Test
    void testCopilotAgentContributorRendersSpecialistQuestionsAsPlainText() {
        AgentToolCatalog agentToolCatalog = mock(AgentToolCatalog.class);

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, emptyProvider(), workspaceFacade);

        contributor.getToolCallbacks();

        verify(agentToolCatalog).getByScope(
            eq(AgentToolScope.MANAGEMENT_MCP), eq(AgentToolVariant.BUILD),
            any(), any(), eq(SubAgentQuestionRenderer.PLAIN_TEXT));
    }

    @Test
    void testInstructionsNameTheServedAgentToolsAndCarryTheirOwnText() {
        AgentToolCatalog agentToolCatalog = catalogOf(
            intelligentDefinitionWithInstructions("buildWorkflow", "Build workflow text.",
                AgentToolScope.MANAGEMENT_MCP),
            intelligentDefinitionWithInstructions("authorSkill", null, AgentToolScope.MANAGEMENT_MCP),
            intelligentDefinitionWithInstructions("writeScript", "Write script text."),
            intelligentDefinitionWithInstructions("importWorkflow", "Import workflow text.",
                AgentToolScope.MANAGEMENT_MCP));

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, emptyProvider(), workspaceFacade);

        List<String> instructions = contributor.getInstructions(Set.of("buildWorkflow", "authorSkill"));

        assertThat(instructions).hasSize(2);
        assertThat(instructions.getFirst())
            .startsWith("Agent tools (buildWorkflow, authorSkill) run an inner AI agent");
        assertThat(instructions.get(1)).isEqualTo("Build workflow text.");
    }

    @Test
    void testInstructionsAreEmptyWhenNoAgentToolIsServed() {
        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(),
            catalogOf(intelligentDefinitionWithInstructions("buildWorkflow", "Build workflow text.",
                AgentToolScope.MANAGEMENT_MCP)),
            emptyProvider(), workspaceFacade);

        assertThat(contributor.getInstructions(Set.of("listProjects"))).isEmpty();
    }

    @Test
    void contributesNothingWhenAllAbsent() {
        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), catalogOf(), emptyProvider(), workspaceFacade);

        assertThat(contributor.getToolCallbacks()).isEmpty();
    }

    @Test
    void contributedAgentToolsAcceptWorkspaceId() {
        AgentToolCatalog agentToolCatalog = catalogOf(
            intelligentDefinition("buildWorkflow", AgentToolScope.MANAGEMENT_MCP, AgentToolScope.PROJECT),
            intelligentDefinition("writeScript"),
            intelligentDefinition("authorSkill", AgentToolScope.MANAGEMENT_MCP),
            intelligentDefinition("debugWorkflowExecution", AgentToolScope.MANAGEMENT_MCP),
            intelligentDefinition("importWorkflow", AgentToolScope.MANAGEMENT_MCP, AgentToolScope.PROJECT));

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, emptyProvider(), workspaceFacade);

        assertThat(contributor.getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder("buildWorkflow", "authorSkill", "debugWorkflowExecution", "importWorkflow");
        assertThat(contributor.getToolCallbacks())
            .allSatisfy(toolCallback -> assertThat(toolCallback.getToolDefinition()
                .inputSchema()).contains("workspaceId"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testOnlyBuildWorkflowOffersTheKindsOfTheRegisteredCheckers() {
        AgentToolCatalog agentToolCatalog = catalogOf(
            intelligentDefinition("buildWorkflow", AgentToolScope.MANAGEMENT_MCP),
            intelligentDefinition("importWorkflow", AgentToolScope.MANAGEMENT_MCP));

        WorkflowKindChecker scheduledChecker = mock(WorkflowKindChecker.class);

        when(scheduledChecker.kind()).thenReturn(WorkflowKind.SCHEDULED);

        ObjectProvider<WorkflowKindChecker> workflowKindCheckerProvider = mock(ObjectProvider.class);

        when(workflowKindCheckerProvider.orderedStream()).thenAnswer(invocation -> Stream.of(scheduledChecker));

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, workflowKindCheckerProvider, workspaceFacade);

        Map<String, String> inputSchemas = contributor.getToolCallbacks()
            .stream()
            .map(ToolCallback::getToolDefinition)
            .collect(Collectors.toMap(ToolDefinition::name, ToolDefinition::inputSchema));

        assertThat(inputSchemas.get("buildWorkflow")).contains("\"kind\"")
            .contains("\"SCHEDULED\"");
        assertThat(inputSchemas.get("importWorkflow")).doesNotContain("\"kind\"");
    }

    @Test
    void testAgentToolsOutsideAWorkspaceTakeOnlyAnEnvironment() {
        AgentToolCatalog agentToolCatalog = catalogOf(
            intelligentDefinition("buildWorkflow", AgentToolScope.MANAGEMENT_MCP),
            new FakeAgentToolDefinition(
                intelligentDefinition("buildEmbeddedIntegrationWorkflow", AgentToolScope.MANAGEMENT_MCP),
                false, true));

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, emptyProvider(), workspaceFacade);

        Map<String, ToolCallback> toolCallbacksByName = contributor.getToolCallbacks()
            .stream()
            .collect(Collectors.toMap(toolCallback -> toolCallback.getToolDefinition()
                .name(), toolCallback -> toolCallback));

        assertThat(toolCallbacksByName.get("buildWorkflow")).isInstanceOf(WorkspaceScopedSubAgentToolCallback.class);

        ToolCallback integrationToolCallback = toolCallbacksByName.get("buildEmbeddedIntegrationWorkflow");

        assertThat(integrationToolCallback).isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(integrationToolCallback.getToolDefinition()
            .inputSchema()).contains("environment")
                .doesNotContain("workspaceId");
    }

    @Test
    void testOnlyEmbeddedAgentToolsServeEmbeddedApiKeys() {
        AgentToolCatalog agentToolCatalog = catalogOf(
            intelligentDefinition("buildWorkflow", AgentToolScope.MANAGEMENT_MCP),
            new FakeAgentToolDefinition(
                intelligentDefinition("buildCustomComponent", AgentToolScope.MANAGEMENT_MCP), false, false),
            new FakeAgentToolDefinition(
                intelligentDefinition("buildEmbeddedAutomationWorkflow", AgentToolScope.MANAGEMENT_MCP), false, true));

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, emptyProvider(), workspaceFacade);

        assertThat(contributor.getPlatformTypes("buildWorkflow")).containsExactly(PlatformType.AUTOMATION);
        assertThat(contributor.getPlatformTypes("buildCustomComponent")).containsExactly(PlatformType.AUTOMATION);
        assertThat(contributor.getPlatformTypes("buildEmbeddedAutomationWorkflow"))
            .containsExactly(PlatformType.EMBEDDED);
        assertThat(contributor.getPlatformTypes("readSkill")).containsExactly(PlatformType.AUTOMATION);
    }

    @Test
    void testEmbeddedAndAdminAgentToolsRequireAnAdmin() {
        AgentToolCatalog agentToolCatalog = catalogOf(
            intelligentDefinition("buildWorkflow", AgentToolScope.MANAGEMENT_MCP),
            new FakeAgentToolDefinition(
                intelligentDefinition("buildEmbeddedIntegrationWorkflow", AgentToolScope.MANAGEMENT_MCP), false, true),
            new SimpleAgentToolDefinition(
                "buildCustomComponent", AutomationConfigurationAgentType.BUILD_WORKFLOW,
                Set.of(AgentToolScope.MANAGEMENT_MCP), variant -> null, chatClientFactory -> mock(ToolCallback.class))
                    .withAdminRequired());

        McpServerToolCallbackContributor contributor = configuration.copilotAgentToolCallbackContributor(
            emptyProvider(), agentToolCatalog, emptyProvider(), workspaceFacade);

        assertThat(contributor.isAdminRequired("buildCustomComponent")).isTrue();
        assertThat(contributor.getPlatformTypes("buildCustomComponent")).containsExactly(PlatformType.AUTOMATION);
        assertThat(contributor.isAdminRequired("buildEmbeddedIntegrationWorkflow")).isTrue();
        assertThat(contributor.isAdminRequired("buildWorkflow")).isFalse();
    }

    private static AgentToolDefinition intelligentDefinition(String name, AgentToolScope... scopes) {
        return intelligentDefinitionWithInstructions(name, null, scopes);
    }

    private static AgentToolDefinition intelligentDefinitionWithInstructions(
        String name, @Nullable String instructions, AgentToolScope... scopes) {

        ChatClient chatClient = mock(ChatClient.class);
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition())
            .thenReturn(ToolDefinition.builder()
                .name(name)
                .description(name)
                .inputSchema("{}")
                .build());

        return new FakeAgentToolDefinition(
            name, Map.of(AgentToolVariant.BUILD, (AgentToolChatClientFactory) chatModel -> chatClient),
            toolCallback, Set.of(scopes), instructions);
    }

    private static AgentToolCatalog catalogOf(AgentToolDefinition... definitions) {
        AgentToolContributor contributor = () -> List.of(definitions);

        return new AgentToolCatalogImpl(fixedObjectProvider(contributor));
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AgentToolContributor> fixedObjectProvider(
        AgentToolContributor contributor) {

        ObjectProvider<AgentToolContributor> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.orderedStream()).thenReturn(Stream.of(contributor));

        return objectProvider;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }

    private static final class FakeAgentToolDefinition implements AgentToolDefinition {

        private final String name;
        private final Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant;
        private final Set<AgentToolScope> scopes;
        private final ToolCallback toolCallback;
        private final @Nullable String instructions;
        private final boolean workspaceScoped;
        private final boolean embedded;

        private FakeAgentToolDefinition(AgentToolDefinition definition, boolean workspaceScoped, boolean embedded) {
            FakeAgentToolDefinition fakeAgentToolDefinition = (FakeAgentToolDefinition) definition;

            this.name = fakeAgentToolDefinition.name;
            this.chatClientFactoriesByVariant = fakeAgentToolDefinition.chatClientFactoriesByVariant;
            this.scopes = fakeAgentToolDefinition.scopes;
            this.toolCallback = fakeAgentToolDefinition.toolCallback;
            this.instructions = fakeAgentToolDefinition.instructions;
            this.workspaceScoped = workspaceScoped;
            this.embedded = embedded;
        }

        private FakeAgentToolDefinition(
            String name, Map<AgentToolVariant, AgentToolChatClientFactory> chatClientFactoriesByVariant,
            ToolCallback toolCallback, Set<AgentToolScope> scopes, @Nullable String instructions) {

            this.name = name;
            this.chatClientFactoriesByVariant = chatClientFactoriesByVariant;
            this.scopes = Set.copyOf(scopes);
            this.toolCallback = toolCallback;
            this.instructions = instructions;
            this.workspaceScoped = true;
            this.embedded = false;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public AgentType agentType() {
            return AutomationConfigurationAgentType.BUILD_WORKFLOW;
        }

        @Override
        public Set<AgentToolScope> scopes() {
            return scopes;
        }

        @Override
        @Nullable
        public AgentToolChatClientFactory chatClientFactory(AgentToolVariant variant) {
            return chatClientFactoriesByVariant.get(variant);
        }

        @Override
        public ToolCallback create(AgentToolChatClientFactory chatClientFactory) {
            return toolCallback;
        }

        @Override
        @Nullable
        public String instructions(Set<String> toolNames) {
            return instructions;
        }

        @Override
        public boolean workspaceScoped() {
            return workspaceScoped;
        }

        @Override
        public boolean embedded() {
            return embedded;
        }
    }
}
