/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.WorkspaceScopedToolCallbackFactory;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.component.ai.agent.chat.memory.builtin.util.BuiltInSessionRepositoryFactory;
import com.bytechef.component.ai.agent.chat.memory.builtin.util.BuiltInSessionRepositoryFactory.BuiltInSessionStore;
import com.bytechef.ee.ai.hub.agent.AiHubRoutingAgent;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.RunStopAdvisor;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.agent.WorkflowChatGuard;
import com.bytechef.ee.ai.hub.approval.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.approval.AiHubGatedToolFilterAdvisor;
import com.bytechef.ee.ai.hub.approval.AiHubPinnedToolCallbacks;
import com.bytechef.ee.ai.hub.approval.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.chat.AiHubChatAccessPolicy;
import com.bytechef.ee.ai.hub.chat.AiHubChatService;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.memory.NamespacedSessionRepository;
import com.bytechef.ee.ai.hub.metric.WorkflowChatMetrics;
import com.bytechef.ee.ai.hub.tool.AiHubAgentType;
import com.bytechef.ee.ai.hub.tool.AiHubChatArtifactRecorder;
import com.bytechef.ee.ai.hub.tool.AiHubWorkspaceResources;
import com.bytechef.ee.ai.hub.tool.CreateWorkflowChatToolCallback;
import com.bytechef.ee.ai.hub.tool.ListChatWorkflowsToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenAiAgentTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenCodeWorkflowTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenCustomComponentTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenWorkflowChatTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenWorkflowTabToolCallback;
import com.bytechef.ee.ai.hub.tool.SearchDocsTools;
import com.bytechef.ee.ai.hub.tool.UserRequestForwardingToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.ee.ai.hub.util.Mode;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnAiHub
public class AiHubConfiguration {

    private final Resource promptAiHubAskResource;
    private final Resource promptAiHubBuildResource;
    private final State state = new State();

    @SuppressFBWarnings("EI")
    public AiHubConfiguration(
        @Value("classpath:prompt_ai_hub_ask.txt") Resource promptAiHubAskResource,
        @Value("classpath:prompt_ai_hub_build.txt") Resource promptAiHubBuildResource) {

        this.promptAiHubAskResource = promptAiHubAskResource;
        this.promptAiHubBuildResource = promptAiHubBuildResource;
    }

    @Bean(defaultCandidate = false)
    AiHubModeToolCallbacks aiHubAskToolCallbacks(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        ObjectProvider<CustomComponentFacade> customComponentFacadeProvider, AgentToolCatalog agentToolCatalog,
        AiHubWorkspaceResources workspaceResources,
        WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory, AiHubChatService chatService,
        AiHubChatAccessPolicy chatAccessPolicy, AiHubToolApprovalPolicy toolApprovalPolicy,
        @Qualifier("copilotEmbeddingProviderStatusProvider") //
        ObjectProvider<EmbeddingProviderStatusProvider> embeddingProviderStatusProviderProvider,
        @Qualifier("copilotPgVectorStore") ObjectProvider<VectorStore> copilotPgVectorStoreProvider) {

        List<ContributedToolCallback> toolCallbacks = new ArrayList<>(
            contributedToolCallbacks(agentToolCallbackContributorProvider, AgentToolScope.AI_HUB_ASK));

        addUnpinned(
            toolCallbacks,
            searchDocsToolCallbacks(embeddingProviderStatusProviderProvider, copilotPgVectorStoreProvider));
        addPinned(toolCallbacks, openAiAgentTabToolCallbacks(workspaceResources, null));
        addPinned(toolCallbacks, List.of(new OpenWorkflowTabToolCallback(workspaceResources, null)));
        addPinned(toolCallbacks, openCustomComponentTabToolCallbacks(customComponentFacadeProvider, null));
        addPinned(toolCallbacks, openCodeWorkflowTabToolCallbacks(workspaceResources, null));
        addPinned(toolCallbacks, List.of(new OpenWorkflowChatTabToolCallback(chatService, chatAccessPolicy)));
        addPinned(
            toolCallbacks,
            agentToolCallbacks(
                agentToolCatalog, AgentToolScope.AI_HUB_ASK, AgentToolVariant.ASK, toolApprovalPolicy,
                workspaceScopedToolCallbackFactory));

        return new AiHubModeToolCallbacks(toolCallbacks);
    }

