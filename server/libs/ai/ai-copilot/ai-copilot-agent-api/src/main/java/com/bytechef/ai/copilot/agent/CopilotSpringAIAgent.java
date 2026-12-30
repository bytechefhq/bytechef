/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.ai.copilot.agent;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.AgentSubscriberParams;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.AssistantMessage;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.SystemMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.EventFactory;
import com.agui.server.LocalAgent;
import com.agui.spring.ai.AgUiToolCallListener;
import com.agui.spring.ai.SpringAIAgent;
import com.bytechef.ai.agent.AgentRunErrorCode;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.util.UserMessageGuardrails;
import com.bytechef.ai.tool.ReportProblemToolCallbacks;
import com.bytechef.ai.tool.WebSearchToolCallbacks;
import com.bytechef.ai.tool.advisor.UnknownToolRecoveringToolCallingManager;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.ai.guardrails.RunGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.tenant.TenantContext;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author Ivica Cardic
 */
public abstract class CopilotSpringAIAgent extends SpringAIAgent {

    private static final String AWAITING_ANSWER_KEY = "awaitingAnswer";

    private static final Logger log = LoggerFactory.getLogger(CopilotSpringAIAgent.class);

    private final @Nullable OverrideChatClientResolver overrideChatClientResolver;
    private @Nullable ReportProblemToolCallbacks reportProblemToolCallbacks;
    private @Nullable WebSearchToolCallbacks webSearchToolCallbackProvider;
    private List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of();

    protected CopilotSpringAIAgent(
        SpringAIAgent.Builder builder, @Nullable OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        super(builder);

        this.overrideChatClientResolver = overrideChatClientResolver;
    }

    protected CopilotSpringAIAgent(Builder<?> builder) throws AGUIException {
        this(builder, builder.overrideChatClientResolver);
    }

    @Override
    protected final void run(RunAgentInput input, AgentSubscriber subscriber) {
        AgentSubscriber decoratedSubscriber = decorateSubscriber(subscriber);

        String tenantId = getTenantId(input);

        if (tenantId == null) {
            log.error(
                "{}: run state carries no '{}'; refusing to run the agent on the ambient tenant",
                getClass().getSimpleName(), CopilotConstants.STATE_TENANT_ID);

            emitEvent(
                EventFactory.runErrorEvent("The Copilot run carries no tenant, so it cannot run."),
                decoratedSubscriber);

            return;
        }

        runWithTenant(
            tenantId,
            () -> runWithEnvironment(
                input,
                () -> AiUsageContextHolder.runWith(
                    createAiUsageContext(input), () -> runChecked(input, decoratedSubscriber))));
    }

    @Autowired(required = false)
    public void setReportProblemToolCallbacks(@Nullable ReportProblemToolCallbacks reportProblemToolCallbacks) {
        this.reportProblemToolCallbacks = reportProblemToolCallbacks;
    }

    public void setWebSearchToolCallbackProvider(
        @Nullable WebSearchToolCallbacks webSearchToolCallbackProvider) {

        this.webSearchToolCallbackProvider = webSearchToolCallbackProvider;
    }

