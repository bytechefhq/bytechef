/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.WebSearchToolCallbacks;
import com.bytechef.ai.tool.WorkspaceScopedToolCallbackFactory;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.catalog.AgentToolCatalog;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import com.bytechef.ai.tool.rule.BuildingRuleToolCallbacks;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.component.ai.agent.chat.memory.builtin.util.BuiltInSessionRepositoryFactory;
import com.bytechef.component.ai.agent.chat.memory.builtin.util.BuiltInSessionRepositoryFactory.BuiltInSessionStore;
import com.bytechef.ee.ai.hub.advisor.AiHubGatedToolFilterAdvisor;
import com.bytechef.ee.ai.hub.advisor.RunStopAdvisor;
import com.bytechef.ee.ai.hub.agent.AiHubAgentType;
import com.bytechef.ee.ai.hub.agent.AiHubChatClientResolver;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookBridgeAgent;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.agent.WorkflowChatGuard;
import com.bytechef.ee.ai.hub.agent.WorkflowChatRequestFollower;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.memory.NamespacedSessionRepository;
import com.bytechef.ee.ai.hub.progress.SubagentProgressToolCallback;
import com.bytechef.ee.ai.hub.progress.SubagentStepAdvisor;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkillResolver;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.tool.CreateWorkflowChatToolCallback;
import com.bytechef.ee.ai.hub.tool.ListChatWorkflowsToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenAiAgentTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenCodeWorkflowTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenCustomComponentTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenResourceTabToolCallbacksFactory;
import com.bytechef.ee.ai.hub.tool.OpenWorkflowChatTabToolCallback;
import com.bytechef.ee.ai.hub.tool.OpenWorkflowTabToolCallback;
import com.bytechef.ee.ai.hub.tool.UserRequestForwardingToolCallback;
import com.bytechef.ee.ai.hub.tool.memory.AiHubMemoryToolCallbackProvider;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryService;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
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
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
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
        ObjectProvider<AiAgentFacade> aiAgentFacadeProvider, ProjectWorkflowFacade projectWorkflowFacade,
        CustomComponentFacade customComponentFacade, ProjectCodeWorkflowFacade projectCodeWorkflowFacade,
        OpenResourceTabToolCallbacksFactory openResourceTabToolCallbacksFactory, AgentToolCatalog agentToolCatalog,
        WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory, @Lazy AiHubChatFacade aiHubChatFacade,
        AiHubToolApprovalPolicy aiHubToolApprovalPolicy) {

        List<ContributedToolCallback> toolCallbacks = new ArrayList<>(
            contributedToolCallbacks(agentToolCallbackContributorProvider, AgentToolScope.AI_HUB_ASK));

        addPinned(toolCallbacks, openAiAgentTabToolCallbacks(aiAgentFacadeProvider.getIfAvailable(), null));
        addPinned(toolCallbacks, List.of(new OpenWorkflowTabToolCallback(projectWorkflowFacade, null)));
        addPinned(toolCallbacks, openCustomComponentTabToolCallbacks(customComponentFacade, null));
        addPinned(toolCallbacks, List.of(new OpenCodeWorkflowTabToolCallback(projectCodeWorkflowFacade, null)));
        addPinned(toolCallbacks, openResourceTabToolCallbacksFactory.getToolCallbacks(null));
        addPinned(toolCallbacks, List.of(new OpenWorkflowChatTabToolCallback(aiHubChatFacade)));
        addPinned(
            toolCallbacks,
            agentToolCallbacks(
                agentToolCatalog, AgentToolScope.AI_HUB_ASK, AgentToolVariant.ASK, aiHubToolApprovalPolicy,
                workspaceScopedToolCallbackFactory));

        return new AiHubModeToolCallbacks(toolCallbacks);
    }

    @Bean(defaultCandidate = false)
    AiHubModeToolCallbacks aiHubBuildToolCallbacks(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        ObjectProvider<AiAgentFacade> aiAgentFacadeProvider, AgentToolCatalog agentToolCatalog,
        CustomComponentFacade customComponentFacade, ProjectCodeWorkflowFacade projectCodeWorkflowFacade,
        ProjectWorkflowFacade projectWorkflowFacade, ProjectDeploymentFacade projectDeploymentFacade,
        OpenResourceTabToolCallbacksFactory openResourceTabToolCallbacksFactory,
        WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory, @Lazy AiHubChatFacade aiHubChatFacade,
        ToolArtifactRecorder aiHubChatArtifactRecorder, AiHubToolApprovalPolicy aiHubToolApprovalPolicy) {

        List<ContributedToolCallback> toolCallbacks = new ArrayList<>(
            contributedToolCallbacks(agentToolCallbackContributorProvider, AgentToolScope.AI_HUB));

        addPinned(toolCallbacks,
            openAiAgentTabToolCallbacks(aiAgentFacadeProvider.getIfAvailable(), aiHubChatArtifactRecorder));
        addPinned(
            toolCallbacks, List.of(new OpenWorkflowTabToolCallback(projectWorkflowFacade, aiHubChatArtifactRecorder)));
        addPinned(
            toolCallbacks,
            openCustomComponentTabToolCallbacks(customComponentFacade, aiHubChatArtifactRecorder));
        addPinned(
            toolCallbacks,
            List.of(new OpenCodeWorkflowTabToolCallback(projectCodeWorkflowFacade, aiHubChatArtifactRecorder)));
        addPinned(toolCallbacks, openResourceTabToolCallbacksFactory.getToolCallbacks(aiHubChatArtifactRecorder));
        addPinned(toolCallbacks, List.of(new OpenWorkflowChatTabToolCallback(aiHubChatFacade)));
        addUnpinned(
            toolCallbacks,
            List.of(
                new ListChatWorkflowsToolCallback(projectDeploymentFacade),
                new CreateWorkflowChatToolCallback(aiHubChatFacade, projectDeploymentFacade)));

        List<ToolCallback> agentToolCallbacks = agentToolCallbacks(
            agentToolCatalog, AgentToolScope.AI_HUB, AgentToolVariant.BUILD, aiHubToolApprovalPolicy,
            workspaceScopedToolCallbackFactory);

        requireAgentToolCallbacks(agentToolCallbacks);

        addPinned(toolCallbacks, agentToolCallbacks);

        return new AiHubModeToolCallbacks(toolCallbacks);
    }

    @Bean
    AiHubSpringAIAgent aiHubAskSpringAIAgent(
        AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        @Qualifier("aiHubAskToolCallbacks") AiHubModeToolCallbacks aiHubAskToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator, AiHubApprovalGate aiHubApprovalGate,
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry, AiHubChatClientResolver aiHubChatClientResolver,
        WebSearchToolCallbacks webSearchToolCallbackProvider,
        AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider,
        ObjectProvider<AiHubAppliedSkillResolver> aiHubAppliedSkillResolverProvider,
        ObjectProvider<BuildingRulePromptProvider> buildingRulePromptProviderProvider,
        ObjectProvider<BuildingRuleToolCallbacks> buildingRuleToolCallbacksProvider,
        @Qualifier("aiHubAskToolSearchToolCallAdvisor") //
        ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchToolCallAdvisorProvider)
        throws AGUIException {

        return buildAgent(
            AiHubAgentType.AI_HUB_ASK, Mode.ASK, promptAiHubAskResource, aiHubAskToolCallbacks,
            aiHubSessionMemory, chatModel, securityContextRehydrator, aiHubApprovalGate, inFlightAiHubRunRegistry,
            aiHubChatClientResolver, webSearchToolCallbackProvider, aiHubMemoryToolCallbackProvider,
            aiHubAppliedSkillResolverProvider, buildingRulePromptProviderProvider, buildingRuleToolCallbacksProvider,
            toolSearchToolCallAdvisorProvider);
    }

    @Bean
    AiHubSpringAIAgent aiHubBuildSpringAIAgent(
        AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        @Qualifier("aiHubBuildToolCallbacks") AiHubModeToolCallbacks aiHubBuildToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator, AiHubApprovalGate aiHubApprovalGate,
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry, AiHubChatClientResolver aiHubChatClientResolver,
        WebSearchToolCallbacks webSearchToolCallbackProvider,
        AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider,
        ObjectProvider<AiHubAppliedSkillResolver> aiHubAppliedSkillResolverProvider,
        ObjectProvider<BuildingRulePromptProvider> buildingRulePromptProviderProvider,
        ObjectProvider<BuildingRuleToolCallbacks> buildingRuleToolCallbacksProvider,
        @Qualifier("aiHubBuildToolSearchToolCallAdvisor") //
        ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchToolCallAdvisorProvider)
        throws AGUIException {

        return buildAgent(
            AiHubAgentType.AI_HUB_BUILD, Mode.BUILD, promptAiHubBuildResource, aiHubBuildToolCallbacks,
            aiHubSessionMemory, chatModel, securityContextRehydrator, aiHubApprovalGate, inFlightAiHubRunRegistry,
            aiHubChatClientResolver, webSearchToolCallbackProvider, aiHubMemoryToolCallbackProvider,
            aiHubAppliedSkillResolverProvider, buildingRulePromptProviderProvider, buildingRuleToolCallbacksProvider,
            toolSearchToolCallAdvisorProvider);
    }

    @Bean
    WebhookBridgeAgent webhookBridgeAgent(
        WebhookWorkflowExecutor webhookWorkflowExecutor, AiHubChatService aiHubChatService,
        WebhookResumeRegistry webhookResumeRegistry, JsonMapper jsonMapper,
        AiHubSessionMemory aiHubSessionMemory, WorkflowChatGuard workflowChatGuard,
        ObjectProvider<JobFacade> jobFacadeProvider, InFlightAiHubRunRegistry inFlightAiHubRunRegistry,
        WorkflowChatRequestFollower workflowChatRequestFollower) throws AGUIException {

        return new WebhookBridgeAgent(
            webhookWorkflowExecutor, aiHubChatService, webhookResumeRegistry, jsonMapper,
            aiHubSessionMemory, workflowChatGuard, jobFacadeProvider.getIfAvailable(), inFlightAiHubRunRegistry,
            workflowChatRequestFollower);
    }

    @Bean
    WorkflowChatRequestFollower workflowChatRequestFollower(
        AiHubSessionMemory aiHubSessionMemory, ApprovalTaskFacade approvalTaskFacade, ApprovalTokens approvalTokens,
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry, JobService jobService, JsonMapper jsonMapper,
        @Value("${bytechef.public-url:#{null}}") @Nullable String publicUrl, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage) {

        return new WorkflowChatRequestFollower(
            aiHubSessionMemory, approvalTaskFacade, approvalTokens, inFlightAiHubRunRegistry, jobService, jsonMapper,
            publicUrl, taskExecutionService, taskFileStorage);
    }

    @Bean
    AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider(
        ObjectProvider<AiAutoMemoryService> aiAutoMemoryServiceProvider,
        @Value("classpath:prompt_ai_hub_memory.txt") Resource promptAiHubMemoryResource) {

        return new AiHubMemoryToolCallbackProvider(
            aiAutoMemoryServiceProvider.getIfAvailable(), readSystemPrompt(promptAiHubMemoryResource));
    }

    @Bean
    AiHubSessionMemory aiHubSessionMemory(Environment environment, JdbcTemplate jdbcTemplate) {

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

    static List<ContributedToolCallback> contributedToolCallbacks(
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        AgentToolScope scope) {

        return agentToolCallbackContributorProvider.orderedStream()
            .flatMap(agentToolCallbackContributor -> agentToolCallbackContributor.getToolCallbacks(scope)
                .stream())
            .toList();
    }

    static List<ToolCallback> catalogToolCallbacks(AiHubModeToolCallbacks aiHubModeToolCallbacks) {
        Map<String, ToolCallback> toolCallbacks = new LinkedHashMap<>();

        addAbsent(toolCallbacks, aiHubModeToolCallbacks.unpinned());

        Set<String> pinnedToolNames = aiHubModeToolCallbacks.pinnedToolNames();

        return toolCallbacks.values()
            .stream()
            .filter(toolCallback -> !pinnedToolNames.contains(
                toolCallback.getToolDefinition()
                    .name()))
            .toList();
    }

    static List<ToolCallback> agentToolCallbacksWithoutToolSearch(AiHubModeToolCallbacks aiHubModeToolCallbacks) {
        List<ToolCallback> toolCallbacks = new ArrayList<>(aiHubModeToolCallbacks.pinned());

        toolCallbacks.addAll(catalogToolCallbacks(aiHubModeToolCallbacks));

        return toolCallbacks;
    }

    private static void addAbsent(Map<String, ToolCallback> toolCallbacksByName, List<ToolCallback> toolCallbacks) {
        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            toolCallbacksByName.putIfAbsent(toolDefinition.name(), toolCallback);
        }
    }

    static List<ToolCallback> openAiAgentTabToolCallbacks(
        @Nullable AiAgentFacade aiAgentFacade, @Nullable ToolArtifactRecorder aiHubChatArtifactRecorder) {

        if (aiAgentFacade == null) {
            return List.of();
        }

        return List.of(new OpenAiAgentTabToolCallback(aiAgentFacade, aiHubChatArtifactRecorder));
    }

    static List<ToolCallback> agentToolCallbacks(
        AgentToolCatalog agentToolCatalog, AgentToolScope scope, AgentToolVariant variant,
        AiHubToolApprovalPolicy aiHubToolApprovalPolicy,
        WorkspaceScopedToolCallbackFactory workspaceScopedToolCallbackFactory) {

        return agentToolCatalog.getByScope(
            scope, variant,
            (chatClient, definition) -> SubagentStepAdvisor.attach(
                AiHubGatedToolFilterAdvisor.filter(chatClient, aiHubToolApprovalPolicy)),
            (toolCallback, definition) -> workspaceScopedToolCallbackFactory.create(
                SubagentProgressToolCallback.wrap(new UserRequestForwardingToolCallback(toolCallback))));
    }

    static List<ToolCallback> openCustomComponentTabToolCallbacks(
        CustomComponentFacade customComponentFacade,
        @Nullable ToolArtifactRecorder aiHubChatArtifactRecorder) {

        return List.of(new OpenCustomComponentTabToolCallback(customComponentFacade, aiHubChatArtifactRecorder));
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
                "The AI Hub BUILD agent has no sub-agent tools, so it could not author workflows. Set " +
                    "bytechef.ai.hub.enabled=false to run without the AI Hub.");
        }
    }

    private AiHubSpringAIAgent buildAgent(
        AiHubAgentType aiHubAgentType, Mode mode, Resource systemPromptResource,
        AiHubModeToolCallbacks aiHubModeToolCallbacks, AiHubSessionMemory aiHubSessionMemory, ChatModel chatModel,
        SecurityContextRehydrator securityContextRehydrator, AiHubApprovalGate aiHubApprovalGate,
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry, AiHubChatClientResolver aiHubChatClientResolver,
        WebSearchToolCallbacks webSearchToolCallbackProvider,
        AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider,
        ObjectProvider<AiHubAppliedSkillResolver> aiHubAppliedSkillResolverProvider,
        ObjectProvider<BuildingRulePromptProvider> buildingRulePromptProviderProvider,
        ObjectProvider<BuildingRuleToolCallbacks> buildingRuleToolCallbacksProvider,
        ObjectProvider<ToolSearchToolCallingAdvisor> toolSearchToolCallAdvisorProvider)
        throws AGUIException {

        ToolSearchToolCallingAdvisor toolSearchToolCallingAdvisor = toolSearchToolCallAdvisorProvider.getIfAvailable();

        List<ToolCallback> toolCallbacks = toolSearchToolCallingAdvisor == null
            ? agentToolCallbacksWithoutToolSearch(aiHubModeToolCallbacks) : aiHubModeToolCallbacks.pinned();

        AiHubSpringAIAgent.Builder builder = AiHubSpringAIAgent.builder()
            .agentId(aiHubAgentType.key())
            .chatModel(chatModel)
            .systemMessage(readSystemPrompt(systemPromptResource))
            .toolCallbacks(toolCallbacks)
            .state(state)
            .mode(mode)
            .securityContextRehydrator(securityContextRehydrator)
            .approvalGate(aiHubApprovalGate)
            .chatClientResolver(aiHubChatClientResolver);

        builder.advisor(new RunStopAdvisor(inFlightAiHubRunRegistry));
        builder.advisor(aiHubSessionMemory.createResentUserMessageAdvisor());
        builder.advisor(aiHubSessionMemory.createSessionMemoryAdvisor());
        builder.advisor(aiHubSessionMemory.createTurnEndingToolResultAdvisor(aiHubApprovalGate::recordToolCallId));

        if (toolSearchToolCallingAdvisor != null) {
            builder.advisor(toolSearchToolCallingAdvisor);
        }

        builder.webSearchToolCallbackProvider(webSearchToolCallbackProvider);
        builder.memoryToolCallbackProvider(aiHubMemoryToolCallbackProvider);
        builder.appliedSkillResolver(aiHubAppliedSkillResolverProvider.getIfAvailable());
        builder.buildingRulePromptProvider(buildingRulePromptProviderProvider.getIfAvailable());
        builder.buildingRuleToolCallbacks(buildingRuleToolCallbacksProvider.getIfAvailable());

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
