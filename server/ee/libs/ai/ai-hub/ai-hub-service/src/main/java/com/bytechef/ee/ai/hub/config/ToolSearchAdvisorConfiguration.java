/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import com.agui.spring.ai.TurnEndingToolCallingManager;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.advisor.UnknownToolRecoveringToolCallingManager;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.MemoizationUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.advisor.PinnedToolSearchToolCallingAdvisor;
import com.bytechef.ee.ai.hub.agent.AiHubSpringAIAgent;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubClusterElementToolCallbacks;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.ee.ai.hub.tool.AiHubToolCallbackWrappers;
import com.bytechef.ee.ai.hub.tool.ClusterElementToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.CatalogToolIndex;
import com.bytechef.ee.ai.hub.toolsearch.LazyToolCallingManager;
import com.bytechef.ee.ai.hub.toolsearch.MapToolCallbackResolver;
import com.bytechef.ee.ai.hub.toolsearch.RunCatalogToolCallingManager;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogWarmup;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchSessionEvictor;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.configuration.domain.Environment;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor;
import org.springframework.ai.tool.toolsearch.index.vectorstore.VectorToolIndex;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnAiHub
public class ToolSearchAdvisorConfiguration {

    static final int MAX_SEARCH_RESULTS = 5;

    private static final Logger log = LoggerFactory.getLogger(ToolSearchAdvisorConfiguration.class);

    @Bean
    @Nullable
    ToolSearchCatalogFeeder toolSearchCatalogFeeder(
        ObjectProvider<ClusterElementDefinitionService> clusterElementDefinitionServiceProvider,
        @Qualifier("toolSearchLoaderPgVectorStore") ObjectProvider<VectorStore> toolSearchLoaderPgVectorStoreProvider,
        @Qualifier("pgVectorJdbcTemplate") ObjectProvider<JdbcTemplate> pgVectorJdbcTemplateProvider,
        PgVectorStoreProperties properties, ObjectProvider<ApplicationProperties> applicationPropertiesProvider) {

        ClusterElementDefinitionService clusterElementDefinitionService =
            clusterElementDefinitionServiceProvider.getIfAvailable();
        VectorStore toolSearchLoaderPgVectorStore = toolSearchLoaderPgVectorStoreProvider.getIfAvailable();
        JdbcTemplate pgVectorJdbcTemplate = pgVectorJdbcTemplateProvider.getIfAvailable();

        if (clusterElementDefinitionService == null || toolSearchLoaderPgVectorStore == null ||
            pgVectorJdbcTemplate == null) {

            return null;
        }

        return new ToolSearchCatalogFeeder(
            clusterElementDefinitionService, new VectorToolIndex(toolSearchLoaderPgVectorStore),
            embeddingModelIdentity(applicationPropertiesProvider.getIfAvailable(), properties), pgVectorJdbcTemplate,
            properties.getSchemaName(), AiHubPgVectorConfiguration.vectorTableName(properties));
    }

    @Bean
    ToolSearchCatalogWarmup toolSearchCatalogWarmup(
        ObjectProvider<ToolSearchCatalogFeeder> toolSearchCatalogFeederProvider,
        ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        @Qualifier("workerExecutor") Executor workerExecutor) {

        Stream<AiHubGlobalToolCatalog> aiHubGlobalToolCatalogStream = globalToolCatalogProvider.orderedStream();

        return new ToolSearchCatalogWarmup(
            toolSearchCatalogFeederProvider.getIfAvailable(), aiHubGlobalToolCatalogStream.toList(), workerExecutor);
    }