    public void setWorkspaceGuardrailsProviders(List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {
        this.workspaceGuardrailsProviders = List.copyOf(workspaceGuardrailsProviders);
    }

    protected static String labeledSection(String label, @Nullable Object value) {
        return "%n%s:%n%s".formatted(label, value);
    }

    protected static SystemMessage toSystemMessage(String content) {
        SystemMessage systemMessage = new SystemMessage();

        systemMessage.setId(String.valueOf(UUID.randomUUID()));
        systemMessage.setContent(content);

        return systemMessage;
    }

    protected SystemMessage buildSystemMessage(State state, List<Context> contexts, String... sections) {
        return toSystemMessage(systemMessageContent(state, contexts, sections));
    }

    protected String systemMessageContent(State state, List<Context> contexts, String... sections) {
        String resolvedMessage = Objects.nonNull(this.systemMessageProvider)
            ? this.systemMessageProvider.apply(this) : this.systemMessage;

        StringBuilder content = new StringBuilder(String.valueOf(resolvedMessage));

        for (String section : sections) {
            content.append("%n%s".formatted(section));
        }

        List<String> contextStrings = contexts.stream()
            .map(Context::toString)
            .toList();

        content.append("%n%nState:%n%s%n%nContext:%n%s%n".formatted(state, String.join("\n", contextStrings)));

        return content.toString();
    }

    @Override
    protected List<ToolCallback> additionalToolCallbacks(RunAgentInput input) {
        List<ToolCallback> toolCallbacks = new ArrayList<>(super.additionalToolCallbacks(input));

        if (reportProblemToolCallbacks != null && hasTools()) {
            if (isPlatformUserRun(input)) {
                toolCallbacks.addAll(reportProblemToolCallbacks.getToolCallbacks());
            } else {
                log.debug("{}: the run has no platform user, so reportProblem is not offered", getClass());
            }
        }

        Integer environmentId = webSearchToolCallbackProvider == null ? null : getEnvironmentId(input);

        if (environmentId != null) {
            toolCallbacks.addAll(webSearchToolCallbackProvider.getToolCallbacks(environmentId));
        }

        return toolCallbacks;
    }

    protected AgentSubscriber decorateSubscriber(AgentSubscriber subscriber) {
        return subscriber;
    }

    public void runWithTenant(String tenantId, Runnable action) {
        String previousTenantId = TenantContext.getCurrentTenantId();

        TenantContext.setCurrentTenantId(tenantId);

        try {
            action.run();
        } finally {
            TenantContext.setCurrentTenantId(previousTenantId);
        }
    }

    public void runWithEnvironment(RunAgentInput input, Runnable action) {
        Integer environmentId = getEnvironmentId(input);

        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        if (environmentId != null) {
            EnvironmentContext.set(environmentId);
        }

        try {
            action.run();
        } finally {
            if (environmentId != null) {
                if (previousEnvironment == null) {
                    EnvironmentContext.clear();
                } else {
                    EnvironmentContext.set(previousEnvironment);
                }
            }
        }
    }

    @Override
    protected ChatClient resolveChatClient(RunAgentInput input) throws AGUIException {
        if (overrideChatClientResolver == null) {
            return super.resolveChatClient(input);
        }

        ChatClient override;

        try {
            override = overrideChatClientResolver.resolve(input.state());
        } catch (ChatModelUnavailableException exception) {
            throw new AGUIException(exception.getMessage(), exception);
        } catch (RuntimeException exception) {
            throw new AGUIException(
                "Could not resolve the AI model for this Copilot run: " + ToolErrors.toUserFacingDetail(exception),
                exception);
        }

        if (override != null) {
            return override;
        }

        return super.resolveChatClient(input);
    }

    @Override
    protected String conversationId(RunAgentInput input) {
        State state = input.state();

        String conversationScope = state == null
            ? null : StringUtils.asString(state.get(CopilotConstants.STATE_CONVERSATION_SCOPE));

        if (conversationScope == null || conversationScope.isBlank()) {
            return super.conversationId(input);
        }

        String scopedConversationId = conversationScope + ":" + input.threadId();

        UUID uuid = UUID.nameUUIDFromBytes(scopedConversationId.getBytes(StandardCharsets.UTF_8));

        return uuid.toString();
    }

    @Override
    protected boolean endsTurn(ToolResponseMessage.ToolResponse toolResponse) {
        String responseData = toolResponse.responseData();

        if (responseData == null || !responseData.contains(AWAITING_ANSWER_KEY)) {
            return false;
        }

        try {
            return JsonUtils.read(responseData) instanceof Map<?, ?> response
                && Boolean.TRUE.equals(response.get(AWAITING_ANSWER_KEY));
        } catch (RuntimeException exception) {
            log.warn(
                "Tool {} returned an {} payload that isn't valid JSON; continuing the turn", toolResponse.name(),
                AWAITING_ANSWER_KEY, exception);

            return false;
        }
    }

    @Override
    protected ToolCallingManager toolCallingManager() {
        return new UnknownToolRecoveringToolCallingManager(super.toolCallingManager());
    }

    @Override
    protected ToolCallback reportToolCalls(ToolCallback toolCallback, AgUiToolCallListener listener) {
        return RunGuardrails.toServerToolCallback(
            toolCallback, restoringToolCallback -> super.reportToolCalls(restoringToolCallback, listener));
    }

    @Override
    protected boolean splitsTextAtToolCalls() {
        return true;
    }

    @Override
    protected void prepareChatMemory(RunAgentInput input, ChatMemory chatMemory, String conversationId) {
        List<BaseMessage> inputMessages = input.messages();

        int lastUserMessageIndex = -1;

        for (int index = 0; index < inputMessages.size(); index++) {
            if (inputMessages.get(index) instanceof UserMessage) {
                lastUserMessageIndex = index;
            }
        }

        if (lastUserMessageIndex < 0) {
            return;
        }

        List<Message> previousMessages = new ArrayList<>();

        for (BaseMessage inputMessage : inputMessages.subList(0, lastUserMessageIndex)) {
            String content = inputMessage.getContent();

            if (inputMessage instanceof UserMessage) {
                previousMessages
                    .add(new org.springframework.ai.chat.messages.UserMessage(content == null ? "" : content));
            } else if (inputMessage instanceof AssistantMessage && content != null && !content.isBlank()) {
                previousMessages.add(new org.springframework.ai.chat.messages.AssistantMessage(content));
            }
        }

        ChatMemoryRewinder.rewind(chatMemory, conversationId, previousMessages);
    }

    @Override
    protected String toolErrorMessage(RunAgentInput input, Throwable throwable) {
        if (!isScopedRun(input)) {
            return super.toolErrorMessage(input, throwable);
        }

        String description = CopilotRunFailures.describe(throwable);

        return (description == null ? "The tool call failed." : description) + " Reference: " + input.runId();
    }

    @Override
    protected String runErrorMessage(RunAgentInput input, Throwable throwable) {
        GuardrailsException guardrailsException = GuardrailsException.findCause(throwable);

        if (guardrailsException != null) {
            return guardrailsException.getMessage();
        }

        if (isScopedRun(input)) {
            String description = CopilotRunFailures.describe(throwable);

            if (description != null) {
                return description + " Reference: " + input.runId();
            }

            return "The copilot run failed. Reference: " + input.runId();
        }

        String message = mostSpecificMessage(throwable);

        return message == null ? "The copilot run failed. Reference: " + input.runId() : message;
    }

    @Override
    protected @Nullable String runErrorCode(RunAgentInput input, Throwable throwable) {
        AgentRunErrorCode agentRunErrorCode = AgentRunErrorCode.of(throwable);

        return agentRunErrorCode == null ? null : agentRunErrorCode.name();
    }

    private void runChecked(RunAgentInput input, AgentSubscriber subscriber) {
        RunAgentInput checkedInput;

        try {
            checkedInput = UserMessageGuardrails.check(input, workspaceGuardrailsProviders);
        } catch (GuardrailsException exception) {
            log.warn("{}: the workspace guardrails stopped run {}", getAgentId(), input.runId());

            RunErrorEvent runErrorEvent = EventFactory.runErrorEvent(runErrorMessage(input, exception));

            try {
                emitEvent(EventFactory.runStartedEvent(input.threadId(), input.runId()), subscriber);
                emitEvent(runErrorEvent, subscriber);
            } finally {
                subscriber.onRunFinalized(new AgentSubscriberParams(input.messages(), input.state(), this, input));
            }

            return;
        }

        super.run(checkedInput, subscriber);
    }

    private AiUsageContext createAiUsageContext(RunAgentInput input) {
        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.COPILOT);

        builder.agentId(getAgentId())
            .conversationId(input.threadId());

        State state = input.state();

        if (state != null) {
            builder.userId(NumberUtils.asLong(state.get(CopilotConstants.STATE_AUTHENTICATED_USER_ID)))
                .workflowId(StringUtils.asString(state.get("workflowId")))
                .workspaceId(NumberUtils.asLong(state.get(CopilotConstants.STATE_WORKSPACE_ID)));

            if (Boolean.TRUE.equals(state.get(CopilotConstants.STATE_EMBEDDED))) {
                builder.guardrailsRun(GuardrailsRun.ofInstallation());
            }
        }

        return builder.build();
    }

