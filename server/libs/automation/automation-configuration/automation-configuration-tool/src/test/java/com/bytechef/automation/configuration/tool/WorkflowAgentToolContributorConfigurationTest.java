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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ask.SubAgentAskRelay;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.tool.config.ConverterAgentConfiguration;
import com.bytechef.automation.configuration.tool.config.WorkflowEditorAgentConfiguration;
import com.bytechef.automation.configuration.tool.model.ProjectWorkflowInfo;
import com.bytechef.automation.connection.tool.InteractivePickerToolCallbacksImpl;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.PropertyOptionsResolver;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.platform.workflow.tool.WorkflowValidatorTools;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowAgentToolContributorConfigurationTest {

    private static final List<DelegateCase> DELEGATE_CASES = List.of(
        new DelegateCase("buildWorkflow", AgentToolVariant.ASK, "workflowEditorAsk"),
        new DelegateCase("buildWorkflow", AgentToolVariant.BUILD, "workflowEditorBuild"),
        new DelegateCase("importWorkflow", AgentToolVariant.BUILD, "converterBuild"));

    @Test
    void testContributesBuildAndImportWorkflowWithTheirAgentTypes() {
        List<AgentToolDefinition> definitions = definitionsWithAllProvidersPresent();

        assertThat(definitions).extracting(AgentToolDefinition::name)
            .containsExactlyInAnyOrder("buildWorkflow", "importWorkflow");

        assertThat(definitionNamed(definitions, "buildWorkflow").agentType())
            .isEqualTo(AutomationConfigurationAgentType.BUILD_WORKFLOW);
        assertThat(definitionNamed(definitions, "importWorkflow").agentType())
            .isEqualTo(AutomationConfigurationAgentType.IMPORT_WORKFLOW);
    }

    @Test
    void testOnlyImportWorkflowIsNotAskCapable() {
        assertThat(definitionsWithAllProvidersPresent()).filteredOn(definition -> !definition.askCapable())
            .extracting(AgentToolDefinition::name)
            .containsExactly("importWorkflow");
    }

    @Test
    void testScopesPutBothWorkflowAgentsOnTheAiHubTheManagementMcpServerAndTheProjectPanel() {
        Set<AgentToolScope> expectedScopes = Set.of(
            AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP, AgentToolScope.PROJECT);

        for (AgentToolDefinition definition : definitionsWithAllProvidersPresent()) {
            assertThat(definition.scopes())
                .as(definition.name())
                .isEqualTo(expectedScopes);
        }
    }

    @Test
    void testImportWorkflowWithAProjectIdCreatesTheWorkflowThroughProjectWorkflowTools() {
        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);

        stubCreateProjectWorkflowRecordingACapture(projectWorkflowTools);

        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);

        when(chatClient.prompt(anyString())
            .toolContext(anyMap())
            .call()
            .content()).thenReturn("converted");

        AgentToolContributor contributor = workflowAgentToolContributor(
            emptyProvider(), emptyProvider(), present((AgentToolChatClientFactory) chatModel -> chatClient),
            mock(SubAgentChatModelResolver.class), present(new ProjectWorkflowLifecycleTools(projectWorkflowTools)));

        AgentToolDefinition converterDefinition = definitionNamed(
            contributor.getAgentToolDefinitions(), "importWorkflow");

        ToolCallback toolCallback = converterDefinition.create(
            converterDefinition.chatClientFactory(AgentToolVariant.BUILD));

        String result = toolCallback.call("{\"request\":\"convert this n8n workflow\",\"projectId\":7}");

        assertThat(result).startsWith("converted");

        ArgumentCaptor<String> definitionCaptor = ArgumentCaptor.forClass(String.class);

        verify(projectWorkflowTools).createProjectWorkflow(
            eq(7L), definitionCaptor.capture(), any(ToolContext.class));

        assertThat(definitionCaptor.getValue()).contains("Imported workflow");

        verify(chatClient).prompt("Target workflowId: wf-new\n\nconvert this n8n workflow");
    }

    @Test
    void testImportWorkflowDeletesTheCreatedWorkflowThroughProjectWorkflowToolsWhenTheImportFails() {
        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);

        stubCreateProjectWorkflowRecordingACapture(projectWorkflowTools);

        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);

        when(chatClient.prompt(anyString())
            .toolContext(anyMap())
            .call()
            .content()).thenReturn("{\"error\":\"could not map the n8n nodes\"}");

        AgentToolContributor contributor = workflowAgentToolContributor(
            emptyProvider(), emptyProvider(), present((AgentToolChatClientFactory) chatModel -> chatClient),
            mock(SubAgentChatModelResolver.class), present(new ProjectWorkflowLifecycleTools(projectWorkflowTools)));

        AgentToolDefinition converterDefinition = definitionNamed(
            contributor.getAgentToolDefinitions(), "importWorkflow");

        String result = converterDefinition.create(converterDefinition.chatClientFactory(AgentToolVariant.BUILD))
            .call("{\"request\":\"convert this n8n workflow\",\"projectId\":7}");

        assertThat(result).isEqualTo("{\"error\":\"could not map the n8n nodes\"}");

        verify(projectWorkflowTools).deleteWorkflow(eq("wf-new"), any(ToolContext.class));
    }

    @Test
    void testConverterAgentHasNoAskVariantButHasBuildVariant() {
        AgentToolDefinition converterDefinition = definitionNamed(
            definitionsWithAllProvidersPresent(), "importWorkflow");

        assertThat(converterDefinition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(converterDefinition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testChatClientFactoryIsNullWhenProviderHasNoBean() {
        AgentToolContributor contributor = workflowAgentToolContributor(
            emptyProvider(), present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)), mock(SubAgentChatModelResolver.class),
            emptyProvider());

        AgentToolDefinition projectWorkflowDefinition = definitionNamed(
            contributor.getAgentToolDefinitions(), "buildWorkflow");

        assertThat(projectWorkflowDefinition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(projectWorkflowDefinition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testBuildWorkflowInstructionsDoNotDependOnTheServedTools() {
        AgentToolDefinition buildWorkflowDefinition = definitionNamed(
            definitionsWithAllProvidersPresent(), "buildWorkflow");

        assertThat(
            buildWorkflowDefinition.instructions(
                Set.of("buildWorkflow", "updateWorkflow", "createProjectWorkflow", "getWorkflowBuildInstructions")))
                    .contains("needs an AI provider", "author the workflow yourself")
                    .isEqualTo(buildWorkflowDefinition.instructions(Set.of("buildWorkflow")));
    }

    @Test
    void testImportWorkflowSuppliesItsInstructions() {
        AgentToolDefinition importWorkflowDefinition = definitionNamed(
            definitionsWithAllProvidersPresent(), "importWorkflow");

        assertThat(importWorkflowDefinition.instructions(Set.of("importWorkflow")))
            .contains("createProject (if needed) → importWorkflow with the source")
            .contains("the projectId for a new workflow or the workflowId for an existing one");
    }

    @Test
    void testConverterCreateDoesNotResolveTheFactoryEagerly() {
        AtomicInteger getCount = new AtomicInteger();

        AgentToolChatClientFactory countingChatClientFactory = chatModel -> {
            getCount.incrementAndGet();

            return mock(ChatClient.class);
        };

        AgentToolDefinition converterDefinition = definitionNamed(
            definitionsWithAllProvidersPresent(), "importWorkflow");

        ToolCallback toolCallback = converterDefinition.create(countingChatClientFactory);

        assertThat(toolCallback).isNotNull();
        assertThat(getCount).hasValue(0);
    }

    @Test
    void testTheFactoryBuildsADistinctClientForAnOverrideModel() {
        RealDefinitions realDefinitions = buildRealDefinitions();

        for (DelegateCase delegateCase : DELEGATE_CASES) {
            AgentToolChatClientFactory factory =
                definitionNamed(realDefinitions.definitions(), delegateCase.definitionName())
                    .chatClientFactory(delegateCase.variant());

            assertThat(factory)
                .as("%s (%s) chatClientFactory", delegateCase.definitionName(), delegateCase.variant())
                .isNotNull();

            ChatClient defaultChatClient = factory.get(null);
            ChatClient overriddenChatClient = factory.get(mock(ChatModel.class));

            assertThat(overriddenChatClient)
                .as(
                    "%s (%s) rebuilt client for an override model", delegateCase.definitionName(),
                    delegateCase.variant())
                .isNotSameAs(defaultChatClient);
        }
    }

    @Test
    void testTheFactoryReturnsTheBeanClientForANullModel() {
        RealDefinitions realDefinitions = buildRealDefinitions();

        for (DelegateCase delegateCase : DELEGATE_CASES) {
            AgentToolChatClientFactory factory =
                definitionNamed(realDefinitions.definitions(), delegateCase.definitionName())
                    .chatClientFactory(delegateCase.variant());

            ChatClient beanClient = realDefinitions.beanClientsByKey()
                .get(delegateCase.fixtureKey());

            assertThat(factory.get(null))
                .as("%s (%s) default client", delegateCase.definitionName(), delegateCase.variant())
                .isSameAs(beanClient);
        }
    }

    @Test
    void testConverterPromptStillForbidsAsking() throws IOException {
        assertThat(readPrompt("/prompt_converter_build.txt")).contains("You must NEVER ask the user any questions");
    }

    @Test
    void testSubAgentPromptSaysItHasNoConnectionPickers() throws IOException {
        assertThat(readPrompt("/prompt_workflow_editor_build_sub_agent.txt"))
            .contains("You do not have these tools: selectConnection")
            .doesNotContain("askUserQuestion");
    }

    private String readPrompt(String path) throws IOException {
        try (InputStream inputStream = getClass().getResourceAsStream(path)) {
            assertThat(inputStream).isNotNull();

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<AgentToolDefinition> definitionsWithAllProvidersPresent() {
        AgentToolContributor contributor = workflowAgentToolContributor(
            present(mock(AgentToolChatClientFactory.class)), present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)), mock(SubAgentChatModelResolver.class),
            emptyProvider());

        return contributor.getAgentToolDefinitions();
    }

    private static RealDefinitions buildRealDefinitions() {
        ChatModel defaultChatModel = mock(ChatModel.class);

        DelegateFixture workflowEditorAsk =
            workflowEditorAskFixture(realWorkflowEditorAgentConfiguration(), defaultChatModel);
        DelegateFixture workflowEditorBuild =
            workflowEditorBuildFixture(realWorkflowEditorAgentConfiguration(), defaultChatModel);
        DelegateFixture converterBuild = converterBuildFixture(realConverterAgentConfiguration(), defaultChatModel);

        AgentToolContributor contributor = workflowAgentToolContributor(
            present(workflowEditorAsk.factory()), present(workflowEditorBuild.factory()),
            present(converterBuild.factory()), mock(SubAgentChatModelResolver.class), emptyProvider());

        Map<String, ChatClient> beanClientsByKey = Map.of(
            "workflowEditorAsk", workflowEditorAsk.beanClient(),
            "workflowEditorBuild", workflowEditorBuild.beanClient(),
            "converterBuild", converterBuild.beanClient());

        return new RealDefinitions(contributor.getAgentToolDefinitions(), beanClientsByKey);
    }

    private static DelegateFixture workflowEditorAskFixture(
        WorkflowEditorAgentConfiguration workflowEditorAgentConfiguration, ChatModel chatModel) {

        ReadProjectTools readProjectTools = mock(ReadProjectTools.class);
        ReadProjectWorkflowTools readProjectWorkflowTools = mock(ReadProjectWorkflowTools.class);
        ComponentTools componentTools = mock(ComponentTools.class);
        TaskTools taskTools = mock(TaskTools.class);
        WebSearchToolCallbackProvider webSearchToolCallbackProvider = mock(WebSearchToolCallbackProvider.class);
        Advisor questionAnswerAdvisor = mock(Advisor.class);

        ChatClient beanClient = workflowEditorAgentConfiguration.workflowEditorAskSubAgentChatClient(
            chatModel, readProjectTools, readProjectWorkflowTools, componentTools, taskTools, questionAnswerAdvisor);

        AgentToolChatClientFactory factory =
            workflowEditorAgentConfiguration.workflowEditorAskSubAgentChatClientFactory(
                beanClient, chatModel, readProjectTools, readProjectWorkflowTools, componentTools, taskTools,
                webSearchToolCallbackProvider, questionAnswerAdvisor);

        return new DelegateFixture(beanClient, factory);
    }

    private static DelegateFixture workflowEditorBuildFixture(
        WorkflowEditorAgentConfiguration workflowEditorAgentConfiguration, ChatModel chatModel) {

        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
        TaskTools taskTools = mock(TaskTools.class);
        ScriptTools scriptTools = mock(ScriptTools.class);
        ComponentTools componentTools = mock(ComponentTools.class);
        ObjectProvider<SubAgentAskRelay> subAgentAskRelayProvider = emptyProvider();

        ChatClient beanClient = workflowEditorAgentConfiguration.workflowEditorBuildSubAgentChatClient(
            chatModel, projectWorkflowTools, taskTools, scriptTools, componentTools, subAgentAskRelayProvider);

        AgentToolChatClientFactory factory =
            workflowEditorAgentConfiguration.workflowEditorBuildSubAgentChatClientFactory(
                beanClient, chatModel, projectWorkflowTools, taskTools, scriptTools, componentTools,
                subAgentAskRelayProvider, mock(WebSearchToolCallbackProvider.class));

        return new DelegateFixture(beanClient, factory);
    }

    private static DelegateFixture converterBuildFixture(
        ConverterAgentConfiguration converterAgentConfiguration, ChatModel chatModel) {

        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
        TaskTools taskTools = mock(TaskTools.class);
        ScriptTools scriptTools = mock(ScriptTools.class);

        ChatClient beanClient = converterAgentConfiguration.converterBuildSubAgentChatClient(
            chatModel, projectWorkflowTools, taskTools, scriptTools);

        AgentToolChatClientFactory factory = converterAgentConfiguration.converterBuildSubAgentChatClientFactory(
            beanClient, chatModel, projectWorkflowTools, taskTools, scriptTools,
            mock(WebSearchToolCallbackProvider.class));

        return new DelegateFixture(beanClient, factory);
    }

    private static AgentToolDefinition definitionNamed(List<AgentToolDefinition> definitions, String name) {
        return definitions.stream()
            .filter(definition -> name.equals(definition.name()))
            .findFirst()
            .orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> present(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(value);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static void stubCreateProjectWorkflowRecordingACapture(ProjectWorkflowTools projectWorkflowTools) {
        when(projectWorkflowTools.createProjectWorkflow(eq(7L), anyString(), any(ToolContext.class)))
            .thenAnswer(invocation -> {
                ToolContext toolContext = invocation.getArgument(2);

                Map<String, Object> context = toolContext.getContext();

                List<Map<String, Object>> captures = (List<Map<String, Object>>) context.get(
                    "bytechef.workflowEditor.persistedWorkflows");

                captures.add(
                    Map.of(
                        "created", true, "workflowId", "wf-new", "projectId", 7L, "projectWorkflowId", 1L, "name",
                        "Imported workflow"));

                return new ProjectWorkflowInfo(1L, 7L, 1, "wf-new", "uuid", null, null, List.of());
            });
    }

    private static AgentToolContributor workflowAgentToolContributor(
        ObjectProvider<AgentToolChatClientFactory> workflowEditorAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> workflowEditorBuildFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> converterBuildFactoryProvider,
        SubAgentChatModelResolver chatModelResolver,
        ObjectProvider<ProjectWorkflowLifecycleTools> projectWorkflowLifecycleToolsProvider) {

        return new WorkflowAgentToolContributorConfiguration().workflowAgentToolContributor(
            workflowEditorAskFactoryProvider, workflowEditorBuildFactoryProvider, converterBuildFactoryProvider,
            chatModelResolver, projectWorkflowLifecycleToolsProvider, emptyProvider());
    }

    private static ConverterAgentConfiguration realConverterAgentConfiguration() {
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider = emptyProvider();

        return new ConverterAgentConfiguration(
            promptResource(), mock(WorkflowValidatorTools.class), mock(WorkflowInstructionTools.class),
            agentToolCallbackContributorProvider);
    }

    private static WorkflowEditorAgentConfiguration realWorkflowEditorAgentConfiguration() {
        Resource promptResource = promptResource();
        ConnectionDefinitionService connectionDefinitionService = mock(ConnectionDefinitionService.class);
        WorkspaceConnectionFacade workspaceConnectionFacade = mock(WorkspaceConnectionFacade.class);
        ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);
        ActionDefinitionService actionDefinitionService = mock(ActionDefinitionService.class);
        ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);
        TriggerDefinitionService triggerDefinitionService = mock(TriggerDefinitionService.class);
        TriggerDefinitionFacade triggerDefinitionFacade = mock(TriggerDefinitionFacade.class);
        PropertyOptionsResolver propertyOptionsResolver = mock(PropertyOptionsResolver.class);
        ObjectProvider<AgentConnectionLister> connectionListerProvider = emptyProvider();
        ScopedConnectionGuard scopedConnectionGuard =
            new ScopedConnectionGuard(connectionListerProvider, emptyProvider());
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider = emptyProvider();

        return new WorkflowEditorAgentConfiguration(promptResource, promptResource, promptResource,
            mock(WorkflowValidatorTools.class), mock(WorkflowInstructionTools.class),
            new InteractivePickerToolCallbacksImpl(
                connectionDefinitionService, workspaceConnectionFacade, componentDefinitionService,
                actionDefinitionService, actionDefinitionFacade, triggerDefinitionService, triggerDefinitionFacade,
                mock(ClusterElementDefinitionService.class), mock(ClusterElementDefinitionFacade.class),
                propertyOptionsResolver, connectionListerProvider, scopedConnectionGuard),
            actionDefinitionService, actionDefinitionFacade, mock(ClusterElementDefinitionService.class),
            mock(ClusterElementDefinitionFacade.class), triggerDefinitionService, triggerDefinitionFacade,
            propertyOptionsResolver, scopedConnectionGuard, agentToolCallbackContributorProvider);
    }

    private static Resource promptResource() {
        return new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));
    }

    private record DelegateCase(String definitionName, AgentToolVariant variant, String fixtureKey) {
    }

    private record DelegateFixture(ChatClient beanClient, AgentToolChatClientFactory factory) {
    }

    private record RealDefinitions(List<AgentToolDefinition> definitions, Map<String, ChatClient> beanClientsByKey) {
    }
}
