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
import com.bytechef.ee.ai.hub.tool.OpenWorkflowChatTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenWorkflowTabToolCallback;
import com.bytechef.ee.ai.hub.tool.SearchDocsTools;
import com.bytechef.ee.ai.hub.tool.UserRequestForwardingToolCallback;
import com.bytechef.ee.ai.hub.util.Mode;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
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
 * Declares the AI Hub's two AG-UI {@link com.agui.server.LocalAgent}s, {@code ai_hub_ask} and {@code ai_hub_build}, and
 * the session memory both read and write. Each is an {@link AiHubRoutingAgent} that sends workflow chat turns to the
 * {@link WebhookBridgeAgent} and every other turn to its mode's {@link AiHubSpringAIAgent}.
 *
 * <p>
 * Tool lists are built explicitly (spec D3), never by sweeping every {@link ToolCallback} bean. ASK holds the read
 * views of the project, workflow and deployment tools, the read pickers, {@code openWorkflowTab} and
 * {@code openWorkflowChatTab}. BUILD holds the full project tools, the workflow lifecycle tools (no tool that writes
 * workflow content), the deployment write tools, every picker, {@code openWorkflowTab}, the workflow chat tools
 * ({@code openWorkflowChatTab}, {@code listChatWorkflows}, {@code createWorkflowChat}), and the {@code buildWorkflow} /
 * {@code importWorkflow} delegates, which are the only way it authors workflow content. The delegates' sub-agents never
 * see a tool the approval gate gates, by default or by a workspace rule ({@link AiHubGatedToolFilterAdvisor}).
 * </p>
 *
 * <p>
 * Gated on {@code bytechef.ai.hub.enabled} AND {@code bytechef.ai.copilot.enabled}: the delegates come from the
 * Copilot's sub-agents, so a hub without the Copilot cannot author workflows.
 * </p>
 *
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
    AiHubSpringAIAgent aiHubAskSpringAIAgent(
        AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AiHubWorkspaceResources workspaceResources, AiHubChatService chatService,
        AiHubChatAccessPolicy chatAccessPolicy, SecurityContextRehydrator securityContextRehydrator,
        AiHubApprovalGate approvalGate,
        ObjectProvider<InFlightAiHubRunRegistry> inFlightRunRegistryProvider,
        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> overrideChatClientResolverProvider,
        ObjectProvider<WebSearchToolCallbackProvider> webSearchToolCallbackProviderProvider,
        ObjectProvider<EmbeddingProviderStatusProvider> embeddingProviderStatusProviderProvider,
        @Qualifier("copilotPgVectorStore") ObjectProvider<VectorStore> copilotPgVectorStoreProvider)
        throws AGUIException {

        List<ToolCallback> toolCallbacks = new ArrayList<>(
            contributedToolCallbacks(agentToolCallbackContributorProvider, AgentToolScope.AI_HUB_ASK));

        toolCallbacks.addAll(
            searchDocsToolCallbacks(embeddingProviderStatusProviderProvider, copilotPgVectorStoreProvider));
        toolCallbacks.add(new OpenWorkflowTabToolCallback(workspaceResources, null));
        toolCallbacks.add(new OpenWorkflowChatTabToolCallback(chatService, chatAccessPolicy));

        return buildAgent(
            AiHubAgentType.AI_HUB_ASK, Mode.ASK, promptAiHubAskResource, toolCallbacks, aiHubSessionMemory, chatModel,
            securityContextRehydrator, approvalGate, inFlightRunRegistryProvider, overrideChatClientResolverProvider,
            webSearchToolCallbackProviderProvider);
    }

    @Bean(defaultCandidate = false)
    AiHubSpringAIAgent aiHubBuildSpringAIAgent(
        AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AgentToolCatalog agentToolCatalog, AiHubWorkspaceResources workspaceResources,
        WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory, AiHubChatService chatService,
        AiHubChatAccessPolicy chatAccessPolicy, AiHubChatArtifactRecorder aiHubChatArtifactRecorder,
        AiHubToolApprovalPolicy toolApprovalPolicy, SecurityContextRehydrator securityContextRehydrator,
        AiHubApprovalGate approvalGate, ObjectProvider<InFlightAiHubRunRegistry> inFlightRunRegistryProvider,
        ObjectProvider<AiHubSpringAIAgent.OverrideChatClientResolver> overrideChatClientResolverProvider,
        ObjectProvider<WebSearchToolCallbackProvider> webSearchToolCallbackProviderProvider,
        ObjectProvider<EmbeddingProviderStatusProvider> embeddingProviderStatusProviderProvider,
        @Qualifier("copilotPgVectorStore") ObjectProvider<VectorStore> copilotPgVectorStoreProvider)
        throws AGUIException {

        List<ToolCallback> toolCallbacks = new ArrayList<>(
            contributedToolCallbacks(agentToolCallbackContributorProvider, AgentToolScope.AI_HUB));

        toolCallbacks.addAll(
            searchDocsToolCallbacks(embeddingProviderStatusProviderProvider, copilotPgVectorStoreProvider));
        toolCallbacks.add(new OpenWorkflowTabToolCallback(workspaceResources, aiHubChatArtifactRecorder));
        toolCallbacks.add(new OpenWorkflowChatTabToolCallback(chatService, chatAccessPolicy));
        toolCallbacks.add(new ListChatWorkflowsToolCallback(workspaceResources));
        toolCallbacks.add(new CreateWorkflowChatToolCallback(chatService, workspaceResources));

        List<ToolCallback> agentToolCallbacks = agentToolCallbacks(
            agentToolCatalog, AgentToolScope.AI_HUB, AgentToolVariant.BUILD, toolApprovalPolicy,
            workspaceScopedToolCallbackFactory);

        requireAgentToolCallbacks(agentToolCallbacks);

        toolCallbacks.addAll(agentToolCallbacks);

        return buildAgent(
            AiHubAgentType.AI_HUB_BUILD, Mode.BUILD, promptAiHubBuildResource, toolCallbacks, aiHubSessionMemory,
            chatModel, securityContextRehydrator, approvalGate, inFlightRunRegistryProvider,
            overrideChatClientResolverProvider, webSearchToolCallbackProviderProvider);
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
    AiHubPinnedToolCallbacks aiHubPinnedToolCallbacks(
        @Qualifier("aiHubAskSpringAIAgent") AiHubSpringAIAgent aiHubAskSpringAIAgent,
        @Qualifier("aiHubBuildSpringAIAgent") AiHubSpringAIAgent aiHubBuildSpringAIAgent) {

        return mode -> mode == Mode.BUILD
            ? aiHubBuildSpringAIAgent.pinnedToolCallbacks()
            : aiHubAskSpringAIAgent.pinnedToolCallbacks();
    }

    static List<ToolCallback> contributedToolCallbacks(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AgentToolScope scope) {

        return agentToolCallbackContributorProvider.orderedStream()
            .flatMap(agentToolCallbackContributor -> agentToolCallbackContributor.getToolCallbacks(scope)
                .stream())
            .map(ContributedToolCallback::toolCallback)
            .toList();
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
        ObjectProvider<WebSearchToolCallbackProvider> webSearchToolCallbackProviderProvider)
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