    @Bean
    @Nullable
    AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks(
        ObjectProvider<ClusterElementDefinitionService> clusterElementDefinitionServiceProvider,
        ObjectProvider<ClusterElementDefinitionFacade> clusterElementDefinitionFacadeProvider,
        ObjectProvider<ConnectionDefinitionService> connectionDefinitionServiceProvider,
        @Qualifier("workspaceAgentConnectionLister") //
        ObjectProvider<AgentConnectionLister> workspaceAgentConnectionListerProvider,
        List<ComponentRuleEnforcer> componentRuleEnforcers) {

        ClusterElementDefinitionService clusterElementDefinitionService =
            clusterElementDefinitionServiceProvider.getIfAvailable();
        ClusterElementDefinitionFacade clusterElementDefinitionFacade =
            clusterElementDefinitionFacadeProvider.getIfAvailable();
        ConnectionDefinitionService connectionDefinitionService = connectionDefinitionServiceProvider.getIfAvailable();
        AgentConnectionLister workspaceAgentConnectionLister =
            workspaceAgentConnectionListerProvider.getIfAvailable();

        if (clusterElementDefinitionService == null || clusterElementDefinitionFacade == null ||
            connectionDefinitionService == null || workspaceAgentConnectionLister == null) {

            log.warn("AI Hub component tools are unavailable: the component and connection services are missing");

            return null;
        }

        return AiHubClusterElementToolCallbacks.of(
            clusterElementDefinitionService, clusterElementDefinitionFacade, connectionDefinitionService,
            workspaceAgentConnectionLister, componentRuleEnforcers);
    }

    @Bean(defaultCandidate = false)
    @Nullable
    ToolSearchToolCallingAdvisor aiHubAskToolSearchToolCallAdvisor(
        @Qualifier("toolSearchPgVectorStore") ObjectProvider<VectorStore> toolSearchPgVectorStoreProvider,
        ObjectProvider<ObservationRegistry> observationRegistryProvider,
        ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        SecurityContextRehydrator securityContextRehydrator, ToolSearchCatalogWarmup toolSearchCatalogWarmup,
        AiHubApprovalGate aiHubApprovalGate, AiHubDisabledToolPolicy aiHubDisabledToolPolicy,
        ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider,
        @Qualifier("copilotEmbeddingProviderStatusProvider") //
        ObjectProvider<EmbeddingProviderStatusProvider> copilotEmbeddingProviderStatusProvider) {

        return buildModeAdvisor(
            Mode.ASK, toolSearchPgVectorStoreProvider.getIfAvailable(),
            observationRegistryProvider.getIfUnique(() -> ObservationRegistry.NOOP),
            findCatalog(globalToolCatalogProvider, ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID),
            clusterElementToolCallbacksProvider.getIfAvailable(), securityContextRehydrator,
            toolSearchAvailability(toolSearchCatalogWarmup, copilotEmbeddingProviderStatusProvider.getIfAvailable()),
            aiHubApprovalGate, aiHubDisabledToolPolicy);
    }

    @Bean(defaultCandidate = false)
    @Nullable
    ToolSearchToolCallingAdvisor aiHubBuildToolSearchToolCallAdvisor(
        @Qualifier("toolSearchPgVectorStore") ObjectProvider<VectorStore> toolSearchPgVectorStoreProvider,
        ObjectProvider<ObservationRegistry> observationRegistryProvider,
        ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider,
        SecurityContextRehydrator securityContextRehydrator, ToolSearchCatalogWarmup toolSearchCatalogWarmup,
        AiHubApprovalGate aiHubApprovalGate, AiHubDisabledToolPolicy aiHubDisabledToolPolicy,
        ObjectProvider<AiHubClusterElementToolCallbacks> clusterElementToolCallbacksProvider,
        @Qualifier("copilotEmbeddingProviderStatusProvider") //
        ObjectProvider<EmbeddingProviderStatusProvider> copilotEmbeddingProviderStatusProvider) {

        return buildModeAdvisor(
            Mode.BUILD, toolSearchPgVectorStoreProvider.getIfAvailable(),
            observationRegistryProvider.getIfUnique(() -> ObservationRegistry.NOOP),
            findCatalog(globalToolCatalogProvider, ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID),
            clusterElementToolCallbacksProvider.getIfAvailable(), securityContextRehydrator,
            toolSearchAvailability(toolSearchCatalogWarmup, copilotEmbeddingProviderStatusProvider.getIfAvailable()),
            aiHubApprovalGate, aiHubDisabledToolPolicy);
    }