    @Bean(defaultCandidate = false)
    AiHubModeToolCallbacks aiHubBuildToolCallbacks(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        ObjectProvider<CustomComponentFacade> customComponentFacadeProvider, AgentToolCatalog agentToolCatalog,
        AiHubWorkspaceResources workspaceResources,
        WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory, AiHubChatService chatService,
        AiHubChatAccessPolicy chatAccessPolicy, AiHubChatArtifactRecorder aiHubChatArtifactRecorder,
        AiHubToolApprovalPolicy toolApprovalPolicy,
        @Qualifier("copilotEmbeddingProviderStatusProvider") //
        ObjectProvider<EmbeddingProviderStatusProvider> embeddingProviderStatusProviderProvider,
        @Qualifier("copilotPgVectorStore") ObjectProvider<VectorStore> copilotPgVectorStoreProvider) {

        List<ContributedToolCallback> toolCallbacks = new ArrayList<>(
            contributedToolCallbacks(agentToolCallbackContributorProvider, AgentToolScope.AI_HUB));

        addUnpinned(
            toolCallbacks,
            searchDocsToolCallbacks(embeddingProviderStatusProviderProvider, copilotPgVectorStoreProvider));
        addPinned(toolCallbacks, openAiAgentTabToolCallbacks(workspaceResources, aiHubChatArtifactRecorder));
        addPinned(
            toolCallbacks, List.of(new OpenWorkflowTabToolCallback(workspaceResources, aiHubChatArtifactRecorder)));
        addPinned(
            toolCallbacks,
            openCustomComponentTabToolCallbacks(customComponentFacadeProvider, aiHubChatArtifactRecorder));
        addPinned(
            toolCallbacks,
            openCodeWorkflowTabToolCallbacks(workspaceResources, aiHubChatArtifactRecorder));
        addPinned(toolCallbacks, List.of(new OpenWorkflowChatTabToolCallback(chatService, chatAccessPolicy)));
        addUnpinned(
            toolCallbacks,
            List.of(
                new ListChatWorkflowsToolCallback(workspaceResources),
                new CreateWorkflowChatToolCallback(chatService, workspaceResources)));

        List<ToolCallback> agentToolCallbacks = agentToolCallbacks(
            agentToolCatalog, AgentToolScope.AI_HUB, AgentToolVariant.BUILD, toolApprovalPolicy,
            workspaceScopedToolCallbackFactory);

        requireAgentToolCallbacks(agentToolCallbacks);

        addPinned(toolCallbacks, agentToolCallbacks);

        return new AiHubModeToolCallbacks(toolCallbacks);
    }

    @Bean(defaultCandidate = false)
    AiHubSpringAIAgent aiHubAskSpringAIAgent(
        AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        @Qualifier("aiHubAskToolCallbacks") AiHubModeToolCallbacks aiHubAskToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator, AiHubApprovalGate approvalGate,
        ObjectProvider<InFlightAiHubRunRegistry> inFlightRunRegistryProvider,
        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> overrideChatClientResolverProvider,
        ObjectProvider<WebSearchToolCallbackProvider> webSearchToolCallbackProviderProvider,
        @Qualifier("aiHubAskToolSearchToolCallAdvisor") //
        ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchToolCallAdvisorProvider)
        throws AGUIException {

        return buildAgent(
            AiHubAgentType.AI_HUB_ASK, Mode.ASK, promptAiHubAskResource, aiHubAskToolCallbacks.pinned(),
            aiHubSessionMemory, chatModel, securityContextRehydrator, approvalGate, inFlightRunRegistryProvider,
            overrideChatClientResolverProvider, webSearchToolCallbackProviderProvider,
            toolSearchToolCallAdvisorProvider);
    }