    private static boolean isPlatformUserRun(RunAgentInput input) {
        State state = input.state();

        return state != null && state.get(CopilotConstants.STATE_AUTHENTICATED_USER_ID) != null;
    }

    private static boolean isScopedRun(RunAgentInput input) {
        State state = input.state();

        return state != null && state.get(CopilotConstants.STATE_SCOPED_PROJECT_ID) != null;
    }

    private @Nullable Integer getEnvironmentId(RunAgentInput input) {
        State state = input.state();

        if (state == null) {
            return null;
        }

        Object environmentIdValue = state.get(AgentStateConstants.STATE_ENVIRONMENT_ID);

        if (environmentIdValue == null) {
            return null;
        }

        Long environmentId = NumberUtils.asLong(environmentIdValue);

        if (environmentId == null || environmentId < 0 || environmentId >= Environment.values().length) {
            log.warn(
                "{}: run state carries an invalid '{}' value '{}'; leaving the environment context unbound",
                getClass().getSimpleName(), AgentStateConstants.STATE_ENVIRONMENT_ID, environmentIdValue);

            return null;
        }

        return environmentId.intValue();
    }

    private static @Nullable String getTenantId(RunAgentInput input) {
        State state = input.state();

        if (state == null) {
            return null;
        }

        String tenantId = StringUtils.asString(state.get(CopilotConstants.STATE_TENANT_ID));

        if (tenantId == null || tenantId.isBlank()) {
            return null;
        }

        return tenantId;
    }

