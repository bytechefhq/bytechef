/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.advisor;

import com.agui.spring.ai.SpringAIAgent;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.ee.ai.hub.toolsearch.CatalogToolIndex;
import com.bytechef.ee.ai.hub.toolsearch.RunCatalogToolCallingManager;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.context.EnvironmentContextThreadLocalAccessor;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.toolsearch.ToolSearchTool;
import org.springframework.ai.tool.toolsearch.eviction.LruEvictionStrategy;
import org.springframework.ai.util.JsonHelper;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.DefaultResourceLoader;
import reactor.core.publisher.Flux;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class PinnedToolSearchToolCallingAdvisor extends ToolSearchToolCallingAdvisor {

    private static final Logger log = LoggerFactory.getLogger(PinnedToolSearchToolCallingAdvisor.class);

    private static final JsonHelper JSON_HELPER = new JsonHelper();

    private static final ParameterizedTypeReference<List<String>> TOOL_NAMES_TYPE =
        new ParameterizedTypeReference<>() {};

    private static final String TOOL_SEARCH_TOOL_NAME = "toolSearchTool";

    private static final String PINNED_TOOL_CALLBACKS_KEY =
        PinnedToolSearchToolCallingAdvisor.class.getName() + ".pinnedToolCallbacks";

    private static final String RUN_CATALOG_TOOL_CALLBACKS_KEY =
        PinnedToolSearchToolCallingAdvisor.class.getName() + ".runCatalogToolCallbacks";

    private static final String RUN_TOOL_SEARCH_CALLBACK_KEY =
        PinnedToolSearchToolCallingAdvisor.class.getName() + ".runToolSearchCallback";

    private static final String TOOL_SEARCH_UNAVAILABLE_KEY =
        PinnedToolSearchToolCallingAdvisor.class.getName() + ".toolSearchUnavailable";

    private static final String BASE_CACHED_TOOL_CALLBACKS_KEY =
        ToolSearchToolCallingAdvisor.class.getName() + ".cachedToolCallbacks";

    private final CatalogToolIndex catalogToolIndex;
    private final int maxResults;
    private final Supplier<Map<String, ToolCallback>> catalogToolCallbacksSupplier;
    private final Function<@Nullable AgentToolInvocationContext, Set<String>> disabledToolNamesFunction;
    private final Supplier<List<String>> directToolNamesSupplier;
    private final Predicate<@Nullable Environment> toolSearchAvailability;
    private final AtomicBoolean toolSearchUnavailableLogged = new AtomicBoolean();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public PinnedToolSearchToolCallingAdvisor(
        ToolCallingManager toolCallingManager, CatalogToolIndex catalogToolIndex, int maxResults,
        String sessionIdKeyName,
        Supplier<Map<String, ToolCallback>> catalogToolCallbacksSupplier,
        Supplier<List<String>> directToolNamesSupplier, Predicate<@Nullable Environment> toolSearchAvailability,
        Function<@Nullable AgentToolInvocationContext, Set<String>> disabledToolNamesFunction) {

        super(
            toolCallingManager, DEFAULT_ORDER, DEFAULT_TOOL_EXECUTION_ELIGIBILITY_CHECKER, catalogToolIndex,
            loadDefaultSystemMessageSuffix(), true, maxResults, false, sessionIdKeyName,
            new LruEvictionStrategy(1000));

        this.catalogToolIndex = catalogToolIndex;
        this.maxResults = maxResults;
        this.catalogToolCallbacksSupplier = catalogToolCallbacksSupplier;
        this.disabledToolNamesFunction = disabledToolNamesFunction;
        this.directToolNamesSupplier = directToolNamesSupplier;
        this.toolSearchAvailability = toolSearchAvailability;
    }

    @Override
    public ChatClientRequest doInitializeLoop(
        ChatClientRequest chatClientRequest,
        CallAdvisorChain callAdvisorChain) {

        captureRunCatalogToolCallbacks(chatClientRequest);

        if (!toolSearchAvailability.test(resolveEnvironment(chatClientRequest))) {
            return markToolSearchUnavailable(chatClientRequest, null);
        }

        ChatClientRequest initialized;

        try {
            initialized = super.doInitializeLoop(chatClientRequest, callAdvisorChain);
        } catch (RuntimeException exception) {
            return markToolSearchUnavailable(chatClientRequest, exception);
        }

        seedCatalogToolCallbacks(initialized);

        return capturePinnedToolCallbacks(initialized);
    }

    @Override
    protected ChatClientRequest doInitializeLoopStream(
        ChatClientRequest chatClientRequest,
        StreamAdvisorChain streamAdvisorChain) {

        captureRunCatalogToolCallbacks(chatClientRequest);

        if (!toolSearchAvailability.test(resolveEnvironment(chatClientRequest))) {
            return markToolSearchUnavailable(chatClientRequest, null);
        }

        ChatClientRequest initialized;

        try {
            initialized = runWithEnvironment(
                chatClientRequest, () -> super.doInitializeLoopStream(chatClientRequest, streamAdvisorChain));
        } catch (RuntimeException exception) {
            return markToolSearchUnavailable(chatClientRequest, exception);
        }

        seedCatalogToolCallbacks(initialized);

        return capturePinnedToolCallbacks(initialized);
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(
        ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {

        Environment environment = resolveEnvironment(chatClientRequest);

        Flux<ChatClientResponse> responseFlux = super.adviseStream(chatClientRequest, streamAdvisorChain);

        if (environment == null) {
            return responseFlux;
        }

        return responseFlux.contextWrite(
            context -> context.put(EnvironmentContextThreadLocalAccessor.KEY, environment));
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        return runWithEnvironment(chatClientRequest, () -> super.adviseCall(chatClientRequest, callAdvisorChain));
    }

    private <T> T runWithEnvironment(ChatClientRequest chatClientRequest, Supplier<T> action) {
        Environment environment = resolveEnvironment(chatClientRequest);

        if (environment == null) {
            return action.get();
        }

        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        EnvironmentContext.set(environment);

        try {
            return action.get();
        } finally {
            if (previousEnvironment == null) {
                EnvironmentContext.clear();
            } else {
                EnvironmentContext.set(previousEnvironment);
            }
        }
    }

    private @Nullable Environment resolveEnvironment(ChatClientRequest chatClientRequest) {
        Long environmentId = NumberUtils.asLong(
            chatClientRequest.context()
                .get(AiHubStateKeys.ENVIRONMENT_ID));

        if (environmentId == null || environmentId < 0 || environmentId >= Environment.values().length) {
            return null;
        }

        return Environment.values()[environmentId.intValue()];
    }

    @Override
    protected ChatClientRequest doBeforeCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        if (isToolSearchUnavailable(chatClientRequest)) {
            return withRunCatalogToolCallbacks(withDirectToolCallbacks(chatClientRequest));
        }

        return withRunCatalogToolCallbacks(
            injectPinnedToolCallbacks(
                withRunToolSearchCallback(
                    withoutFailedSearches(
                        chatClientRequest, request -> super.doBeforeCall(request, callAdvisorChain)))));
    }

    @Override
    protected ChatClientRequest doBeforeStream(
        ChatClientRequest chatClientRequest,
        StreamAdvisorChain streamAdvisorChain) {

        if (isToolSearchUnavailable(chatClientRequest)) {
            return withRunCatalogToolCallbacks(withDirectToolCallbacks(chatClientRequest));
        }

        return withRunCatalogToolCallbacks(
            injectPinnedToolCallbacks(
                withRunToolSearchCallback(
                    withoutFailedSearches(
                        chatClientRequest, request -> super.doBeforeStream(request, streamAdvisorChain)))));
    }

    private static ChatClientRequest withoutFailedSearches(
        ChatClientRequest chatClientRequest, UnaryOperator<ChatClientRequest> toolSelector) {

        Prompt prompt = chatClientRequest.prompt();

        List<Message> messages = prompt.getInstructions();

        List<Message> readableMessages = messages.stream()
            .map(PinnedToolSearchToolCallingAdvisor::withoutFailedSearches)
            .toList();

        if (readableMessages.equals(messages)) {
            return toolSelector.apply(chatClientRequest);
        }

        ChatClientRequest selectedRequest = toolSelector.apply(withMessages(chatClientRequest, readableMessages));

        return withMessages(selectedRequest, messages);
    }

    private static Message withoutFailedSearches(Message message) {
        if (!(message instanceof ToolResponseMessage toolResponseMessage)) {
            return message;
        }

        List<ToolResponse> toolResponses = toolResponseMessage.getResponses();

        List<ToolResponse> readableToolResponses = toolResponses.stream()
            .filter(toolResponse -> !isFailedSearch(toolResponse))
            .toList();

        if (readableToolResponses.size() == toolResponses.size()) {
            return message;
        }

        return ToolResponseMessage.builder()
            .responses(readableToolResponses)
            .build();
    }

    private static boolean isFailedSearch(ToolResponse toolResponse) {
        if (!TOOL_SEARCH_TOOL_NAME.equalsIgnoreCase(toolResponse.name())) {
            return false;
        }

        try {
            return JSON_HELPER.fromJson(toolResponse.responseData(), TOOL_NAMES_TYPE) == null;
        } catch (RuntimeException exception) {
            log.debug("The tool search failed: {}", toolResponse.responseData(), exception);

            return true;
        }
    }

    private static ChatClientRequest withMessages(ChatClientRequest chatClientRequest, List<Message> messages) {
        Prompt prompt = chatClientRequest.prompt();

        return chatClientRequest.mutate()
            .prompt(prompt.mutate()
                .messages(messages)
                .build())
            .build();
    }

    private ChatClientRequest markToolSearchUnavailable(
        ChatClientRequest chatClientRequest, @Nullable RuntimeException exception) {

        String reason = exception == null
            ? "the tool catalog is not indexed or the environment has no key to embed the search query"
            : exception.getMessage();

        if (toolSearchUnavailableLogged.compareAndSet(false, true)) {
            log.warn(
                "AI Hub tool search is unavailable, so the turn gets the catalog tools directly and no component " +
                    "tools: {}",
                reason, exception);
        } else if (log.isDebugEnabled()) {
            log.debug("AI Hub tool search is unavailable: {}", reason);
        }

        chatClientRequest.context()
            .put(TOOL_SEARCH_UNAVAILABLE_KEY, Boolean.TRUE);

        return chatClientRequest;
    }

    private static boolean isToolSearchUnavailable(ChatClientRequest chatClientRequest) {
        return Boolean.TRUE.equals(
            chatClientRequest.context()
                .get(TOOL_SEARCH_UNAVAILABLE_KEY));
    }

    private void captureRunCatalogToolCallbacks(ChatClientRequest chatClientRequest) {
        Map<String, ToolCallback> catalogToolCallbacks = catalogToolCallbacksSupplier.get();

        if (catalogToolCallbacks.isEmpty()) {
            return;
        }

        Set<String> disabledToolNames = disabledToolNamesFunction.apply(invocationContext(chatClientRequest));

        if (!disabledToolNames.isEmpty()) {
            ToolCallback[] toolSearchCallbacks = ToolCallbacks.from(
                new ToolSearchTool(catalogToolIndex.withoutTools(disabledToolNames), maxResults));

            chatClientRequest.context()
                .put(RUN_TOOL_SEARCH_CALLBACK_KEY, toolSearchCallbacks[0]);
        }

        UnaryOperator<ToolCallback> toolCallbackDecorator = toolCallbackDecorator(chatClientRequest);

        Map<String, ToolCallback> runCatalogToolCallbacks = new LinkedHashMap<>();

        for (Map.Entry<String, ToolCallback> entry : catalogToolCallbacks.entrySet()) {
            if (!disabledToolNames.contains(entry.getKey())) {
                runCatalogToolCallbacks.put(entry.getKey(), toolCallbackDecorator.apply(entry.getValue()));
            }
        }

        chatClientRequest.context()
            .put(RUN_CATALOG_TOOL_CALLBACKS_KEY, runCatalogToolCallbacks);
    }

    private static @Nullable AgentToolInvocationContext invocationContext(ChatClientRequest chatClientRequest) {
        Prompt prompt = chatClientRequest.prompt();

        if (!(prompt.getOptions() instanceof ToolCallingChatOptions toolOptions)) {
            return null;
        }

        Map<String, Object> toolContext = toolOptions.getToolContext();

        return toolContext == null
            ? null : AgentToolInvocationContext.fromToolContext(new ToolContext(toolContext));
    }

    private static ChatClientRequest withRunToolSearchCallback(ChatClientRequest chatClientRequest) {
        Object runToolSearchCallback = chatClientRequest.context()
            .get(RUN_TOOL_SEARCH_CALLBACK_KEY);
        Prompt prompt = chatClientRequest.prompt();

        if (!(runToolSearchCallback instanceof ToolCallback toolSearchCallback) ||
            !(prompt.getOptions() instanceof ToolCallingChatOptions toolOptions)) {

            return chatClientRequest;
        }

        List<ToolCallback> currentToolCallbacks = toolOptions.getToolCallbacks();

        if (currentToolCallbacks == null) {
            return chatClientRequest;
        }

        ToolDefinition toolSearchDefinition = toolSearchCallback.getToolDefinition();

        String toolSearchName = toolSearchDefinition.name();

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (ToolCallback toolCallback : currentToolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            toolCallbacks.add(toolSearchName.equals(toolDefinition.name()) ? toolSearchCallback : toolCallback);
        }

        ToolCallingChatOptions toolOptionsCopy = ((ToolCallingChatOptions.Builder<?>) toolOptions.mutate())
            .toolCallbacks(toolCallbacks)
            .build();

        return chatClientRequest.mutate()
            .prompt(prompt.mutate()
                .chatOptions(toolOptionsCopy)
                .build())
            .build();
    }

    @SuppressWarnings("unchecked")
    private static UnaryOperator<ToolCallback> toolCallbackDecorator(ChatClientRequest chatClientRequest) {
        Object toolCallbackDecorator = chatClientRequest.context()
            .get(SpringAIAgent.TOOL_CALLBACK_DECORATOR_KEY);

        if (toolCallbackDecorator instanceof UnaryOperator<?> unaryOperator) {
            return (UnaryOperator<ToolCallback>) unaryOperator;
        }

        return UnaryOperator.identity();
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ToolCallback> runCatalogToolCallbacks(ChatClientRequest chatClientRequest) {
        Object runCatalogToolCallbacks = chatClientRequest.context()
            .get(RUN_CATALOG_TOOL_CALLBACKS_KEY);

        return runCatalogToolCallbacks instanceof Map<?, ?> map ? (Map<String, ToolCallback>) map : null;
    }

    private void seedCatalogToolCallbacks(ChatClientRequest chatClientRequest) {
        Map<String, ToolCallback> runCatalogToolCallbacks = runCatalogToolCallbacks(chatClientRequest);

        if (runCatalogToolCallbacks == null) {
            return;
        }

        Object cached = chatClientRequest.context()
            .get(BASE_CACHED_TOOL_CALLBACKS_KEY);

        if (!(cached instanceof Map<?, ?>)) {
            return;
        }

        @SuppressWarnings("unchecked")
        Map<String, ToolCallback> cachedToolCallbacks = (Map<String, ToolCallback>) cached;

        for (Map.Entry<String, ToolCallback> entry : runCatalogToolCallbacks.entrySet()) {
            cachedToolCallbacks.putIfAbsent(entry.getKey(), entry.getValue());
        }
    }

    private static ChatClientRequest withRunCatalogToolCallbacks(ChatClientRequest chatClientRequest) {
        Map<String, ToolCallback> runCatalogToolCallbacks = runCatalogToolCallbacks(chatClientRequest);

        Prompt prompt = chatClientRequest.prompt();

        if (runCatalogToolCallbacks == null || !(prompt.getOptions() instanceof ToolCallingChatOptions toolOptions)) {
            return chatClientRequest;
        }

        ToolCallingChatOptions toolOptionsCopy = ((ToolCallingChatOptions.Builder<?>) toolOptions.mutate())
            .toolContext(RunCatalogToolCallingManager.RUN_CATALOG_TOOL_CALLBACKS_KEY, runCatalogToolCallbacks)
            .build();

        return chatClientRequest.mutate()
            .prompt(prompt.mutate()
                .chatOptions(toolOptionsCopy)
                .build())
            .build();
    }

    private ChatClientRequest capturePinnedToolCallbacks(ChatClientRequest chatClientRequest) {
        Prompt prompt = chatClientRequest.prompt();

        if (prompt.getOptions() instanceof ToolCallingChatOptions toolOptions) {
            List<ToolCallback> configuredToolCallbacks = toolOptions.getToolCallbacks();

            if (configuredToolCallbacks != null) {
                chatClientRequest.context()
                    .put(PINNED_TOOL_CALLBACKS_KEY, new ArrayList<>(configuredToolCallbacks));
            }
        }

        return chatClientRequest;
    }

    private ChatClientRequest withDirectToolCallbacks(ChatClientRequest chatClientRequest) {
        Map<String, ToolCallback> runCatalogToolCallbacks = runCatalogToolCallbacks(chatClientRequest);

        if (runCatalogToolCallbacks == null) {
            return chatClientRequest;
        }

        List<ToolCallback> directToolCallbacks = new ArrayList<>();

        for (String toolName : directToolNamesSupplier.get()) {
            ToolCallback toolCallback = runCatalogToolCallbacks.get(toolName);

            if (toolCallback != null) {
                directToolCallbacks.add(toolCallback);
            }
        }

        return withToolCallbacks(chatClientRequest, directToolCallbacks);
    }

    private ChatClientRequest injectPinnedToolCallbacks(ChatClientRequest chatClientRequest) {
        Object pinnedObject = chatClientRequest.context()
            .get(PINNED_TOOL_CALLBACKS_KEY);

        if (!(pinnedObject instanceof List<?> pinnedToolCallbacks)) {
            return chatClientRequest;
        }

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (Object pinned : pinnedToolCallbacks) {
            toolCallbacks.add((ToolCallback) pinned);
        }

        return withToolCallbacks(chatClientRequest, toolCallbacks);
    }

    private static ChatClientRequest withToolCallbacks(
        ChatClientRequest chatClientRequest, List<ToolCallback> addedToolCallbacks) {

        Prompt prompt = chatClientRequest.prompt();

        if (addedToolCallbacks.isEmpty() || !(prompt.getOptions() instanceof ToolCallingChatOptions toolOptions)) {
            return chatClientRequest;
        }

        List<ToolCallback> currentToolCallbacks = toolOptions.getToolCallbacks();

        List<ToolCallback> toolCallbacks =
            currentToolCallbacks == null ? new ArrayList<>() : new ArrayList<>(currentToolCallbacks);

        Set<String> presentToolNames = new HashSet<>();

        for (ToolCallback toolCallback : toolCallbacks) {
            presentToolNames.add(toolCallback.getToolDefinition()
                .name());
        }

        boolean changed = false;

        for (ToolCallback toolCallback : addedToolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            if (presentToolNames.add(toolDefinition.name())) {
                toolCallbacks.add(toolCallback);

                changed = true;
            }
        }

        if (!changed) {
            return chatClientRequest;
        }

        ToolCallingChatOptions toolOptionsCopy = ((ToolCallingChatOptions.Builder<?>) toolOptions.mutate())
            .toolCallbacks(toolCallbacks)
            .build();

        return chatClientRequest.mutate()
            .prompt(prompt.mutate()
                .chatOptions(toolOptionsCopy)
                .build())
            .build();
    }

    private static String loadDefaultSystemMessageSuffix() {
        try {
            return new DefaultResourceLoader()
                .getResource("classpath:/DEFAULT_SYSTEM_PROMPT_SUFFIX.md")
                .getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to load tool-search default system prompt suffix", exception);
        }
    }
}