    @Bean
    ToolSearchSessionEvictor toolSearchSessionEvictor(
        @Qualifier("aiHubAskToolSearchToolCallAdvisor") //
        ObjectProvider<ToolSearchToolCallingAdvisor> askToolSearchToolCallAdvisorProvider,
        @Qualifier("aiHubBuildToolSearchToolCallAdvisor") //
        ObjectProvider<ToolSearchToolCallingAdvisor> buildToolSearchToolCallAdvisorProvider) {

        return new ToolSearchSessionEvictor(
            () -> {
                List<ToolSearchToolCallingAdvisor> advisors = new ArrayList<>();

                askToolSearchToolCallAdvisorProvider.ifAvailable(advisors::add);
                buildToolSearchToolCallAdvisorProvider.ifAvailable(advisors::add);

                return advisors;
            });
    }

    public static @Nullable ToolSearchToolCallingAdvisor buildModeAdvisor(
        Mode mode, @Nullable VectorStore toolSearchPgVectorStore, ObservationRegistry observationRegistry,
        @Nullable AiHubGlobalToolCatalog aiHubGlobalToolCatalog,
        @Nullable AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator,
        Predicate<@Nullable Environment> toolSearchAvailability, AiHubApprovalGate aiHubApprovalGate,
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy) {

        if (aiHubGlobalToolCatalog == null) {
            return null;
        }

        List<ToolCallback> toolCallbacks = aiHubGlobalToolCatalog.toolCallbacks();

        if (toolSearchPgVectorStore == null) {
            log.warn(
                "AI Hub tool search is unavailable, so the agent gets the {} catalog tools of session {} directly " +
                    "and no component tools",
                toolCallbacks.size(), aiHubGlobalToolCatalog.sessionId());

            return null;
        }

        CatalogToolIndex searcher = new CatalogToolIndex(
            toolSearchPgVectorStore, searchSessionIds(mode, aiHubGlobalToolCatalog, aiHubClusterElementToolCallbacks));

        Supplier<Map<String, ToolCallback>> callbackMapSupplier = MemoizationUtils.memoize(
            () -> catalogCallbackMap(
                mode, aiHubGlobalToolCatalog, aiHubClusterElementToolCallbacks, securityContextRehydrator,
                aiHubApprovalGate, aiHubDisabledToolPolicy));

        Supplier<List<String>> directToolNamesSupplier = MemoizationUtils.memoize(
            () -> toolCallbacks.stream()
                .map(toolCallback -> toolCallback.getToolDefinition()
                    .name())
                .toList());

        return new PinnedToolSearchToolCallingAdvisor(
            buildToolCallingManager(observationRegistry, callbackMapSupplier), searcher, MAX_SEARCH_RESULTS,
            ChatMemory.CONVERSATION_ID, callbackMapSupplier, directToolNamesSupplier, toolSearchAvailability,
            invocationContext -> disabledToolNames(
                mode, aiHubClusterElementToolCallbacks, aiHubDisabledToolPolicy, invocationContext));
    }

    private static Set<String> disabledToolNames(
        Mode mode, @Nullable AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks,
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy, @Nullable AgentToolInvocationContext invocationContext) {

        if (aiHubClusterElementToolCallbacks == null) {
            return Set.of();
        }

        Map<String, ClusterElementToolCallback> clusterElementToolCallbacks =
            aiHubClusterElementToolCallbacks.toolCallbacks(mode);

        return aiHubDisabledToolPolicy.getDisabledToolNames(invocationContext, clusterElementToolCallbacks.values());
    }

    static Predicate<@Nullable Environment> toolSearchAvailability(
        ToolSearchCatalogWarmup toolSearchCatalogWarmup,
        @Nullable EmbeddingProviderStatusProvider copilotEmbeddingProviderStatusProvider) {

        return environment -> toolSearchCatalogWarmup.isReady() &&
            (environment == null || copilotEmbeddingProviderStatusProvider == null ||
                copilotEmbeddingProviderStatusProvider.isEmbeddingActive(environment.ordinal()));
    }

