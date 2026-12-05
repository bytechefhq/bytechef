/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.Role;
import com.agui.core.message.SystemMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.agui.spring.ai.SpringAIAgent;
import com.bytechef.ai.agent.AgentRunErrorCode;
import com.bytechef.ai.agent.tool.AgentTypeRegistry;
import com.bytechef.ai.agent.tool.CurrentAgentContext;
import com.bytechef.ai.tool.advisor.TokenUsageLoggerAdvisor;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.ee.ai.hub.approval.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.approval.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.tool.AiHubToolInvocationContext;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.ee.ai.hub.util.Mode;
import com.bytechef.ee.ai.hub.util.Source;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiHubSpringAIAgent extends SpringAIAgent {

    private static final Logger log = LoggerFactory.getLogger(AiHubSpringAIAgent.class);

    private static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            """;

    private static final String AWAITING_ANSWER_KEY = "awaitingAnswer";
    private static final String AWAITING_APPROVAL_KEY = "awaitingApproval";

    @FunctionalInterface
    public interface OverrideChatClientResolver {

        @Nullable
        ChatClient resolve(State state);
    }

    private final @Nullable OverrideChatClientResolver overrideChatClientResolver;
    private final @Nullable Mode mode;
    private final List<ToolCallback> pinnedToolCallbacks;
    private final @Nullable SecurityContextRehydrator securityContextRehydrator;
    private final List<ToolCallback> toolCallbacks;
    private final @Nullable WebSearchToolCallbackProvider webSearchToolCallbackProvider;

    protected AiHubSpringAIAgent(final Builder builder) throws AGUIException {
        super(builder);

        this.overrideChatClientResolver = builder.overrideChatClientResolver;
        this.mode = builder.mode;
        this.pinnedToolCallbacks = List.copyOf(builder.pendingToolCallbacks);
        this.securityContextRehydrator = builder.securityContextRehydrator;
        this.toolCallbacks = List.copyOf(builder.wrappedToolCallbacks);
        this.webSearchToolCallbackProvider = builder.webSearchToolCallbackProvider;
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<ToolCallback> pinnedToolCallbacks() {
        return pinnedToolCallbacks;
    }

    public List<ToolCallback> toolCallbacks() {
        return toolCallbacks;
    }

    @Override
    protected List<ToolCallback> additionalToolCallbacks(RunAgentInput input) {
        Integer environmentOrdinal = environmentOrdinal(input);

        if (webSearchToolCallbackProvider == null || environmentOrdinal == null) {
            return super.additionalToolCallbacks(input);
        }

        return webSearchToolCallbackProvider.getToolCallbacks(environmentOrdinal)
            .stream()
            .map(toolCallback -> AiHubToolCallbackWrappers.wrap(toolCallback, securityContextRehydrator))
            .toList();
    }

    @Override
    protected void run(RunAgentInput input, AgentSubscriber subscriber) {
        AiHubAgentTenantBinder.runWithTenant(
            getAgentId(), input.state(), () -> runWithEnvironment(input, subscriber));
    }

    private void runWithEnvironment(RunAgentInput input, AgentSubscriber subscriber) {
        Integer environmentOrdinal = environmentOrdinal(input);

        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        if (environmentOrdinal != null) {
            EnvironmentContext.set(environmentOrdinal);
        }

        try {
            CurrentAgentContext.runWith(
                AgentTypeRegistry.fromKey(getAgentId()), null, () -> super.run(input, subscriber));
        } finally {
            if (environmentOrdinal != null) {
                if (previousEnvironment == null) {
                    EnvironmentContext.clear();
                } else {
                    EnvironmentContext.set(previousEnvironment);
                }
            }
        }
    }

    private static @Nullable Integer environmentOrdinal(RunAgentInput input) {
        State state = input.state();

        Long environmentId =
            state == null ? null : NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID));

        if (environmentId == null || environmentId < 0 || environmentId >= Environment.values().length) {
            return null;
        }

        return environmentId.intValue();
    }

    @Override
    protected Map<String, Object> advisorParams(RunAgentInput input) {
        Map<String, Object> advisorParams = new HashMap<>();

        String threadId = input.threadId();

        if (threadId != null && !threadId.isBlank()) {
            advisorParams.put(ChatMemory.CONVERSATION_ID, threadId);
        }

        String userMessageId = lastUserMessageId(input.messages());

        if (userMessageId != null && !userMessageId.isBlank()) {
            advisorParams.put(AiHubSessionMemory.USER_MESSAGE_ID_PARAM, userMessageId);
        }

        Integer environmentOrdinal = environmentOrdinal(input);

        if (environmentOrdinal != null) {
            advisorParams.put(AiHubStateKeys.ENVIRONMENT_ID, environmentOrdinal.longValue());
        }

        return advisorParams;
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        AiHubToolInvocationContext aiHubContext = buildInvocationContext(input);

        Map<String, Object> toolContext = new HashMap<>(aiHubContext.toToolContext());

        State state = input.state();

        String tenantId = state == null ? null : asString(state.get(AiHubStateKeys.VERIFIED_TENANT_ID));

        SelectedLlm selectedLlm = resolveSelectedLlm(state);

        toolContext.putAll(
            AgentToolInvocationContext.builder()
                .workspaceId(aiHubContext.workspaceId())
                .userId(aiHubContext.userId())
                .environmentId(aiHubContext.environmentId())
                .conversationId(aiHubContext.threadId())
                .tenantId(tenantId)
                .llmProvider(selectedLlm == null ? null : selectedLlm.provider())
                .llmModel(selectedLlm == null ? null : selectedLlm.model())
                .build()
                .toToolContext());

        String resolvedMode = resolveMode(state);

        if (resolvedMode != null) {
            toolContext.put(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, resolvedMode);
        }

        return toolContext;
    }

    private @Nullable String resolveMode(@Nullable State state) {
        if (mode != null) {
            return mode.name();
        }

        Object stateMode = state == null ? null : state.get("mode");

        return stateMode instanceof String stringMode ? stringMode : null;
    }

    @Override
    protected ToolCallingManager toolCallingManager() {
        return ToolCallBudget.toolCallingManager();
    }

    @Override
    protected boolean endsTurn(ToolResponseMessage.ToolResponse toolResponse) {
        return isTurnEnding(toolResponse);
    }

    public static boolean isTurnEnding(ToolResponseMessage.ToolResponse toolResponse) {
        String responseData = toolResponse.responseData();

        if (responseData == null
            || (!responseData.contains(AWAITING_ANSWER_KEY) && !responseData.contains(AWAITING_APPROVAL_KEY))) {

            return false;
        }

        try {
            return JsonUtils.read(responseData) instanceof Map<?, ?> response
                && (Boolean.TRUE.equals(response.get(AWAITING_ANSWER_KEY))
                    || Boolean.TRUE.equals(response.get(AWAITING_APPROVAL_KEY)));
        } catch (RuntimeException exception) {
            log.warn(
                "Tool {} returned an awaiting payload that isn't valid JSON; continuing the turn", toolResponse.name(),
                exception);

            return false;
        }
    }

    static @Nullable SelectedLlm resolveSelectedLlm(@Nullable State state) {
        if (state == null) {
            return null;
        }

        String llmProvider = asString(state.get(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY));
        String llmModel = asString(state.get(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY));

        if (llmProvider == null || llmModel == null) {
            return null;
        }

        return new SelectedLlm(llmProvider, llmModel);
    }

    record SelectedLlm(String provider, String model) {
    }

    @Override
    protected boolean splitsTextAtToolCalls() {
        return true;
    }

    @Override
    protected @Nullable String runErrorCode(RunAgentInput input, Throwable throwable) {
        AgentRunErrorCode agentRunErrorCode = AgentRunErrorCode.of(throwable);

        return agentRunErrorCode == null ? null : agentRunErrorCode.name();
    }

    @Override
    protected ChatClient resolveChatClient(RunAgentInput input) {
        if (overrideChatClientResolver == null) {
            return resolveDefaultChatClient(input);
        }

        ChatClient override;

        try {
            override = overrideChatClientResolver.resolve(input.state());
        } catch (RuntimeException exception) {
            log.warn("{}: resolving the chat model failed: {}", getAgentId(), exception.getMessage());

            throw exception;
        }

        if (override != null) {
            return override;
        }

        return resolveDefaultChatClient(input);
    }

    private ChatClient resolveDefaultChatClient(RunAgentInput input) {
        try {
            return super.resolveChatClient(input);
        } catch (AGUIException exception) {
            throw new IllegalStateException(exception.getMessage(), exception);
        }
    }

    AiHubToolInvocationContext buildInvocationContext(RunAgentInput input) {
        State state = input.state();

        Long workspaceId = state == null ? null : NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID));
        Long userId = state == null ? null : NumberUtils.asLong(state.get(AiHubStateKeys.AUTHENTICATED_USER_ID));
        Long rawEnvironmentId = state == null ? null : NumberUtils.asLong(state.get(AiHubStateKeys.ENVIRONMENT_ID));
        long environmentId = rawEnvironmentId != null ? rawEnvironmentId : 0L;
        Short sourceOrdinal = Source.AI_HUB.toAgentSourceOrdinal();
        String lastUserPrompt = lastUserPrompt(input.messages());
        String threadId = state == null ? null : asString(state.get(AiHubStateKeys.VERIFIED_THREAD_ID));
        Long ownerUserId = state == null ? null : NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_OWNER_USER_ID));

        return new AiHubToolInvocationContext(
            workspaceId, userId, sourceOrdinal, lastUserPrompt, environmentId, threadId, ownerUserId);
    }

    private static @Nullable String asString(@Nullable Object value) {
        return value == null ? null : value.toString();
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        Object activeTab = state == null ? null : state.get("activeTab");

        if (activeTab instanceof Map<?, ?> activeTabMap) {
            contexts.add(new Context("Active Tab", formatActiveTab(activeTabMap)));
        }

        Object referencedResources = state == null ? null : state.get("referencedResources");

        if (referencedResources instanceof List<?> resources && !resources.isEmpty()) {
            contexts.add(new Context("Referenced Resources", formatReferencedResources(resources)));
        }

        List<String> contextStrings = contexts.stream()
            .map(Context::toString)
            .toList();

        String resolvedMessage = Objects.nonNull(this.systemMessageProvider)
            ? this.systemMessageProvider.apply(this) : this.systemMessage;

        String message = "%s%n%s%n%nState:%n%s%n%nContext:%n%s%n".formatted(
            resolvedMessage, ADDITIONAL_RULES, state, String.join("\n", contextStrings));

        SystemMessage systemMessage = new SystemMessage();

        systemMessage.setId(String.valueOf(UUID.randomUUID()));
        systemMessage.setContent(message);

        return systemMessage;
    }

    private static String formatActiveTab(Map<?, ?> activeTabMap) {
        return "kind=" + activeTabMap.get("kind") + ", id=" + activeTabMap.get("id") + ", name="
            + activeTabMap.get("name");
    }

    private static String formatReferencedResources(List<?> resources) {
        StringBuilder stringBuilder = new StringBuilder();

        for (Object resource : resources) {
            if (resource instanceof Map<?, ?> resourceMap) {
                stringBuilder.append("- kind=")
                    .append(resourceMap.get("kind"))
                    .append(", id=")
                    .append(resourceMap.get("id"))
                    .append(", name=")
                    .append(resourceMap.get("name"))
                    .append("\n");
            }
        }

        return stringBuilder.toString();
    }

    private static @Nullable String lastUserPrompt(@Nullable List<BaseMessage> messages) {
        UserMessage userMessage = lastUserMessage(messages);

        return userMessage == null ? null : userMessage.getContent();
    }

    private static @Nullable String lastUserMessageId(@Nullable List<BaseMessage> messages) {
        UserMessage userMessage = lastUserMessage(messages);

        return userMessage == null ? null : userMessage.getId();
    }

    private static @Nullable UserMessage lastUserMessage(@Nullable List<BaseMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return null;
        }

        for (int index = messages.size() - 1; index >= 0; index--) {
            BaseMessage message = messages.get(index);

            if (message instanceof UserMessage userMessage && Role.user.equals(userMessage.getRole())) {
                return userMessage;
            }
        }

        return null;
    }

    public static class Builder extends SpringAIAgent.Builder {

        private static final String TOOL_OBJECTS_UNSUPPORTED_MESSAGE =
            "AI Hub tools must be ToolCallbacks so they pass the approval gate; use toolCallbacks(...)";

        private String agentId = "ai_hub";
        private @Nullable OverrideChatClientResolver overrideChatClientResolver;
        private @Nullable SecurityContextRehydrator securityContextRehydrator;
        private @Nullable AiHubApprovalGate approvalGate;
        private @Nullable Mode mode;
        private @Nullable WebSearchToolCallbackProvider webSearchToolCallbackProvider;
        private final List<ToolCallback> pendingToolCallbacks = new ArrayList<>();
        private final List<ToolCallback> wrappedToolCallbacks = new ArrayList<>();

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder securityContextRehydrator(@Nullable SecurityContextRehydrator securityContextRehydrator) {
            this.securityContextRehydrator = securityContextRehydrator;

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder webSearchToolCallbackProvider(
            @Nullable WebSearchToolCallbackProvider webSearchToolCallbackProvider) {

            this.webSearchToolCallbackProvider = webSearchToolCallbackProvider;

            return this;
        }

        public Builder overrideChatClientResolver(@Nullable OverrideChatClientResolver overrideChatClientResolver) {
            this.overrideChatClientResolver = overrideChatClientResolver;

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder approvalGate(@Nullable AiHubApprovalGate approvalGate) {
            this.approvalGate = approvalGate;

            return this;
        }

        public Builder mode(@Nullable Mode mode) {
            this.mode = mode;

            return this;
        }

        @Override
        public Builder chatModel(ChatModel chatModel) {
            super.chatModel(chatModel);

            return this;
        }

        @Override
        public Builder advisors(List<Advisor> advisors) {
            super.advisors(advisors);

            return this;
        }

        @Override
        public Builder advisor(Advisor advisor) {
            super.advisor(advisor);

            return this;
        }

        @Override
        public Builder tools(List<Object> tools) {
            throw new UnsupportedOperationException(TOOL_OBJECTS_UNSUPPORTED_MESSAGE);
        }

        @Override
        public Builder tool(Object tool) {
            throw new UnsupportedOperationException(TOOL_OBJECTS_UNSUPPORTED_MESSAGE);
        }

        @Override
        public Builder agentId(String agentId) {
            super.agentId(agentId);

            this.agentId = agentId;

            return this;
        }

        @Override
        public Builder state(State state) {
            super.state(state);

            return this;
        }

        @Override
        public Builder toolCallbacks(List<ToolCallback> toolCallbacks) {
            pendingToolCallbacks.addAll(toolCallbacks);

            return this;
        }

        @Override
        public Builder toolCallback(ToolCallback toolCallback) {
            pendingToolCallbacks.add(toolCallback);

            return this;
        }

        @Override
        public Builder systemMessage(String systemMessage) {
            super.systemMessage(systemMessage);

            return this;
        }

        @Override
        public Builder systemMessageProvider(Function<LocalAgent, String> systemMessageProvider) {
            super.systemMessageProvider(systemMessageProvider);

            return this;
        }

        @Override
        public Builder chatMemory(ChatMemory chatMemory) {
            super.chatMemory(chatMemory);

            return this;
        }

        @Override
        public Builder messages(List<BaseMessage> messages) {
            super.messages(messages);

            return this;
        }

        @Override
        public AiHubSpringAIAgent build() throws AGUIException {
            super.advisor(new EmptyToolFollowUpAdvisor());
            super.advisor(new NonEmptyMessagesAdvisor());
            super.advisor(new SimpleLoggerAdvisor(Integer.MAX_VALUE));
            super.advisor(new TokenUsageLoggerAdvisor(agentId));

            wrappedToolCallbacks.clear();

            for (ToolCallback toolCallback : pendingToolCallbacks) {
                wrappedToolCallbacks.add(
                    AiHubToolCallbackWrappers.wrap(toolCallback, securityContextRehydrator, approvalGate));
            }

            super.toolCallbacks(wrappedToolCallbacks);

            return new AiHubSpringAIAgent(this);
        }
    }
}
