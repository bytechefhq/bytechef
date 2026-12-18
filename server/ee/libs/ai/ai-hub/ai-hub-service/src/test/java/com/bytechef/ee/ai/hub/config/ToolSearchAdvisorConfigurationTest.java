/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.agui.spring.ai.TurnEndingToolCallingManager;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.advisor.PinnedToolSearchToolCallingAdvisor;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.event.AiHubChatDeletedEvent;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubClusterElementToolCallbacks;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.tool.ClusterElementToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogFeeder;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchCatalogWarmup;
import com.bytechef.ee.ai.hub.toolsearch.ToolSearchSessionEvictor;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ToolSearchAdvisorConfigurationTest {

    private final ToolSearchAdvisorConfiguration toolSearchAdvisorConfiguration = new ToolSearchAdvisorConfiguration();

    @Test
    void testAdvisorIsAbsentWithoutTheToolSearchVectorStore() {
        AiHubGlobalToolCatalog aiHubGlobalToolCatalog = new AiHubGlobalToolCatalog(
            ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, List.of(toolCallback("listComponents")));

        assertThat(
            ToolSearchAdvisorConfiguration.buildModeAdvisor(
                Mode.ASK, null, ObservationRegistry.NOOP, aiHubGlobalToolCatalog, null, securityContextRehydrator(),
                environment -> true,
                passThroughApprovalGate(), noDisabledTools()))
                    .isNull();
    }

    @Test
    void testAdvisorIsAbsentWithoutAModeCatalog() {
        assertThat(
            ToolSearchAdvisorConfiguration.buildModeAdvisor(
                Mode.ASK, mock(VectorStore.class), ObservationRegistry.NOOP, null, null,
                securityContextRehydrator(), environment -> true, passThroughApprovalGate(),
                noDisabledTools()))
                    .isNull();
    }

    @Test
    void testAdvisorIsBuiltWithoutTouchingTheCatalogTools() {
        ToolCallback catalogTool = toolCallback("listComponents");

        AiHubGlobalToolCatalog aiHubGlobalToolCatalog = new AiHubGlobalToolCatalog(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID, List.of(catalogTool));

        ToolSearchToolCallingAdvisor advisor = ToolSearchAdvisorConfiguration.buildModeAdvisor(
            Mode.BUILD, mock(VectorStore.class), ObservationRegistry.NOOP, aiHubGlobalToolCatalog, null,
            securityContextRehydrator(),
            environment -> true, passThroughApprovalGate(), noDisabledTools());

        assertThat(advisor).isInstanceOf(PinnedToolSearchToolCallingAdvisor.class);

        verify(catalogTool, never()).getToolDefinition();
    }

    @Test
    void testCatalogToolsAreWrappedAndKeyedByName() {
        ToolCallback listComponents = toolCallback("listComponents");
        ToolCallback getTask = toolCallback("getTask");

        when(listComponents.call(anyString(), any())).thenReturn("[]");

        Map<String, ToolCallback> callbackMap = ToolSearchAdvisorConfiguration.wrapCatalogToolCallbacks(
            List.of(listComponents, getTask), securityContextRehydrator(), passThroughApprovalGate());

        assertThat(callbackMap).containsOnlyKeys("listComponents", "getTask");
        assertThat(callbackMap.get("listComponents")).isNotSameAs(listComponents);
        assertThat(callbackMap.get("listComponents")
            .call("{}", null)).isEqualTo("[]");
    }

    @Test
    void testBuildModeReachesEveryClusterElementToolAndAskModeOnlyTheOnesThatRead() {
        ClusterElementDefinitionService clusterElementDefinitionService =
            mock(ClusterElementDefinitionService.class);
        AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks = clusterElementToolCallbacks(
            clusterElementDefinitionService);
        AiHubGlobalToolCatalog aiHubGlobalToolCatalog = new AiHubGlobalToolCatalog(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID, List.of(toolCallback("listComponents")));

        assertThat(
            ToolSearchAdvisorConfiguration.catalogCallbackMap(
                Mode.BUILD, aiHubGlobalToolCatalog, aiHubClusterElementToolCallbacks, securityContextRehydrator(),
                passThroughApprovalGate(), noDisabledTools()))
                    .containsOnlyKeys("listComponents", "slack_sendMessage", "slack_listChannels");
        assertThat(
            ToolSearchAdvisorConfiguration.catalogCallbackMap(
                Mode.ASK, aiHubGlobalToolCatalog, aiHubClusterElementToolCallbacks, securityContextRehydrator(),
                passThroughApprovalGate(), noDisabledTools()))
                    .containsOnlyKeys("listComponents", "slack_listChannels");
        verify(clusterElementDefinitionService, never()).getClusterElementDefinition(
            anyString(), anyInt(), anyString());
    }

    @Test
    void testAnUnapprovedClusterElementToolThatWritesIsHeldForApproval() {
        AiHubToolApprovalService aiHubToolApprovalService = mock(AiHubToolApprovalService.class);
        AiHubChatService aiHubChatService = mock(AiHubChatService.class);
        AiHubChat aiHubChat = new AiHubChat(3L);

        aiHubChat.setId(11L);
        aiHubChat.setThreadId("thread-1");
        aiHubChat.setWorkspaceId(7L);

        when(aiHubChatService.findNotDeletedByThreadId("thread-1")).thenReturn(Optional.of(aiHubChat));
        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(ClusterElementDefinitionFacade.class);
        AiHubToolApprovalPolicy aiHubToolApprovalPolicy = mock(AiHubToolApprovalPolicy.class);

        when(aiHubToolApprovalPolicy.decide(anyLong()))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of()));

        AiHubApprovalGate aiHubApprovalGate =
            new AiHubApprovalGate(aiHubToolApprovalPolicy, aiHubToolApprovalService, aiHubChatService);

        Map<String, ToolCallback> callbackMap = ToolSearchAdvisorConfiguration.catalogCallbackMap(
            Mode.BUILD,
            new AiHubGlobalToolCatalog(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID, List.of()),
            clusterElementToolCallbacks(mock(ClusterElementDefinitionService.class), clusterElementDefinitionFacade),
            securityContextRehydrator(), aiHubApprovalGate, noDisabledTools());

        String result = callbackMap.get("slack_sendMessage")
            .call(
                "{\"text\":\"hi\"}",
                new ToolContext(
                    AgentToolInvocationContext.builder()
                        .workspaceId(7L)
                        .userId(3L)
                        .environmentId(1L)
                        .conversationId("thread-1")
                        .build()
                        .toToolContext()));

        assertThat(result).contains("\"awaitingApproval\":true");
        verify(aiHubToolApprovalService).createPending(any());
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), any(), any(), anyLong(), any());
    }

    @Test
    void testADisabledClusterElementToolIsRefusedBeforeAnApprovalIsRequested() {
        AiHubDisabledToolService aiHubDisabledToolService = mock(AiHubDisabledToolService.class);
        AiHubToolApprovalService aiHubToolApprovalService = mock(AiHubToolApprovalService.class);
        ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(ClusterElementDefinitionFacade.class);

        when(aiHubDisabledToolService.getDisabledTools(3L, 7L, "thread-1"))
            .thenReturn(List.of(new AiHubDisabledTool(3L, 7L, null, "slack", "sendMessage")));

        Map<String, ToolCallback> callbackMap = ToolSearchAdvisorConfiguration.catalogCallbackMap(
            Mode.BUILD,
            new AiHubGlobalToolCatalog(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID, List.of()),
            clusterElementToolCallbacks(mock(ClusterElementDefinitionService.class), clusterElementDefinitionFacade),
            securityContextRehydrator(),
            new AiHubApprovalGate(
                mock(AiHubToolApprovalPolicy.class), aiHubToolApprovalService, mock(AiHubChatService.class)),
            new AiHubDisabledToolPolicy(aiHubDisabledToolService));

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(7L)
            .userId(3L)
            .environmentId(1L)
            .conversationId("thread-1")
            .build();

        String result = callbackMap.get("slack_sendMessage")
            .call("{\"text\":\"hi\"}", new ToolContext(agentToolInvocationContext.toToolContext()));

        assertThat(result).contains("slack_sendMessage", "off");
        verifyNoInteractions(aiHubToolApprovalService, clusterElementDefinitionFacade);
    }

    @Test
    void testSearchCoversTheClusterElementSessionsOfTheMode() {
        AiHubGlobalToolCatalog aiHubGlobalToolCatalog = new AiHubGlobalToolCatalog(
            ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, List.of());
        AiHubClusterElementToolCallbacks aiHubClusterElementToolCallbacks =
            new AiHubClusterElementToolCallbacks(Map::of);

        assertThat(ToolSearchAdvisorConfiguration.searchSessionIds(Mode.ASK, aiHubGlobalToolCatalog,
            aiHubClusterElementToolCallbacks))
                .containsExactlyInAnyOrder(
                    ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID,
                    ToolSearchCatalogFeeder.CLUSTER_ELEMENT_READ_SESSION_ID);
        assertThat(ToolSearchAdvisorConfiguration.searchSessionIds(Mode.BUILD, aiHubGlobalToolCatalog,
            aiHubClusterElementToolCallbacks))
                .contains(
                    ToolSearchCatalogFeeder.CLUSTER_ELEMENT_READ_SESSION_ID,
                    ToolSearchCatalogFeeder.CLUSTER_ELEMENT_WRITE_SESSION_ID);
        assertThat(ToolSearchAdvisorConfiguration.searchSessionIds(Mode.BUILD, aiHubGlobalToolCatalog, null))
            .containsExactly(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID);
    }

    @Test
    void testToolCallingManagerEndsTheTurnLikeTheAgent() {
        assertThat(ToolSearchAdvisorConfiguration.buildToolCallingManager(ObservationRegistry.NOOP, Map::of))
            .isInstanceOf(TurnEndingToolCallingManager.class);
    }

    @Test
    void testToolCallingManagerEndsATurnThatKeepsCallingAnUnknownToolTheSameWay() {
        ToolCallingManager toolCallingManager = ToolSearchAdvisorConfiguration.buildToolCallingManager(
            ObservationRegistry.NOOP, Map::of);

        List<Message> instructions = new ArrayList<>();

        instructions.add(new UserMessage("Build a workflow"));

        for (int index = 0; index < ToolCallBudget.MAX_IDENTICAL_CALLS; index++) {
            instructions.add(toolCallMessage("madeUpTool", "call-" + index));
            instructions.add(
                ToolResponseMessage.builder()
                    .responses(
                        List.of(new ToolResponseMessage.ToolResponse("call-" + index, "madeUpTool", "Error")))
                    .build());
        }

        ChatResponse chatResponse = new ChatResponse(List.of(new Generation(toolCallMessage("madeUpTool", "next"))));

        assertThatThrownBy(() -> toolCallingManager.executeToolCalls(new Prompt(instructions), chatResponse))
            .isInstanceOf(ToolCallLimitExceededException.class);
    }

    @Test
    void testFeederIsAbsentWithoutTheToolSearchVectorStore() {
        ToolSearchCatalogFeeder toolSearchCatalogFeeder = toolSearchAdvisorConfiguration.toolSearchCatalogFeeder(
            provider(mock(ClusterElementDefinitionService.class)), provider(null), provider(mock(JdbcTemplate.class)),
            new PgVectorStoreProperties(), provider(null));

        assertThat(toolSearchCatalogFeeder).isNull();
    }

    @Test
    void testFeederIsBuiltWhenEverythingIsPresent() {
        ToolSearchCatalogFeeder toolSearchCatalogFeeder = toolSearchAdvisorConfiguration.toolSearchCatalogFeeder(
            provider(mock(ClusterElementDefinitionService.class)), provider(mock(VectorStore.class)),
            provider(mock(JdbcTemplate.class)), new PgVectorStoreProperties(), provider(null));

        assertThat(toolSearchCatalogFeeder).isNotNull();
    }

    @Test
    void testEmbeddingModelIdentityNamesTheCopilotProviderAndModel() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ai.getCopilot()
            .getEmbedding()
            .setProvider(ApplicationProperties.Ai.Copilot.Embedding.Provider.OLLAMA);
        ai.getProvider()
            .getEmbedding()
            .getOllama()
            .getOptions()
            .setModel("nomic-embed-text");

        PgVectorStoreProperties properties = new PgVectorStoreProperties();

        properties.setDimensions(768);

        assertThat(ToolSearchAdvisorConfiguration.embeddingModelIdentity(applicationProperties, properties))
            .isEqualTo("OLLAMA:nomic-embed-text:768");
    }

    @Test
    void testToolSearchIsUnavailableWhenTheCatalogIsNotIndexed() {
        Predicate<Environment> toolSearchAvailability = ToolSearchAdvisorConfiguration.toolSearchAvailability(
            new ToolSearchCatalogWarmup(null, List.of(), Runnable::run), environment -> true);

        assertThat(toolSearchAvailability).rejects(Environment.PRODUCTION);
    }

    @Test
    void testToolSearchIsUnavailableWithoutWaitingWhileTheCatalogIsBeingIndexed() throws InterruptedException {
        ToolSearchCatalogFeeder toolSearchCatalogFeeder = mock(ToolSearchCatalogFeeder.class);
        List<Runnable> queuedTasks = new CopyOnWriteArrayList<>();
        CountDownLatch queuedLatch = new CountDownLatch(1);

        Predicate<Environment> toolSearchAvailability = ToolSearchAdvisorConfiguration.toolSearchAvailability(
            new ToolSearchCatalogWarmup(toolSearchCatalogFeeder, List.of(), task -> {
                queuedTasks.add(task);

                queuedLatch.countDown();
            }), environment -> true);

        assertThat(toolSearchAvailability).rejects(Environment.PRODUCTION);
        assertThat(queuedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(queuedTasks).hasSize(1);

        verifyNoInteractions(toolSearchCatalogFeeder);

        queuedTasks.forEach(Runnable::run);

        assertThat(toolSearchAvailability).accepts(Environment.PRODUCTION);
    }

    @Test
    void testToolSearchIsAvailableOnlyInAnEnvironmentThatCanEmbedTheQuery() throws InterruptedException {
        CountDownLatch indexedLatch = new CountDownLatch(1);

        ToolSearchCatalogWarmup toolSearchCatalogWarmup = new ToolSearchCatalogWarmup(
            mock(ToolSearchCatalogFeeder.class), List.of(), task -> {
                task.run();

                indexedLatch.countDown();
            });

        Predicate<Environment> toolSearchAvailability = ToolSearchAdvisorConfiguration.toolSearchAvailability(
            toolSearchCatalogWarmup, environment -> environment == Environment.PRODUCTION.ordinal());

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(indexedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(toolSearchAvailability)
            .accepts(Environment.PRODUCTION)
            .rejects(Environment.DEVELOPMENT);
    }

    @Test
    void testSessionEvictorClearsTheDeletedChatsSessionOnEveryAdvisor() {
        ToolSearchToolCallingAdvisor askAdvisor = mock(ToolSearchToolCallingAdvisor.class);
        ToolSearchToolCallingAdvisor buildAdvisor = mock(ToolSearchToolCallingAdvisor.class);

        ToolSearchSessionEvictor toolSearchSessionEvictor =
            new ToolSearchSessionEvictor(() -> List.of(askAdvisor, buildAdvisor));

        toolSearchSessionEvictor.onChatDeleted(new AiHubChatDeletedEvent(1L, "thread-1"));

        verify(askAdvisor).evictSession("thread-1");
        verify(buildAdvisor).evictSession("thread-1");
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenReturn(value);
        when(objectProvider.getIfAvailable(any())).thenAnswer(invocation -> value);
        when(objectProvider.getIfUnique(any())).thenAnswer(invocation -> value);

        return objectProvider;
    }

    private static ToolCallback toolCallback(String name) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(name)
                .description(name)
                .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                .build());

        return toolCallback;
    }

    private static AiHubClusterElementToolCallbacks clusterElementToolCallbacks(
        ClusterElementDefinitionService clusterElementDefinitionService) {

        return clusterElementToolCallbacks(clusterElementDefinitionService, mock(ClusterElementDefinitionFacade.class));
    }

    private static AiHubClusterElementToolCallbacks clusterElementToolCallbacks(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade) {

        ConnectionDefinitionService connectionDefinitionService = mock(ConnectionDefinitionService.class);

        when(connectionDefinitionService.getConnectionDefinition(anyString(), any()))
            .thenThrow(new NoSuchElementException("no connection"));

        AgentConnectionLister connectionLister = mock(AgentConnectionLister.class);

        return new AiHubClusterElementToolCallbacks(
            () -> Map.of(
                "slack_sendMessage",
                new ClusterElementToolCallback(
                    "slack_sendMessage", "Send a message", "slack", 1, "sendMessage", clusterElementDefinitionService,
                    clusterElementDefinitionFacade, connectionDefinitionService, connectionLister, List.of()),
                "slack_listChannels",
                new ClusterElementToolCallback(
                    "slack_listChannels", "List channels", "slack", 1, "listChannels",
                    clusterElementDefinitionService, clusterElementDefinitionFacade, connectionDefinitionService,
                    connectionLister, List.of())));
    }

    private static AssistantMessage toolCallMessage(String toolName, String callId) {
        return AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall(callId, "function", toolName, "{}")))
            .build();
    }

    @SuppressWarnings("unchecked")
    private static SecurityContextRehydrator securityContextRehydrator() {
        SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

        when(securityContextRehydrator.withUserSecurityContext(any(), any()))
            .thenAnswer(invocation -> invocation.getArgument(1, Supplier.class)
                .get());

        return securityContextRehydrator;
    }

    private static AiHubApprovalGate passThroughApprovalGate() {
        AiHubApprovalGate aiHubApprovalGate = mock(AiHubApprovalGate.class);

        when(aiHubApprovalGate.wrap(any())).thenAnswer(invocation -> invocation.getArgument(0));

        return aiHubApprovalGate;
    }

    private static AiHubDisabledToolPolicy noDisabledTools() {
        return new AiHubDisabledToolPolicy(mock(AiHubDisabledToolService.class));
    }
}
