/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.copilot.tool.InteractivePickerToolCallbacks;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.ai.tool.WebSearchToolCallbacks;
import com.bytechef.ai.tool.WorkspaceScopedToolCallbackFactory;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.automation.ai.agent.tool.config.AiAgentAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.tool.McpServerToolCallbacksFactory;
import com.bytechef.automation.ai.mcp.tool.config.McpServerAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.ai.tool.AutomationWorkspaceScopedToolCallbackFactory;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.tool.AssetFileToolCallbacksFactory;
import com.bytechef.automation.assetfile.tool.config.AssetFileAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.configuration.facade.ProjectCategoryFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectTagFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.DeploymentToolCallbacksFactory;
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
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.automation.datasync.tool.config.DataSyncAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.knowledgebase.tool.config.KnowledgeBaseAgentToolCallbackContributorConfiguration;
import com.bytechef.automation.knowledgebase.tool.knowledgebase.KnowledgeBaseToolCallbacksFactory;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionTools;
import com.bytechef.automation.workflow.execution.tool.config.WorkflowExecutionAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.ai.hub.agent.AiHubChatClientResolver;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkillResolver;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.tool.OpenResourceTabToolCallbacksFactory;
import com.bytechef.ee.ai.hub.tool.memory.AiHubMemoryToolCallbackProvider;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionToolCallbacksFactory;
import com.bytechef.ee.automation.apiplatform.configuration.tool.config.ApiCollectionAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
import com.bytechef.ee.platform.ai.agent.eval.tool.config.AiAgentEvalAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.ApiConnectorToolCallbacksFactory;
import com.bytechef.ee.platform.apiconnector.tool.config.ApiConnectorAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.ee.platform.component.rule.tool.componentrule.ComponentRuleToolCallbacksFactory;
import com.bytechef.ee.platform.component.rule.tool.config.ComponentRuleAgentToolCallbackContributorConfiguration;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.config.ReportProblemAgentToolCallbackContributorConfiguration;
import com.bytechef.platform.ai.tool.config.SearchDocsAgentToolCallbackContributorConfiguration;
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
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools;
import com.bytechef.platform.workflow.tool.config.TaskDispatcherAgentToolCallbackContributorConfiguration;
import com.bytechef.platform.workflow.validator.WorkflowTaskValidator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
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

    public final ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);
    public final AiHubToolApprovalService aiHubToolApprovalService;
    public final AiHubChatService aiHubChatService;
    public final AiHubChatFacade aiHubChatFacade = mock(AiHubChatFacade.class);
    public final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
    public final CustomComponentFacade customComponentFacade = mock(CustomComponentFacade.class);
    public final ProjectCodeWorkflowFacade projectCodeWorkflowFacade = mock(ProjectCodeWorkflowFacade.class);
    public final ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory =
        new ApiCollectionToolCallbacksFactory(
            mock(ApiCollectionFacade.class), mock(ProjectFacade.class), mock(ProjectWorkflowFacade.class));
    public final AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory =
        new AiAgentEvalToolCallbacksFactory(mock(AiAgentEvalFacade.class));
    public final ApiConnectorToolCallbacksFactory apiConnectorToolCallbacksFactory =
        new ApiConnectorToolCallbacksFactory(mock(ApiConnectorFacade.class), true);
    public final ComponentRuleToolCallbacksFactory componentRuleToolCallbacksFactory =
        new ComponentRuleToolCallbacksFactory(
            mock(ComponentRuleFacade.class), mock(ComponentDefinitionService.class),
            mock(ClusterElementDefinitionService.class), mock(Evaluator.class));
    public final AssetFileToolCallbacksFactory assetFileToolCallbacksFactory = new AssetFileToolCallbacksFactory(
        mock(AssetFileFacade.class), null);
    public final DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory = new DataSyncToolCallbacksFactory(
        mock(ClusterElementDefinitionService.class), mock(ComponentDefinitionService.class),
        mock(DataSyncFacade.class), mock(TriggerScheduler.class));
    public final McpServerToolCallbacksFactory mcpServerToolCallbacksFactory = new McpServerToolCallbacksFactory(
        mock(McpProjectFacade.class), mock(McpProjectWorkflowFacade.class), mock(WorkspaceMcpServerFacade.class));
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
    public final TaskTools taskTools = new TaskTools(
        componentTools, taskDispatcherTools, mock(WorkflowTaskValidator.class));
    public final AiHubToolApprovalPolicy aiHubToolApprovalPolicy = mock(AiHubToolApprovalPolicy.class);
    public final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    public final ProjectFacade projectFacade = mock(ProjectFacade.class);
    public final ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
    public final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);
    public final ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);
    public final WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory =
        new AutomationWorkspaceScopedToolCallbackFactory(
            new StaticListableBeanFactory(Map.of("workspaceFacade", workspaceFacade))
                .getBeanProvider(WorkspaceFacade.class));

    public volatile @Nullable UnaryOperator<String> helper;

    public final AiHubApprovalGate aiHubApprovalGate;
    public final AgentToolCatalog agentToolCatalog = mock(AgentToolCatalog.class);
    public final InteractivePickerToolCallbacks interactivePickerToolCallbacks;
    public final ProjectTools projectTools = new ProjectTools(
        mock(ProjectCategoryFacade.class), projectDeploymentFacade, projectFacade, mock(ProjectTagFacade.class),
        mock(ScopedProjectGuard.class), workspaceFacade);
    public final ProjectWorkflowLifecycleTools projectWorkflowLifecycleTools =
        new ProjectWorkflowLifecycleTools(projectWorkflowTools);
    public final InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
    public final ReadProjectTools readProjectTools = new ReadProjectTools(projectTools);
    public final ReadProjectWorkflowTools readProjectWorkflowTools = new ReadProjectWorkflowTools(projectWorkflowTools);
    public final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);
    public final EmbeddingProviderStatusProvider embeddingProviderStatusProvider =
        mock(EmbeddingProviderStatusProvider.class);
    public final VectorStore copilotPgVectorStore = mock(VectorStore.class);
    public final WebSearchToolCallbacks webSearchToolCallbackProvider =
        mock(WebSearchToolCallbacks.class);
    public final AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider =
        new AiHubMemoryToolCallbackProvider(null, "");
    public final WorkflowExecutionTools workflowExecutionTools = new WorkflowExecutionTools(
        mock(ProjectWorkflowExecutionFacade.class), mock(ScopedProjectGuard.class));
    public final AiHubSessionMemory aiHubSessionMemory = new AiHubSessionMemory(
        InMemorySessionRepository.builder()
            .build(),
        null);

    public final OpenResourceTabToolCallbacksFactory openResourceTabToolCallbacksFactory =
        new OpenResourceTabToolCallbacksFactory(
            availableProvider(mock(A2aServerFacade.class)), availableProvider(mock(ApiCollectionFacade.class)),
            availableProvider(mock(ApiConnectorFacade.class)), availableProvider(mock(AssetFileFacade.class)),
            availableProvider(mock(ComponentRuleFacade.class)), availableProvider(mock(DataSyncFacade.class)),
            availableProvider(projectDeploymentFacade), availableProvider(projectFacade),
            availableProvider(mock(ProjectWorkflowExecutionFacade.class)),
            availableProvider(mock(WorkspaceKnowledgeBaseFacade.class)),
            availableProvider(mock(WorkspaceMcpServerFacade.class)));

    private final AiHubConfiguration aiHubConfiguration = new AiHubConfiguration(
        new ClassPathResource("prompt_ai_hub_ask.txt"), new ClassPathResource("prompt_ai_hub_build.txt"));
    private @Nullable ToolSearchToolCallingAdvisor toolSearchAdvisor;
    private @Nullable WorkspaceGuardrailsProvider workspaceGuardrailsProvider;

    public AiHubAgentFixtures(Set<String> catalogToolNames) {
        this(catalogToolNames, mock(AiHubChatService.class), mock(AiHubToolApprovalService.class));
    }

    @SuppressWarnings("unchecked")
    public AiHubAgentFixtures(
        Set<String> catalogToolNames, AiHubChatService aiHubChatService,
        AiHubToolApprovalService aiHubToolApprovalService) {

        this.aiHubApprovalGate =
            new AiHubApprovalGate(aiHubToolApprovalPolicy, aiHubToolApprovalService, aiHubChatService);
        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.aiHubChatService = aiHubChatService;

        when(aiHubToolApprovalPolicy.isGatedByDefault(anyString())).thenAnswer(
            invocation -> ToolApprovalDefaults.isGatedByPrefix(invocation.getArgument(0, String.class)));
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
                            toolCallbacks
                                .add(callbackDecorator.apply(new HelperToolCallback(stubToolCallback(name)), null));
                        }
                    }

                    return toolCallbacks;
                });
    }

    public static AiHubAgentFixtures withBuildWorkflow() {
        return new AiHubAgentFixtures(BUILD_WORKFLOW_TOOL_NAMES);
    }

    public static AiHubAgentFixtures withBuildWorkflow(
        AiHubChatService aiHubChatService, AiHubToolApprovalService aiHubToolApprovalService) {

        return new AiHubAgentFixtures(BUILD_WORKFLOW_TOOL_NAMES, aiHubChatService, aiHubToolApprovalService);
    }

    public AiHubAgentFixtures withWorkspaceGuardrailsProvider(
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider) {

        this.workspaceGuardrailsProvider = workspaceGuardrailsProvider;

        return this;
    }

    public AiHubAgentFixtures withToolSearch() {
        return withToolSearchAdvisor(mock(ToolSearchToolCallingAdvisor.class));
    }

    public AiHubAgentFixtures withToolSearchAdvisor(ToolSearchToolCallingAdvisor toolSearchAdvisor) {
        this.toolSearchAdvisor = toolSearchAdvisor;

        return this;
    }

    public AiHubSpringAIAgent askAgent() throws AGUIException {
        return askAgent(chatModel, defaultChatClientResolver());
    }

    public AiHubSpringAIAgent askAgent(ChatModel defaultChatModel, AiHubChatClientResolver aiHubChatClientResolver)
        throws AGUIException {

        return aiHubConfiguration.aiHubAskSpringAIAgent(
            aiHubSessionMemory, defaultChatModel, askToolCallbacks(), securityContextRehydrator, aiHubApprovalGate,
            inFlightAiHubRunRegistry, aiHubChatClientResolver, webSearchToolCallbackProvider,
            aiHubMemoryToolCallbackProvider, appliedSkillResolverProvider(), toolSearchAdvisorProvider(),
            workspaceGuardrailsProviderProvider());
    }

    public AiHubSpringAIAgent buildAgent() throws AGUIException {
        return buildAgent(chatModel, defaultChatClientResolver());
    }

    public AiHubSpringAIAgent buildAgent(ChatModel defaultChatModel, AiHubChatClientResolver aiHubChatClientResolver)
        throws AGUIException {

        return aiHubConfiguration.aiHubBuildSpringAIAgent(
            aiHubSessionMemory, defaultChatModel, buildToolCallbacks(), securityContextRehydrator, aiHubApprovalGate,
            inFlightAiHubRunRegistry, aiHubChatClientResolver, webSearchToolCallbackProvider,
            aiHubMemoryToolCallbackProvider, appliedSkillResolverProvider(), toolSearchAdvisorProvider(),
            workspaceGuardrailsProviderProvider());
    }

    public AiHubModeToolCallbacks askToolCallbacks() {
        return aiHubConfiguration.aiHubAskToolCallbacks(
            agentToolCallbackContributorProvider(), availableProvider(aiAgentFacade), projectWorkflowFacade,
            customComponentFacade, projectCodeWorkflowFacade, openResourceTabToolCallbacksFactory, agentToolCatalog,
            workspaceScopedToolCallbackFactory, aiHubChatFacade, aiHubToolApprovalPolicy);
    }

    public AiHubGlobalToolCatalog askGlobalToolCatalog() {
        return aiHubConfiguration.aiHubAskGlobalToolCatalog(askToolCallbacks());
    }

    public AiHubGlobalToolCatalog buildGlobalToolCatalog() {
        return aiHubConfiguration.aiHubBuildGlobalToolCatalog(buildToolCallbacks());
    }

    public AiHubModeToolCallbacks buildToolCallbacks() {
        return aiHubConfiguration.aiHubBuildToolCallbacks(
            agentToolCallbackContributorProvider(), availableProvider(aiAgentFacade), agentToolCatalog,
            customComponentFacade, projectCodeWorkflowFacade, projectWorkflowFacade,
            projectDeploymentFacade, openResourceTabToolCallbacksFactory,
            workspaceScopedToolCallbackFactory, aiHubChatFacade, artifactRecorder, aiHubToolApprovalPolicy);
    }

    private AiHubChatClientResolver defaultChatClientResolver() {
        AiHubChatClientResolver aiHubChatClientResolver = mock(AiHubChatClientResolver.class);

        when(aiHubChatClientResolver.resolve(any())).thenReturn(ChatClient.create(chatModel));

        return aiHubChatClientResolver;
    }

    public List<AgentToolCallbackContributor> agentToolCallbackContributors() {
        return List.of(
            new ProjectAgentToolCallbackContributorConfiguration().projectAgentToolCallbackContributor(
                availableProvider(readProjectTools), availableProvider(readProjectWorkflowTools),
                availableProvider(projectTools), availableProvider(projectWorkflowLifecycleTools),
                deploymentToolCallbacksFactoryProvider(), availableProvider(null)),
            new WorkflowExecutionAgentToolCallbackContributorConfiguration()
                .workflowExecutionAgentToolCallbackContributor(availableProvider(workflowExecutionTools)),
            new ComponentAgentToolCallbackContributorConfiguration().componentAgentToolCallbackContributor(
                componentToolsProvider(), availableProvider(taskTools)),
            new TaskDispatcherAgentToolCallbackContributorConfiguration().taskDispatcherAgentToolCallbackContributor(
                availableProvider(taskDispatcherTools)),
            new SearchDocsAgentToolCallbackContributorConfiguration().searchDocsAgentToolCallbackContributor(
                availableProvider(embeddingProviderStatusProvider), availableProvider(copilotPgVectorStore)),
            new ReportProblemAgentToolCallbackContributorConfiguration().reportProblemAgentToolCallbackContributor(
                availableProvider(() -> List.of(stubToolCallback("reportProblem")))),
            new AiAgentAgentToolCallbackContributorConfiguration().aiAgentAgentToolCallbackContributor(
                aiAgentToolCallbacksFactoryProvider()),
            new AssetFileAgentToolCallbackContributorConfiguration().assetFileAgentToolCallbackContributor(
                availableProvider(assetFileToolCallbacksFactory)),
            new DataSyncAgentToolCallbackContributorConfiguration().dataSyncAgentToolCallbackContributor(
                availableProvider(dataSyncToolCallbacksFactory)),
            new McpServerAgentToolCallbackContributorConfiguration().mcpServerAgentToolCallbackContributor(
                availableProvider(mcpServerToolCallbacksFactory)),
            new DataTableAgentToolCallbackContributorConfiguration().dataTableAgentToolCallbackContributor(
                availableProvider(dataTableToolCallbacksFactory), availableProvider(null)),
            new KnowledgeBaseAgentToolCallbackContributorConfiguration().knowledgeBaseAgentToolCallbackContributor(
                availableProvider(knowledgeBaseToolCallbacksFactory)),
            new ApiCollectionAgentToolCallbackContributorConfiguration().apiCollectionAgentToolCallbackContributor(
                availableProvider(apiCollectionToolCallbacksFactory)),
            new AiAgentEvalAgentToolCallbackContributorConfiguration().aiAgentEvalAgentToolCallbackContributor(
                availableProvider(aiAgentEvalToolCallbacksFactory)),
            new ApiConnectorAgentToolCallbackContributorConfiguration().apiConnectorAgentToolCallbackContributor(
                apiConnectorToolCallbacksFactory),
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
                projectDeploymentFacade, mock(ProjectFacade.class)));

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
    private static ObjectProvider<AiHubAppliedSkillResolver> appliedSkillResolverProvider() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchAdvisorProvider() {
        return toolSearchAdvisor == null ? mock(ObjectProvider.class) : availableProvider(toolSearchAdvisor);
    }

    private ObjectProvider<WorkspaceGuardrailsProvider> workspaceGuardrailsProviderProvider() {
        StaticListableBeanFactory staticListableBeanFactory = new StaticListableBeanFactory();

        if (workspaceGuardrailsProvider != null) {
            staticListableBeanFactory.addBean("workspaceGuardrailsProvider", workspaceGuardrailsProvider);
        }

        return staticListableBeanFactory.getBeanProvider(WorkspaceGuardrailsProvider.class);
    }

    private static ToolCallback stubToolCallback(String name) {
        return FunctionToolCallback.builder(name, (String input) -> "{\"result\":\"" + name + "\"}")
            .description(name)
            .inputType(String.class)
            .build();
    }

    private final class HelperToolCallback implements ToolCallback {

        private final ToolCallback delegate;

        private HelperToolCallback(ToolCallback delegate) {
            this.delegate = delegate;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return delegate.getToolDefinition();
        }

        @Override
        public String call(String toolInput) {
            UnaryOperator<String> currentHelper = helper;

            return currentHelper == null ? delegate.call(toolInput) : currentHelper.apply(toolInput);
        }
    }
}