    @Bean(defaultCandidate = false)
    AiHubSpringAIAgent aiHubBuildSpringAIAgent(
        AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        @Qualifier("aiHubBuildToolCallbacks") AiHubModeToolCallbacks aiHubBuildToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator, AiHubApprovalGate approvalGate,
        ObjectProvider<InFlightAiHubRunRegistry> inFlightRunRegistryProvider,
        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> overrideChatClientResolverProvider,
        ObjectProvider<WebSearchToolCallbackProvider> webSearchToolCallbackProviderProvider,
        @Qualifier("aiHubBuildToolSearchToolCallAdvisor") //
        ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchToolCallAdvisorProvider)
        throws AGUIException {

        return buildAgent(
            AiHubAgentType.AI_HUB_BUILD, Mode.BUILD, promptAiHubBuildResource, aiHubBuildToolCallbacks.pinned(),
            aiHubSessionMemory, chatModel, securityContextRehydrator, approvalGate, inFlightRunRegistryProvider,
            overrideChatClientResolverProvider, webSearchToolCallbackProviderProvider,
            toolSearchToolCallAdvisorProvider);
    }

    @Bean(defaultCandidate = false)
    WebhookBridgeAgent webhookBridgeAgent(
        WebhookWorkflowExecutor webhookWorkflowExecutor, AiHubChatService chatService,
        WebhookResumeRegistry webhookResumeRegistry, JsonMapper jsonMapper, WorkflowChatMetrics workflowChatMetrics,
        AiHubSessionMemory aiHubSessionMemory, WorkflowChatGuard workflowChatGuard,
        ObjectProvider<JobFacade> jobFacadeProvider, InFlightAiHubRunRegistry inFlightRunRegistry)
        throws AGUIException {

        return new WebhookBridgeAgent(
            webhookWorkflowExecutor, chatService, webhookResumeRegistry, jsonMapper, workflowChatMetrics,
            aiHubSessionMemory, workflowChatGuard, jobFacadeProvider.getIfAvailable(), inFlightRunRegistry);
    }

    @Bean
    AiHubRoutingAgent aiHubAskRoutingAgent(
        @Qualifier("aiHubAskSpringAIAgent") AiHubSpringAIAgent aiHubAskSpringAIAgent,
        @Qualifier("webhookBridgeAgent") ObjectProvider<WebhookBridgeAgent> webhookBridgeAgentProvider,
        AiHubChatService chatService)
        throws AGUIException {

        return new AiHubRoutingAgent(
            AiHubAgentType.AI_HUB_ASK.key(), aiHubAskSpringAIAgent, webhookBridgeAgentProvider.getIfAvailable(),
            chatService);
    }

    @Bean
    AiHubRoutingAgent aiHubBuildRoutingAgent(
        @Qualifier("aiHubBuildSpringAIAgent") AiHubSpringAIAgent aiHubBuildSpringAIAgent,
        @Qualifier("webhookBridgeAgent") ObjectProvider<WebhookBridgeAgent> webhookBridgeAgentProvider,
        AiHubChatService chatService)
        throws AGUIException {

        return new AiHubRoutingAgent(
            AiHubAgentType.AI_HUB_BUILD.key(), aiHubBuildSpringAIAgent, webhookBridgeAgentProvider.getIfAvailable(),
            chatService);
    }

    @Bean
    AiHubSessionMemory aiHubSessionMemory(
        Environment environment, @Autowired(required = false) @Nullable JdbcTemplate jdbcTemplate) {

        BuiltInSessionStore builtInSessionStore = BuiltInSessionRepositoryFactory.create(environment, jdbcTemplate);

        return new AiHubSessionMemory(
            new NamespacedSessionRepository(
                builtInSessionStore.sessionRepository(), AiHubSessionMemory.SESSION_NAMESPACE),
            builtInSessionStore.closeable());
    }

    @Bean
    AiHubGlobalToolCatalog aiHubAskGlobalToolCatalog(
        @Qualifier("aiHubAskToolCallbacks") AiHubModeToolCallbacks aiHubAskToolCallbacks) {

        return new AiHubGlobalToolCatalog(
            ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, catalogToolCallbacks(aiHubAskToolCallbacks));
    }

