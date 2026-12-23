/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.agui.spring.ai.AgUiFunctionToolCallback;
import com.agui.spring.ai.AgUiToolCallListener;
import com.agui.spring.ai.SpringAIAgent;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.tool.AiHubToolCallbackWrappers;
import com.bytechef.ee.ai.hub.tool.ClusterElementToolCallback;
import com.bytechef.ee.ai.hub.toolsearch.CatalogToolIndex;
import com.bytechef.ee.ai.hub.toolsearch.RunCatalogToolCallingManager;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.toolsearch.ToolSearchResponse;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class PinnedToolSearchToolCallingAdvisorTest {

    private final CatalogToolIndex toolIndex = mock(CatalogToolIndex.class);
    private final ToolCallingManager toolCallingManager = mock(ToolCallingManager.class);

    @Test
    void testStaticToolsSurviveSearchNarrowingOnCallPath() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        ToolCallback specialist = toolCallback("buildWorkflow");
        ToolCallback resourceTool = toolCallback("listDataTables");

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor();

        ChatClientRequest request = createRequest(specialist, resourceTool);

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertThat(toolNames(afterBeforeCall)).contains("buildWorkflow", "listDataTables");
    }

    @Test
    void testStaticToolsSurviveSearchNarrowingOnStreamPath() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        ToolCallback specialist = toolCallback("buildWorkflow");
        ToolCallback resourceTool = toolCallback("listDataTables");

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor();

        ChatClientRequest request = createRequest(specialist, resourceTool);

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoopStream(request, null);
        ChatClientRequest afterBeforeStream = pinnedToolSearchToolCallingAdvisor.doBeforeStream(afterInitialize, null);

        assertThat(toolNames(afterBeforeStream)).contains("buildWorkflow", "listDataTables");
    }

    @Test
    void testDiscoveredCatalogToolBecomesCallableAfterSearch() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        ToolCallback agentTool = toolCallback("askUserQuestion");

        ToolCallback catalogTool = toolCallback("searchProjects");

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor(List.of(catalogTool));

        ToolResponseMessage searchHit = ToolResponseMessage.builder()
            .responses(List.of(new ToolResponse("call-1", "toolSearchTool", "[\"searchProjects\"]")))
            .build();
        Prompt prompt = new Prompt(
            List.of(new SystemMessage("base system"), new UserMessage("hi"), searchHit),
            ToolCallingChatOptions.builder()
                .toolCallbacks(agentTool)
                .build());
        ChatClientRequest request = ChatClientRequest.builder()
            .prompt(prompt)
            .context(ChatMemory.CONVERSATION_ID, "conv-1")
            .build();

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertThat(toolNames(afterBeforeCall)).contains("searchProjects");

        ToolCallingChatOptions options = (ToolCallingChatOptions) Objects.requireNonNull(
            afterBeforeCall.prompt()
                .getOptions());

        assertThat(options.getToolCallbacks()).contains(catalogTool);
    }

    @Test
    void testAFailedSearchDoesNotEndTheTurnOnCallPath() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor =
            createAdvisor(List.of(toolCallback("listProjects"), toolCallback("searchProjects")));

        ChatClientRequest request = createRequestWithFailedSearch();

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertFoundToolsAreOfferedAndTheFailureIsKept(afterInitialize, afterBeforeCall);
    }

    @Test
    void testAFailedSearchDoesNotEndTheTurnOnStreamPath() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor =
            createAdvisor(List.of(toolCallback("listProjects"), toolCallback("searchProjects")));

        ChatClientRequest request = createRequestWithFailedSearch();

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoopStream(request, null);
        ChatClientRequest afterBeforeStream = pinnedToolSearchToolCallingAdvisor.doBeforeStream(afterInitialize, null);

        assertFoundToolsAreOfferedAndTheFailureIsKept(afterInitialize, afterBeforeStream);
    }

    private static void assertFoundToolsAreOfferedAndTheFailureIsKept(
        ChatClientRequest afterInitialize, ChatClientRequest afterBefore) {

        assertThat(toolNames(afterBefore)).contains("toolSearchTool", "listProjects", "searchProjects");

        Prompt initializedPrompt = afterInitialize.prompt();
        Prompt prompt = afterBefore.prompt();

        assertThat(prompt.getInstructions()).isEqualTo(initializedPrompt.getInstructions());
    }

    private static ChatClientRequest createRequestWithFailedSearch() {
        ToolResponseMessage failedSearch = ToolResponseMessage.builder()
            .responses(
                List.of(
                    new ToolResponse("call-1", "toolSearchTool", "The embedding provider is unavailable"),
                    new ToolResponse("call-2", "toolSearchTool", "[\"listProjects\"]")))
            .build();
        ToolResponseMessage emptySearch = ToolResponseMessage.builder()
            .responses(List.of(new ToolResponse("call-3", "toolSearchTool", "null")))
            .build();
        ToolResponseMessage search = ToolResponseMessage.builder()
            .responses(List.of(new ToolResponse("call-4", "toolSearchTool", "[\"searchProjects\"]")))
            .build();

        Prompt prompt = new Prompt(
            List.of(
                new SystemMessage("base system"), new UserMessage("hi"), failedSearch, emptySearch, search),
            ToolCallingChatOptions.builder()
                .toolCallbacks(toolCallback("askUserQuestion"))
                .build());

        return ChatClientRequest.builder()
            .prompt(prompt)
            .context(ChatMemory.CONVERSATION_ID, "conv-1")
            .build();
    }

    @Test
    void testADisabledToolFoundEarlierIsNotOfferedAndIsLeftOutOfTheSearch() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        CatalogToolIndex visibleToolIndex = mock(CatalogToolIndex.class);

        when(toolIndex.withoutTools(Set.of("slack_sendMessage"))).thenReturn(visibleToolIndex);
        when(visibleToolIndex.search(any())).thenReturn(new ToolSearchResponse(List.of(), 0, null));

        AtomicReference<AgentToolInvocationContext> invocationContextReference = new AtomicReference<>();

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor(
            List.of(toolCallback("slack_sendMessage"), toolCallback("searchProjects")),
            invocationContext -> {
                invocationContextReference.set(invocationContext);

                return Set.of("slack_sendMessage");
            });

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(7L)
            .userId(3L)
            .build();

        ToolResponseMessage searchHit = ToolResponseMessage.builder()
            .responses(
                List.of(
                    new ToolResponse("call-1", "toolSearchTool", "[\"slack_sendMessage\",\"searchProjects\"]")))
            .build();
        ChatClientRequest request = ChatClientRequest.builder()
            .prompt(
                new Prompt(
                    List.of(new SystemMessage("base system"), new UserMessage("hi"), searchHit),
                    ToolCallingChatOptions.builder()
                        .toolCallbacks(toolCallback("askUserQuestion"))
                        .toolContext(agentToolInvocationContext.toToolContext())
                        .build()))
            .context(ChatMemory.CONVERSATION_ID, "conv-1")
            .build();

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertThat(invocationContextReference.get()).isEqualTo(agentToolInvocationContext);
        assertThat(toolNames(afterBeforeCall)).contains("toolSearchTool", "askUserQuestion", "searchProjects")
            .doesNotContain("slack_sendMessage");

        Prompt prompt = afterBeforeCall.prompt();

        ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) Objects.requireNonNull(
            prompt.getOptions(), "prompt options");

        List<ToolCallback> toolCallbacks = Objects.requireNonNull(
            toolCallingChatOptions.getToolCallbacks(), "tool callbacks");

        ToolCallback toolSearchCallback = toolCallbacks.stream()
            .filter(toolCallback -> "toolSearchTool".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();

        toolSearchCallback.call("{\"query\":\"slack\"}",
            new ToolContext(Objects.requireNonNull(toolCallingChatOptions.getToolContext(), "tool context")));

        verify(visibleToolIndex).search(any());
        verify(toolIndex, never()).search(any());
    }

    @Test
    void testStreamInitBindsRequestEnvironmentForEmbedding() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        AtomicReference<Environment> environmentDuringIndexing = new AtomicReference<>();

        doAnswer(invocation -> {
            environmentDuringIndexing.set(EnvironmentContext.fetchCurrentEnvironment());

            return null;
        }).when(toolIndex)
            .indexTools(anyString(), any());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor();

        ChatClientRequest request = createRequestWithEnvironment(
            Environment.DEVELOPMENT.ordinal(), toolCallback("some_tool"));

        pinnedToolSearchToolCallingAdvisor.doInitializeLoopStream(request, null);

        assertThat(environmentDuringIndexing.get()).isEqualTo(Environment.DEVELOPMENT);

        assertThat(EnvironmentContext.fetchCurrentEnvironment()).isNull();
    }

    @Test
    void testStreamInitWithoutRequestEnvironmentLeavesBindingUntouched() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        AtomicReference<Environment> environmentDuringIndexing = new AtomicReference<>();

        doAnswer(invocation -> {
            environmentDuringIndexing.set(EnvironmentContext.fetchCurrentEnvironment());

            return null;
        }).when(toolIndex)
            .indexTools(anyString(), any());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor();

        ChatClientRequest request = createRequest(toolCallback("some_tool"));

        pinnedToolSearchToolCallingAdvisor.doInitializeLoopStream(request, null);

        assertThat(environmentDuringIndexing.get()).isNull();
        assertThat(EnvironmentContext.fetchCurrentEnvironment()).isNull();
    }

    @Test
    void testCatalogSupplierIsNotResolvedUntilFirstLoopInitialization() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        AtomicInteger catalogResolutions = new AtomicInteger();

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = new PinnedToolSearchToolCallingAdvisor(
            toolCallingManager, toolIndex, 5, ChatMemory.CONVERSATION_ID,
            () -> {
                catalogResolutions.incrementAndGet();

                return Map.of("searchProjects", toolCallback("searchProjects"));
            },
            List::of, environment -> true, invocationContext -> Set.of());

        assertThat(catalogResolutions).hasValue(0);

        pinnedToolSearchToolCallingAdvisor.doInitializeLoop(createRequest(toolCallback("askUserQuestion")), null);

        assertThat(catalogResolutions).hasValue(1);
    }

    @Test
    void testSeedingCatalogDoesNotForceLazyToolSchemas() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        ClusterElementDefinitionService clusterElementDefinitionService =
            mock(ClusterElementDefinitionService.class);

        ClusterElementToolCallback lazyCallback = new ClusterElementToolCallback(
            "slack_sendMessage", "Send a Slack message", "slack", 1, "sendMessage", clusterElementDefinitionService,
            mock(ClusterElementDefinitionFacade.class), mock(ConnectionDefinitionService.class),
            mock(AgentConnectionLister.class), List.of());

        AiHubApprovalGate aiHubApprovalGate = new AiHubApprovalGate(
            mock(AiHubToolApprovalPolicy.class), mock(AiHubToolApprovalService.class), mock(AiHubChatService.class));

        ToolCallback wrappedCallback = AiHubToolCallbackWrappers.wrap(
            lazyCallback, mock(SecurityContextRehydrator.class), aiHubApprovalGate);

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = new PinnedToolSearchToolCallingAdvisor(
            toolCallingManager, toolIndex, 5, ChatMemory.CONVERSATION_ID,
            () -> Map.of("slack_sendMessage", wrappedCallback), List::of,
            environment -> true, invocationContext -> Set.of());

        UnaryOperator<ToolCallback> toolCallbackDecorator =
            toolCallback -> new AgUiFunctionToolCallback(toolCallback, mock(AgUiToolCallListener.class));
        ChatClientRequest request = ChatClientRequest.builder()
            .prompt(
                new Prompt(
                    List.of(new SystemMessage("base system"), new UserMessage("hi")),
                    ToolCallingChatOptions.builder()
                        .toolCallbacks(toolCallback("askUserQuestion"))
                        .build()))
            .context(ChatMemory.CONVERSATION_ID, "conv-1")
            .context(SpringAIAgent.TOOL_CALLBACK_DECORATOR_KEY, toolCallbackDecorator)
            .build();

        pinnedToolSearchToolCallingAdvisor
            .doBeforeCall(pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null), null);

        verifyNoInteractions(clusterElementDefinitionService);
    }

    @Test
    void testCatalogWarmUpRunsOnFirstLoopInitialization() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        AtomicInteger warmUps = new AtomicInteger();

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = new PinnedToolSearchToolCallingAdvisor(
            toolCallingManager, toolIndex, 5, ChatMemory.CONVERSATION_ID, Map::of, List::of,
            environment -> warmUps.incrementAndGet() > 0, invocationContext -> Set.of());

        assertThat(warmUps).hasValue(0);

        pinnedToolSearchToolCallingAdvisor.doInitializeLoop(createRequest(toolCallback("askUserQuestion")), null);

        assertThat(warmUps).hasValue(1);
    }

    @Test
    void testIndexingFailureKeepsTheTurnOnThePinnedToolsOnCallPath() {
        doThrow(new IllegalStateException("No embedding provider is activated")).when(toolIndex)
            .indexTools(anyString(), any());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor();

        ChatClientRequest request = createRequest(toolCallback("buildWorkflow"), toolCallback("listDataTables"));

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertThat(toolNames(afterBeforeCall)).containsExactly("buildWorkflow", "listDataTables");
    }

    @Test
    void testIndexingFailureKeepsTheTurnOnThePinnedToolsOnStreamPath() {
        doThrow(new IllegalStateException("No embedding provider is activated")).when(toolIndex)
            .indexTools(anyString(), any());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor();

        ChatClientRequest request = createRequest(toolCallback("buildWorkflow"), toolCallback("listDataTables"));

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoopStream(request, null);
        ChatClientRequest afterBeforeStream = pinnedToolSearchToolCallingAdvisor.doBeforeStream(afterInitialize, null);

        assertThat(toolNames(afterBeforeStream)).containsExactly("buildWorkflow", "listDataTables");
    }

    @Test
    void testSearchToolIsOfferedWhenIndexingSucceeds() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor();

        ChatClientRequest request = createRequest(toolCallback("buildWorkflow"));

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertThat(toolNames(afterBeforeCall)).contains("toolSearchTool", "buildWorkflow");
    }

    private PinnedToolSearchToolCallingAdvisor createAdvisor() {
        return createAdvisor(List.of());
    }

    @Test
    void testDiscoveredCatalogToolGoesThroughTheRunsToolCallbackDecorator() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        ToolCallback catalogTool = toolCallback("searchProjects");
        ToolCallback decoratedCatalogTool = toolCallback("searchProjects");

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor(List.of(catalogTool));

        ToolResponseMessage searchHit = ToolResponseMessage.builder()
            .responses(List.of(new ToolResponse("call-1", "toolSearchTool", "[\"searchProjects\"]")))
            .build();
        Prompt prompt = new Prompt(
            List.of(new SystemMessage("base system"), new UserMessage("hi"), searchHit),
            ToolCallingChatOptions.builder()
                .toolCallbacks(toolCallback("askUserQuestion"))
                .build());
        UnaryOperator<ToolCallback> toolCallbackDecorator =
            toolCallback -> toolCallback == catalogTool ? decoratedCatalogTool : toolCallback;
        ChatClientRequest request = ChatClientRequest.builder()
            .prompt(prompt)
            .context(ChatMemory.CONVERSATION_ID, "conv-1")
            .context(SpringAIAgent.TOOL_CALLBACK_DECORATOR_KEY, toolCallbackDecorator)
            .build();

        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor
            .doBeforeCall(pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null), null);

        ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) afterBeforeCall.prompt()
            .getOptions();

        assertThat(toolCallingChatOptions.getToolCallbacks())
            .contains(decoratedCatalogTool)
            .doesNotContain(catalogTool);
        assertThat(toolCallingChatOptions.getToolContext())
            .extractingByKey(RunCatalogToolCallingManager.RUN_CATALOG_TOOL_CALLBACKS_KEY)
            .isEqualTo(Map.of("searchProjects", decoratedCatalogTool));
    }

    @Test
    void testRunCatalogToolsStayCallableWhenToolSearchIsUnavailable() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenThrow(new IllegalStateException("no embedding"));

        ToolCallback catalogTool = toolCallback("listComponents");

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createAdvisor(List.of(catalogTool));

        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(
            pinnedToolSearchToolCallingAdvisor.doInitializeLoop(createRequest(toolCallback("askUserQuestion")), null),
            null);

        ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) afterBeforeCall.prompt()
            .getOptions();

        assertThat(toolNames(afterBeforeCall)).containsExactly("askUserQuestion", "listComponents");
        assertThat(toolCallingChatOptions.getToolContext())
            .extractingByKey(RunCatalogToolCallingManager.RUN_CATALOG_TOOL_CALLBACKS_KEY)
            .isEqualTo(Map.of("listComponents", catalogTool));
    }

    @Test
    void testCatalogToolsAreSentDirectlyWhenTheEnvironmentCannotSearchOnCallPath() {
        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createProductionSearchAdvisor();

        ChatClientRequest request = createRequestWithEnvironment(
            Environment.DEVELOPMENT.ordinal(), toolCallback("askUserQuestion"));

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertThat(toolNames(afterBeforeCall)).containsExactly("askUserQuestion", "listDataTables");
        verifyNoInteractions(toolIndex);
    }

    @Test
    void testCatalogToolsAreSentDirectlyWhenTheEnvironmentCannotSearchOnStreamPath() {
        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createProductionSearchAdvisor();

        ChatClientRequest request = createRequestWithEnvironment(
            Environment.DEVELOPMENT.ordinal(), toolCallback("askUserQuestion"));

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoopStream(request, null);
        ChatClientRequest afterBeforeStream = pinnedToolSearchToolCallingAdvisor.doBeforeStream(afterInitialize, null);

        assertThat(toolNames(afterBeforeStream)).containsExactly("askUserQuestion", "listDataTables");
        verifyNoInteractions(toolIndex);
    }

    @Test
    void testCatalogToolsAreNotSentDirectlyWhenTheEnvironmentCanSearch() {
        when(toolCallingManager.resolveToolDefinitions(any())).thenReturn(List.of());

        PinnedToolSearchToolCallingAdvisor pinnedToolSearchToolCallingAdvisor = createProductionSearchAdvisor();

        ChatClientRequest request = createRequestWithEnvironment(
            Environment.PRODUCTION.ordinal(), toolCallback("askUserQuestion"));

        ChatClientRequest afterInitialize = pinnedToolSearchToolCallingAdvisor.doInitializeLoop(request, null);
        ChatClientRequest afterBeforeCall = pinnedToolSearchToolCallingAdvisor.doBeforeCall(afterInitialize, null);

        assertThat(toolNames(afterBeforeCall))
            .contains("toolSearchTool", "askUserQuestion")
            .doesNotContain("listDataTables", "slack_sendMessage");
    }

    private PinnedToolSearchToolCallingAdvisor createProductionSearchAdvisor() {
        Map<String, ToolCallback> catalogToolCallbacks = new LinkedHashMap<>();

        catalogToolCallbacks.put("listDataTables", toolCallback("listDataTables"));
        catalogToolCallbacks.put("slack_sendMessage", toolCallback("slack_sendMessage"));

        return new PinnedToolSearchToolCallingAdvisor(
            toolCallingManager, toolIndex, 5, ChatMemory.CONVERSATION_ID, () -> catalogToolCallbacks,
            () -> List.of("listDataTables"), environment -> environment == Environment.PRODUCTION,
            invocationContext -> Set.of());
    }

    private PinnedToolSearchToolCallingAdvisor createAdvisor(List<ToolCallback> catalogToolCallbacks) {
        return createAdvisor(catalogToolCallbacks, invocationContext -> Set.of());
    }

    private PinnedToolSearchToolCallingAdvisor createAdvisor(
        List<ToolCallback> catalogToolCallbacks,
        Function<@Nullable AgentToolInvocationContext, Set<String>> disabledToolNamesFunction) {

        Map<String, ToolCallback> catalogToolCallbacksByName = catalogToolCallbacks.stream()
            .collect(Collectors.toMap(
                toolCallback -> toolCallback.getToolDefinition()
                    .name(),
                toolCallback -> toolCallback, (first, second) -> first, LinkedHashMap::new));

        return new PinnedToolSearchToolCallingAdvisor(
            toolCallingManager, toolIndex, 5, ChatMemory.CONVERSATION_ID, () -> catalogToolCallbacksByName,
            () -> List.copyOf(catalogToolCallbacksByName.keySet()), environment -> true,
            disabledToolNamesFunction);
    }

    private static ChatClientRequest createRequest(ToolCallback... toolCallbacks) {
        Prompt prompt = new Prompt(
            List.of(new SystemMessage("base system"), new UserMessage("hi")),
            ToolCallingChatOptions.builder()
                .toolCallbacks(toolCallbacks)
                .build());

        return ChatClientRequest.builder()
            .prompt(prompt)
            .context(ChatMemory.CONVERSATION_ID, "conv-1")
            .build();
    }

    private static ChatClientRequest createRequestWithEnvironment(
        int environmentOrdinal, ToolCallback... toolCallbacks) {

        Prompt prompt = new Prompt(
            List.of(new SystemMessage("base system"), new UserMessage("hi")),
            ToolCallingChatOptions.builder()
                .toolCallbacks(toolCallbacks)
                .build());

        return ChatClientRequest.builder()
            .prompt(prompt)
            .context(ChatMemory.CONVERSATION_ID, "conv-1")
            .context(AiHubStateKeys.ENVIRONMENT_ID, (long) environmentOrdinal)
            .build();
    }

    private static List<String> toolNames(ChatClientRequest chatClientRequest) {
        Prompt prompt = chatClientRequest.prompt();

        ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) Objects.requireNonNull(
            prompt.getOptions(), "prompt options");

        List<ToolCallback> toolCallbacks = Objects.requireNonNull(
            toolCallingChatOptions.getToolCallbacks(), "tool callbacks");

        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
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
}