    static Map<String, ToolCallback> catalogCallbackMap(
        Mode mode, AiHubGlobalToolCatalog aiHubGlobalToolCatalog,
        @Nullable AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator, AiHubApprovalGate aiHubApprovalGate,
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy) {

        Map<String, ToolCallback> callbackMap = wrapCatalogToolCallbacks(
            aiHubGlobalToolCatalog.toolCallbacks(), securityContextRehydrator, aiHubApprovalGate);

        if (aiHubClusterElementToolCallbacks == null) {
            return callbackMap;
        }

        Map<String, ClusterElementToolCallback> modeClusterElementToolCallbacks =
            aiHubClusterElementToolCallbacks.toolCallbacks(mode);

        for (Map.Entry<String, ClusterElementToolCallback> entry : modeClusterElementToolCallbacks.entrySet()) {
            callbackMap.putIfAbsent(
                entry.getKey(),
                aiHubDisabledToolPolicy.wrap(
                    AiHubToolCallbackWrappers.wrap(entry.getValue(), securityContextRehydrator, aiHubApprovalGate),
                    entry.getValue()));
        }

        return callbackMap;
    }

    static Set<String> searchSessionIds(
        Mode mode, AiHubGlobalToolCatalog aiHubGlobalToolCatalog,
        @Nullable AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks) {

        if (aiHubClusterElementToolCallbacks == null) {
            return Set.of(aiHubGlobalToolCatalog.sessionId());
        }

        if (mode == Mode.BUILD) {
            return Set.of(
                aiHubGlobalToolCatalog.sessionId(), ToolSearchCatalogFeeder.CLUSTER_ELEMENT_READ_SESSION_ID,
                ToolSearchCatalogFeeder.CLUSTER_ELEMENT_WRITE_SESSION_ID);
        }

        return Set.of(aiHubGlobalToolCatalog.sessionId(), ToolSearchCatalogFeeder.CLUSTER_ELEMENT_READ_SESSION_ID);
    }

    static String embeddingModelIdentity(
        @Nullable ApplicationProperties applicationProperties, PgVectorStoreProperties properties) {

        String dimensions = String.valueOf(properties.getDimensions());

        if (applicationProperties == null) {
            return "unknown:" + dimensions;
        }

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot.Embedding.Provider provider = ai.getCopilot()
            .getEmbedding()
            .getProvider();

        ApplicationProperties.Ai.Provider.Embedding embedding = ai.getProvider()
            .getEmbedding();

        String model = provider == ApplicationProperties.Ai.Copilot.Embedding.Provider.OLLAMA
            ? embedding.getOllama()
                .getOptions()
                .getModel()
            : embedding.getOpenAi()
                .getOptions()
                .getModel();

        return provider + ":" + model + ":" + dimensions;
    }

    static Map<String, ToolCallback> wrapCatalogToolCallbacks(
        List<ToolCallback> toolCallbacks, SecurityContextRehydrator securityContextRehydrator,
        AiHubApprovalGate aiHubApprovalGate) {

        Map<String, ToolCallback> callbackMap = new LinkedHashMap<>();

        for (ToolCallback toolCallback : toolCallbacks) {
            ToolCallback wrapped = AiHubToolCallbackWrappers.wrap(
                toolCallback, securityContextRehydrator, aiHubApprovalGate);

            ToolDefinition toolDefinition = wrapped.getToolDefinition();

            callbackMap.put(toolDefinition.name(), wrapped);
        }

        return callbackMap;
    }

    static ToolCallingManager buildToolCallingManager(
        ObservationRegistry observationRegistry, Supplier<Map<String, ToolCallback>> callbackMapSupplier) {

        return new TurnEndingToolCallingManager(
            ToolCallBudget.guard(
                new LazyToolCallingManager(
                    () -> new RunCatalogToolCallingManager(
                        new UnknownToolRecoveringToolCallingManager(
                            ToolCallBudget.limit(DefaultToolCallingManager.builder())
                                .observationRegistry(observationRegistry)
                                .toolCallbackResolver(new MapToolCallbackResolver(callbackMapSupplier.get()))
                                .toolExecutionExceptionProcessor(new DefaultToolExecutionExceptionProcessor(false))
                                .build())))),
            AiHubSpringAIAgent::isTurnEnding);
    }

    private static @Nullable AiHubGlobalToolCatalog findCatalog(
        ObjectProvider<AiHubGlobalToolCatalog> globalToolCatalogProvider, String sessionId) {

        return globalToolCatalogProvider.orderedStream()
            .filter(catalog -> sessionId.equals(catalog.sessionId()))
            .findFirst()
            .orElse(null);
    }
}