    @Bean
    AiHubGlobalToolCatalog aiHubBuildGlobalToolCatalog(
        @Qualifier("aiHubBuildToolCallbacks") AiHubModeToolCallbacks aiHubBuildToolCallbacks) {

        return new AiHubGlobalToolCatalog(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID, catalogToolCallbacks(aiHubBuildToolCallbacks));
    }

    @Bean
    AiHubPinnedToolCallbacks aiHubPinnedToolCallbacks(
        @Qualifier("aiHubAskSpringAIAgent") AiHubSpringAIAgent aiHubAskSpringAIAgent,
        @Qualifier("aiHubBuildSpringAIAgent") AiHubSpringAIAgent aiHubBuildSpringAIAgent) {

        return mode -> mode == Mode.BUILD
            ? aiHubBuildSpringAIAgent.pinnedToolCallbacks()
            : aiHubAskSpringAIAgent.pinnedToolCallbacks();
    }

    static List<ContributedToolCallback> contributedToolCallbacks(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AgentToolScope scope) {

        return agentToolCallbackContributorProvider.orderedStream()
            .flatMap(agentToolCallbackContributor -> agentToolCallbackContributor.getToolCallbacks(scope)
                .stream())
            .toList();
    }

    static List<ToolCallback> catalogToolCallbacks(AiHubModeToolCallbacks modeToolCallbacks) {
        Map<String, ToolCallback> toolCallbacks = new LinkedHashMap<>();

        addAbsent(toolCallbacks, modeToolCallbacks.unpinned());

        Set<String> pinnedToolNames = modeToolCallbacks.pinnedToolNames();

        return toolCallbacks.values()
            .stream()
            .filter(toolCallback -> !pinnedToolNames.contains(
                toolCallback.getToolDefinition()
                    .name()))
            .toList();
    }

