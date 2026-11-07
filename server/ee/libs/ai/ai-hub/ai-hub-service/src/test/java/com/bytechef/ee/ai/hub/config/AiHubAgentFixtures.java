/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.copilot.tool.InteractivePickerToolCallbacks;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.WorkspaceScopedToolCallbackFactory;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.automation.ai.agent.tool.config.AiAgentAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.ai.tool.AutomationWorkspaceScopedToolCallbackFactory;
import com.bytechef.automation.assetfile.service.AssetFileFacade;
import com.bytechef.automation.assetfile.tool.AssetFileToolCallbacksFactory;
import com.bytechef.automation.assetfile.tool.config.AssetFileAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.configuration.facade.ProjectCategoryFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectTagFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.DeploymentToolCallbacksFactory;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.ReadProjectTools;
import com.bytechef.automation.configuration.tool.ReadProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.ScopedProjectGuard;
import com.bytechef.automation.configuration.tool.config.ProjectAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.connection.tool.InteractivePickerToolCallbacksImpl;
import com.bytechef.automation.connection.tool.config.InteractivePickerAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.config.DataTableAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.knowledgebase.tool.config.KnowledgeBaseAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.knowledgebase.tool.knowledgebase.KnowledgeBaseToolCallbacksFactory;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionTools;
import com.bytechef.automation.workflow.execution.tool.config.WorkflowExecutionAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.approval.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.approval.AiHubToolApprovalDefaults;
import com.bytechef.ee.ai.hub.approval.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.approval.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.chat.AiHubChatAccessPolicy;
import com.bytechef.ee.ai.hub.chat.AiHubChatService;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.tool.AiHubChatArtifactRecorder;
import com.bytechef.ee.ai.hub.tool.AiHubWorkspaceResources;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionToolCallbacksFactory;
import com.bytechef.ee.automation.apiplatform.configuration.tool.config.ApiCollectionAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.automation.configuration.tool.CheckWorkflowAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.platform.component.rule.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleToolCallbacksFactory;
import com.bytechef.ee.platform.component.rule.tool.config.ComponentRuleAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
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
import com.bytechef.platform.component.tool.config.ComponentAgentToolCallbackContributorConfiguration;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseFacade;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools;
import com.bytechef.platform.workflow.tool.config.TaskDispatcherAgentToolCallbackContributorConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.io.ClassPathResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubAgentFixtures {

    static final Map<AgentToolScope, Set<String>> SCOPED_TOOL_NAMES = Map.of(
        AgentToolScope.AI_HUB,
        Set.of("buildWorkflow", "importWorkflow", "buildCustomComponent", "buildCodeWorkflow"),
        AgentToolScope.AI_HUB_ASK, Set.of("explainCodeWorkflow", "explainCustomComponent"));

    private static final Set<String> BUILD_WORKFLOW_TOOL_NAMES = Set.of(
        "buildWorkflow", "importWorkflow", "buildCustomComponent", "buildCodeWorkflow", "explainCustomComponent",
        "explainCodeWorkflow");

    public final AiHubChatArtifactRecorder artifactRecorder = mock(AiHubChatArtifactRecorder.class);
    public final AiHubToolApprovalService approvalService;
    public final AiHubChatService chatService;
    public final AiHubChatAccessPolicy chatAccessPolicy = mock(AiHubChatAccessPolicy.class);
    public final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
    public final CustomComponentFacade customComponentFacade = mock(CustomComponentFacade.class);
    public final ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory =
        new ApiCollectionToolCallbacksFactory(mock(ApiCollectionFacade.class));
    public final ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory =
        new ComponentRuleToolCallbacksFactory(
            mock(ComponentRuleService.class), mock(ComponentDefinitionService.class),
            mock(ClusterElementDefinitionService.class), mock(Evaluator.class));
    public final AssetFileToolCallbacksFactory assetFileToolCallbacksFactory = new AssetFileToolCallbacksFactory(
        mock(AssetFileFacade.class), null);
    public final DataTableToolCallbacksFactory dataTableToolCallbacksFactory = new DataTableToolCallbacksFactory(
        mock(WorkspaceDataTableFacade.class));
    public final KnowledgeBaseToolCallbacksFactory knowledgeBaseToolCallbacksFactory =
        new KnowledgeBaseToolCallbacksFactory(
            mock(WorkspaceKnowledgeBaseFacade.class), mock(KnowledgeBaseFacade.class),
            mock(KnowledgeBaseDocumentFacade.class));
    public final ChatModel chatModel = mock(ChatModel.class);
    public final ComponentTools componentTools = new ComponentTools(
        mock(ActionDefinitionFacade.class), mock(ComponentDefinitionFacade.class),
        mock(TriggerDefinitionFacade.class), null);
    public final TaskDispatcherTools taskDispatcherTools = new TaskDispatcherTools(null);
    public final TaskTools taskTools = new TaskTools(componentTools, taskDispatcherTools);
    public final PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);
    public final ProjectService projectService = mock(ProjectService.class);
    public final AiHubToolApprovalPolicy policy = mock(AiHubToolApprovalPolicy.class);
    public final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    public final ProjectFacade projectFacade = mock(ProjectFacade.class);
    public final ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
    public final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);
    public final AiHubWorkspaceResources workspaceResources = mock(AiHubWorkspaceResources.class);
    public final WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory =
        new AutomationWorkspaceScopedToolCallbackFactory(
            new StaticListableBeanFactory(Map.of("workspaceFacade", workspaceFacade))
                .getBeanProvider(WorkspaceFacade.class));

    public final AiHubApprovalGate approvalGate;
    public final AgentToolCatalog agentToolCatalog = mock(AgentToolCatalog.class);
    public final InteractivePickerToolCallbacks interactivePickerToolCallbacks;
    public final ProjectTools projectTools = new ProjectTools(
        mock(ProjectCategoryFacade.class), projectDeploymentFacade, projectFacade, mock(ProjectTagFacade.class),
        mock(ScopedProjectGuard.class), workspaceFacade);
    public final ProjectWorkflowLifecycleTools projectWorkflowLifecycleTools =
        new ProjectWorkflowLifecycleTools(projectWorkflowTools);
    public final InFlightAiHubRunRegistry inFlightRunRegistry = new InFlightAiHubRunRegistry();
    public final ReadProjectTools readProjectTools = new ReadProjectTools(projectTools);
    public final ReadProjectWorkflowTools readProjectWorkflowTools = new ReadProjectWorkflowTools(projectWorkflowTools);
    public final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);
    public final EmbeddingProviderStatusProvider embeddingProviderStatusProvider =
        mock(EmbeddingProviderStatusProvider.class);
    public final VectorStore copilotPgVectorStore = mock(VectorStore.class);
    public final WebSearchToolCallbackProvider webSearchToolCallbackProvider =
        mock(WebSearchToolCallbackProvider.class);
    public final WorkflowExecutionTools workflowExecutionTools = new WorkflowExecutionTools(
        mock(ProjectWorkflowExecutionFacade.class), mock(ScopedProjectGuard.class));
    public final AiHubSessionMemory sessionMemory = new AiHubSessionMemory(
        InMemorySessionRepository.builder()
            .build(),
        null);

    private final AiHubConfiguration configuration = new AiHubConfiguration(
        new ClassPathResource("prompt_ai_hub_ask.txt"), new ClassPathResource("prompt_ai_hub_build.txt"));

    public AiHubAgentFixtures(Set<String> catalogToolNames) {
        this(catalogToolNames, mock(AiHubChatService.class), mock(AiHubToolApprovalService.class));
    }

    @SuppressWarnings("unchecked")
    public AiHubAgentFixtures(
        Set<String> catalogToolNames, AiHubChatService chatService, AiHubToolApprovalService approvalService) {

        this.approvalGate = new AiHubApprovalGate(policy, approvalService, chatService);
        this.approvalService = approvalService;
        this.chatService = chatService;

        when(workspaceResources.hasAiAgents()).thenReturn(true);
        when(workspaceResources.hasCodeWorkflows()).thenReturn(true);
        when(policy.isGatedByDefault(anyString())).thenAnswer(
            invocation -> AiHubToolApprovalDefaults.isGatedByPrefix(invocation.getArgument(0, String.class)));
        when(securityContextRehydrator.withUserSecurityContext(any(), any()))
            .thenAnswer(invocation -> invocation.getArgument(1, Supplier.class)
                .get());

        interactivePickerToolCallbacks = new InteractivePickerToolCallbacksImpl(
            mock(ConnectionDefinitionService.class), mock(WorkspaceConnectionFacade.class),
            mock(ComponentDefinitionService.class), mock(ActionDefinitionService.class),
            mock(ActionDefinitionFacade.class), mock(TriggerDefinitionService.class),
            mock(TriggerDefinitionFacade.class), mock(ClusterElementDefinitionService.class),
            mock(ClusterElementDefinitionFacade.class), new PropertyOptionsResolver(securityContextRehydrator),
            mock(ObjectProvider.class), mock(ScopedConnectionGuard.class));

        when(agentToolCatalog.getByScope(
            any(AgentToolScope.class), any(AgentToolVariant.class), any(), any()))
                .thenAnswer(invocation -> {
                    Set<String> names = SCOPED_TOOL_NAMES.get(invocation.<AgentToolScope>getArgument(0));
                    BiFunction<ToolCallback, Object, ToolCallback> callbackDecorator = invocation.getArgument(3);

                    List<ToolCallback> toolCallbacks = new ArrayList<>();

                    for (String name : names) {
                        if (catalogToolNames.contains(name)) {
                            toolCallbacks.add(callbackDecorator.apply(stubToolCallback(name), null));
                        }
                    }

                    return toolCallbacks;
                });
    }

    public static AiHubAgentFixtures withBuildWorkflow() {
        return new AiHubAgentFixtures(BUILD_WORKFLOW_TOOL_NAMES);
    }

    public static AiHubAgentFixtures withBuildWorkflow(
        AiHubChatService chatService, AiHubToolApprovalService approvalService) {

        return new AiHubAgentFixtures(BUILD_WORKFLOW_TOOL_NAMES, chatService, approvalService);
    }

    public AiHubSpringAIAgent askAgent() throws AGUIException {
        return askAgent(chatModel, emptyProvider());
    }

    public AiHubSpringAIAgent askAgent(
        ChatModel defaultChatModel, AiHubSpringAIAgent.OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return askAgent(defaultChatModel, providerOf(overrideChatClientResolver));
    }

    public AiHubSpringAIAgent buildAgent() throws AGUIException {
        return buildAgent(chatModel, emptyProvider());
    }

    public AiHubSpringAIAgent buildAgent(
        ChatModel defaultChatModel, AiHubSpringAIAgent.OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return buildAgent(defaultChatModel, providerOf(overrideChatClientResolver));
    }

    private AiHubSpringAIAgent askAgent(
        ChatModel defaultChatModel,
        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        return configuration.aiHubAskSpringAIAgent(
            sessionMemory, defaultChatModel, askToolCallbacks(), securityContextRehydrator, approvalGate,
            inFlightRunRegistryProvider(), overrideChatClientResolverProvider, webSearchToolCallbackProviderProvider(),
            toolSearchAdvisorProvider());
    }

    private AiHubSpringAIAgent buildAgent(
        ChatModel defaultChatModel,
        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        return configuration.aiHubBuildSpringAIAgent(
            sessionMemory, defaultChatModel, buildToolCallbacks(), securityContextRehydrator, approvalGate,
            inFlightRunRegistryProvider(), overrideChatClientResolverProvider, webSearchToolCallbackProviderProvider(),
            toolSearchAdvisorProvider());
    }

    public List<AgentToolCallbackContributor> agentToolCallbackContributors() {
        return List.of(
            new ProjectAgentToolCallbackContributorConfiguration().projectAgentToolCallbackContributor(
                availableProvider(readProjectTools), availableProvider(readProjectWorkflowTools),
                availableProvider(projectTools), availableProvider(projectWorkflowLifecycleTools),
                deploymentToolCallbacksFactoryProvider()),
            new WorkflowExecutionAgentToolCallbackContributorConfiguration()
                .workflowExecutionAgentToolCallbackContributor(availableProvider(workflowExecutionTools)),
            new ComponentAgentToolCallbackContributorConfiguration().componentAgentToolCallbackContributor(
                componentToolsProvider(), availableProvider(taskTools)),
            new TaskDispatcherAgentToolCallbackContributorConfiguration().taskDispatcherAgentToolCallbackContributor(
                availableProvider(taskDispatcherTools)),
            new CheckWorkflowAgentToolCallbackContributorConfiguration().checkWorkflowAgentToolCallbackContributor(
                persistedWorkflowCheckerProvider(), projectServiceProvider()),
            new AiAgentAgentToolCallbackContributorConfiguration().aiAgentAgentToolCallbackContributor(
                aiAgentToolCallbacksFactoryProvider()),
            new AssetFileAgentToolCallbackContributorConfiguration().assetFileAgentToolCallbackContributor(
                availableProvider(assetFileToolCallbacksFactory)),
            new DataTableAgentToolCallbackContributorConfiguration().dataTableAgentToolCallbackContributor(
                availableProvider(dataTableToolCallbacksFactory), availableProvider(null)),
            new KnowledgeBaseAgentToolCallbackContributorConfiguration().knowledgeBaseAgentToolCallbackContributor(
                availableProvider(knowledgeBaseToolCallbacksFactory)),
            new ApiCollectionAgentToolCallbackContributorConfiguration().apiCollectionAgentToolCallbackContributor(
                availableProvider(apiCollectionToolCallbacksFactory)),
            new ComponentRuleAgentToolCallbackContributorConfiguration().componentRuleAgentToolCallbackContributor(
                availableProvider(componentRuleToolCallbacksFactory)),
            new InteractivePickerAgentToolCallbackContributorConfiguration()
                .interactivePickerAgentToolCallbackContributor(availableProvider(interactivePickerToolCallbacks)));
    }

    @SuppressWarnings("unchecked")
    public ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider() {
        List<AgentToolCallbackContributor> agentToolCallbackContributors = agentToolCallbackContributors();

        ObjectProvider<AgentToolCallbackContributor> provider = mock(ObjectProvider.class);

        when(provider.orderedStream()).thenAnswer(invocation -> agentToolCallbackContributors.stream());

        return provider;
    }

    public AiHubModeToolCallbacks askToolCallbacks() {
        return configuration.aiHubAskToolCallbacks(
            agentToolCallbackContributorProvider(), availableProvider(customComponentFacade), agentToolCatalog,
            workspaceResources, workspaceScopedToolCallbackFactory, chatService, chatAccessPolicy, policy,
            availableProvider(embeddingProviderStatusProvider), availableProvider(copilotPgVectorStore));
    }

    public AiHubGlobalToolCatalog askGlobalToolCatalog() {
        return configuration.aiHubAskGlobalToolCatalog(askToolCallbacks());
    }

    public AiHubGlobalToolCatalog buildGlobalToolCatalog() {
        return configuration.aiHubBuildGlobalToolCatalog(buildToolCallbacks());
    }

    public AiHubModeToolCallbacks buildToolCallbacks() {
        return configuration.aiHubBuildToolCallbacks(
            agentToolCallbackContributorProvider(), availableProvider(customComponentFacade), agentToolCatalog,
            workspaceResources, workspaceScopedToolCallbackFactory, chatService, chatAccessPolicy, artifactRecorder,
            policy, availableProvider(embeddingProviderStatusProvider), availableProvider(copilotPgVectorStore));
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<InFlightAiHubRunRegistry> inFlightRunRegistryProvider() {
        ObjectProvider<InFlightAiHubRunRegistry> provider = mock(ObjectProvider.class);

        doAnswer(invocation -> {
            invocation.<Consumer<InFlightAiHubRunRegistry>>getArgument(0)
                .accept(inFlightRunRegistry);

            return null;
        }).when(provider)
            .ifAvailable(any());

        return provider;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<WebSearchToolCallbackProvider> webSearchToolCallbackProviderProvider() {
        ObjectProvider<WebSearchToolCallbackProvider> provider = mock(ObjectProvider.class);

        doAnswer(invocation -> {
            invocation.<Consumer<WebSearchToolCallbackProvider>>getArgument(0)
                .accept(webSearchToolCallbackProvider);

            return null;
        }).when(provider)
            .ifAvailable(any());

        return provider;
    }

    @SuppressWarnings("unchecked")
    public ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider() {
        ObjectProvider<PersistedWorkflowChecker> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(persistedWorkflowChecker);

        return provider;
    }

    @SuppressWarnings("unchecked")
    public ObjectProvider<ProjectService> projectServiceProvider() {
        ObjectProvider<ProjectService> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(projectService);

        return provider;
    }

    @SuppressWarnings("unchecked")
    public ObjectProvider<ComponentTools> componentToolsProvider() {
        ObjectProvider<ComponentTools> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(componentTools);

        return provider;
    }

    @SuppressWarnings("unchecked")
    public ObjectProvider<DeploymentToolCallbacksFactory> deploymentToolCallbacksFactoryProvider() {
        ObjectProvider<DeploymentToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(
            new DeploymentToolCallbacksFactory(
                projectDeploymentFacade, mock(ProjectFacade.class), mock(ProjectWorkflowService.class)));

        return provider;
    }

    public ObjectProvider<AiAgentToolCallbacksFactory> aiAgentToolCallbacksFactoryProvider() {
        return availableProvider(
            new AiAgentToolCallbacksFactory(aiAgentFacade, mock(ClusterElementDefinitionService.class), null, null));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> availableProvider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(bean);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchAdvisorProvider() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> emptyProvider() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> providerOf(
        AiHubSpringAIAgent.OverrideChatClientResolver overrideChatClientResolver) {

        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> provider = mock(ObjectProvider.class);

        doAnswer(invocation -> {
            invocation.<Consumer<AiHubSpringAIAgent.OverrideChatClientResolver>>getArgument(0)
                .accept(overrideChatClientResolver);

            return null;
        }).when(provider)
            .ifAvailable(any());

        return provider;
    }

    private static ToolCallback stubToolCallback(String name) {
        return FunctionToolCallback.builder(name, (String input) -> "{\"result\":\"" + name + "\"}")
            .description(name)
            .inputType(String.class)
            .build();
    }
}