    @FunctionalInterface
    public interface AgentFactory<A extends CopilotSpringAIAgent> {

        A create(Builder<A> builder) throws AGUIException;
    }

    public static class Builder<A extends CopilotSpringAIAgent> extends SpringAIAgent.Builder {

        private final AgentFactory<A> agentFactory;
        private @Nullable OverrideChatClientResolver overrideChatClientResolver;

        public Builder(AgentFactory<A> agentFactory) {
            this.agentFactory = agentFactory;
        }

        public Builder<A> overrideChatClientResolver(@Nullable OverrideChatClientResolver overrideChatClientResolver) {
            this.overrideChatClientResolver = overrideChatClientResolver;

            return this;
        }

        @Override
        public Builder<A> chatModel(ChatModel chatModel) {
            super.chatModel(chatModel);

            return this;
        }

        @Override
        public Builder<A> advisors(List<Advisor> advisors) {
            super.advisors(advisors);

            return this;
        }

        @Override
        public Builder<A> advisor(Advisor advisor) {
            super.advisor(advisor);

            return this;
        }

        @Override
        public Builder<A> tools(List<Object> tools) {
            super.tools(tools);

            return this;
        }

        @Override
        public Builder<A> tool(Object tool) {
            super.tool(tool);

            return this;
        }

        @Override
        public Builder<A> agentId(String agentId) {
            super.agentId(agentId);

            return this;
        }

        @Override
        public Builder<A> state(State state) {
            super.state(state);

            return this;
        }

        @Override
        public Builder<A> toolCallbacks(List<ToolCallback> toolCallbacks) {
            super.toolCallbacks(toolCallbacks);

            return this;
        }

        @Override
        public Builder<A> toolCallback(ToolCallback toolCallback) {
            super.toolCallback(toolCallback);

            return this;
        }

        @Override
        public Builder<A> systemMessage(String systemMessage) {
            super.systemMessage(systemMessage);

            return this;
        }

        @Override
        public Builder<A> systemMessageProvider(Function<LocalAgent, String> systemMessageProvider) {
            super.systemMessageProvider(systemMessageProvider);

            return this;
        }

        @Override
        public Builder<A> chatMemory(ChatMemory chatMemory) {
            super.chatMemory(chatMemory);

            return this;
        }

        @Override
        public Builder<A> messages(List<BaseMessage> messages) {
            super.messages(messages);

            return this;
        }

        @Override
        public A build() throws AGUIException {
            return agentFactory.create(this);
        }
    }
}