    private static void addAbsent(Map<String, ToolCallback> toolCallbacksByName, List<ToolCallback> toolCallbacks) {
        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            toolCallbacksByName.putIfAbsent(toolDefinition.name(), toolCallback);
        }
    }

    static List<ToolCallback> searchDocsToolCallbacks(
        ObjectProvider<EmbeddingProviderStatusProvider> embeddingProviderStatusProviderProvider,
        ObjectProvider<VectorStore> copilotPgVectorStoreProvider) {

        EmbeddingProviderStatusProvider embeddingProviderStatusProvider =
            embeddingProviderStatusProviderProvider.getIfAvailable();
        VectorStore copilotPgVectorStore = copilotPgVectorStoreProvider.getIfAvailable();

        if (embeddingProviderStatusProvider == null || copilotPgVectorStore == null) {
            return List.of();
        }

        return List.of(ToolCallbacks.from(new SearchDocsTools(embeddingProviderStatusProvider, copilotPgVectorStore)));
    }

    static List<ToolCallback> openAiAgentTabToolCallbacks(
        AiHubWorkspaceResources workspaceResources, @Nullable AiHubChatArtifactRecorder aiHubChatArtifactRecorder) {

        if (!workspaceResources.hasAiAgents()) {
            return List.of();
        }

        return List.of(new OpenAiAgentTabToolCallback(workspaceResources, aiHubChatArtifactRecorder));
    }

    static List<ToolCallback> agentToolCallbacks(
        AgentToolCatalog agentToolCatalog, AgentToolScope scope, AgentToolVariant variant,
        AiHubToolApprovalPolicy toolApprovalPolicy,
        WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory) {

        return agentToolCatalog.getByScope(
            scope, variant,
            (chatClient, definition) -> AiHubGatedToolFilterAdvisor.filter(chatClient, toolApprovalPolicy),
            (toolCallback, definition) -> workspaceScopedToolCallbackFactory.create(
                new UserRequestForwardingToolCallback(toolCallback)));
    }

    static List<ToolCallback> openCustomComponentTabToolCallbacks(
        ObjectProvider<CustomComponentFacade> customComponentFacadeProvider,
        @Nullable AiHubChatArtifactRecorder aiHubChatArtifactRecorder) {

        CustomComponentFacade customComponentFacade = customComponentFacadeProvider.getIfAvailable();

        if (customComponentFacade == null) {
            return List.of();
        }

        return List.of(new OpenCustomComponentTabToolCallback(customComponentFacade, aiHubChatArtifactRecorder));
    }

    static List<ToolCallback> openCodeWorkflowTabToolCallbacks(
        AiHubWorkspaceResources workspaceResources, @Nullable AiHubChatArtifactRecorder aiHubChatArtifactRecorder) {

        if (!workspaceResources.hasCodeWorkflows()) {
            return List.of();
        }

        return List.of(new OpenCodeWorkflowTabToolCallback(workspaceResources, aiHubChatArtifactRecorder));
    }

    private static void addPinned(
        List<ContributedToolCallback> contributedToolCallbacks, List<ToolCallback> toolCallbacks) {

        for (ToolCallback toolCallback : toolCallbacks) {
            contributedToolCallbacks.add(new ContributedToolCallback(toolCallback, true, false));
        }
    }

    private static void addUnpinned(
        List<ContributedToolCallback> contributedToolCallbacks, List<ToolCallback> toolCallbacks) {

        for (ToolCallback toolCallback : toolCallbacks) {
            contributedToolCallbacks.add(ContributedToolCallback.of(toolCallback));
        }
    }

    private static void requireAgentToolCallbacks(List<ToolCallback> agentToolCallbacks) {
        if (agentToolCallbacks.isEmpty()) {
            throw new IllegalStateException(
                "The AI Hub BUILD agent has no sub-agent tools, so it could not author workflows. They come from " +
                    "the Copilot's sub-agents: with bytechef.ai.hub.enabled=true, bytechef.ai.copilot.enabled=true " +
                    "must also be set and the Copilot's sub-agent chat clients must be available. Set " +
                    "bytechef.ai.hub.enabled=false to run without the AI Hub.");
        }
    }

    private AiHubSpringAIAgent buildAgent(
        AiHubAgentType agentType, Mode mode, Resource systemPromptResource, List<ToolCallback> toolCallbacks,
        AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        SecurityContextRehydrator securityContextRehydrator, AiHubApprovalGate approvalGate,
        ObjectProvider<InFlightAiHubRunRegistry> inFlightRunRegistryProvider,
        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> overrideChatClientResolverProvider,
        ObjectProvider<WebSearchToolCallbackProvider> webSearchToolCallbackProviderProvider,
        ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchToolCallAdvisorProvider)
        throws AGUIException {

        AiHubSpringAIAgent.Builder builder = AiHubSpringAIAgent.builder()
            .agentId(agentType.key())
            .chatModel(chatModel)
            .systemMessage(readSystemPrompt(systemPromptResource))
            .toolCallbacks(toolCallbacks)
            .state(state)
            .mode(mode)
            .securityContextRehydrator(securityContextRehydrator)
            .approvalGate(approvalGate);

        inFlightRunRegistryProvider
            .ifAvailable(inFlightRunRegistry -> builder.advisor(new RunStopAdvisor(inFlightRunRegistry)));
        builder.advisor(aiHubSessionMemory.createResentUserMessageAdvisor());
        builder.advisor(aiHubSessionMemory.createSessionMemoryAdvisor());
        builder.advisor(aiHubSessionMemory.createTurnEndingToolResultAdvisor(approvalGate::recordToolCallId));
        toolSearchToolCallAdvisorProvider.ifAvailable(builder::advisor);

        overrideChatClientResolverProvider.ifAvailable(builder::overrideChatClientResolver);
        webSearchToolCallbackProviderProvider.ifAvailable(builder::webSearchToolCallbackProvider);

        return builder.build();
    }

    private static String readSystemPrompt(Resource systemPromptResource) {
        try (InputStream inputStream = systemPromptResource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read system prompt resource: " + systemPromptResource.getDescription(), exception);
        }
    }
}
