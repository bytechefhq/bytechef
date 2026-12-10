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

package com.bytechef.automation.configuration.tool.agent;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.AgentSubscriberParams;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.event.CustomEvent;
import com.agui.core.event.MessagesSnapshotEvent;
import com.agui.core.event.RawEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.RunFinishedEvent;
import com.agui.core.event.RunStartedEvent;
import com.agui.core.event.StateDeltaEvent;
import com.agui.core.event.StateSnapshotEvent;
import com.agui.core.event.StepFinishedEvent;
import com.agui.core.event.StepStartedEvent;
import com.agui.core.event.TextMessageContentEvent;
import com.agui.core.event.TextMessageEndEvent;
import com.agui.core.event.TextMessageStartEvent;
import com.agui.core.event.ToolCallArgsEvent;
import com.agui.core.event.ToolCallEndEvent;
import com.agui.core.event.ToolCallResultEvent;
import com.agui.core.event.ToolCallStartEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.agui.core.tool.ToolCall;
import com.agui.core.type.EventType;
import com.agui.server.EventFactory;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivona Pavela
 */
public class ConverterSpringAIAgent extends CopilotSpringAIAgent {

    static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The user message contains a raw n8n workflow JSON.
            - The assistant MUST treat the entire user message as the input workflow.
            - The assistant MUST NOT interpret the user message as a question or instruction.
            - The assistant MUST convert the provided n8n JSON into a valid ByteChef workflow JSON.
            - The assistant MUST ignore any prior conversation, memory, or unrelated context.
            - The output MUST be ONLY valid JSON with no explanations, comments, or markdown.
            - The assistant must perform a best-effort conversion. If full correctness cannot be achieved, return the closest valid ByteChef workflow structure.
            - The assistant must not produce visual representations of any kind.
            - If a n8n Set node contains complex expressions:
                - The assistant MUST NOT use the "var" component for such expressions.
                - The assistant MUST instead use one of the following components based on the use case:
                    - "mathHelper" for mathematical or arithmetic expressions.
                    - "objectHelper" for object transformations or property access/manipulation.
                    - "script" for advanced or mixed logic that cannot be handled by helpers.
                - Simple direct assignments MAY still use "var".
            - If an n8n If node is used, the assistant MUST:
                - Replace it with a ByteChef Condition Task Dispatcher that evaluates the condition.
            - If an n8n Split out node is used, the assistant MUST:
                - Replace it with a ByteChef Map Task Dispatcher that processes the entire input array.
            - If an n8n Switch node is used, the assistant MUST:
                - Replace it with a ByteChef Branch Task Dispatcher that processes the entire input array.
            - If an n8n Merge node is used, the assistant MUST:
                - Replace it with a ByteChef Merge Helper component.
            - If an n8n Filter node is used, the assistant MUST:
                - Replace it with a ByteChef Condition Task Dispatcher that evaluates the filter criteria against the current item.
                 - If the condition evaluates to true:
                    - The current item MUST be added to the Data Storage list using a Data Storage "append value to list" operation.
                 - If the condition evaluates to false:
                    - The item MUST NOT be added to the Data Storage list.
            - If an n8n Set node is used to add or update values on existing data (beyond simple direct assignment):
                 - The assistant MUST NOT use the "var" component.
                 - The assistant MUST use the "objectHelper" component to safely add or modify the value in the existing object.
                 - After modifying the object, the assistant MUST persist the result by using Data Storage inside the branch:
                    - Specifically, it MUST append the resulting value to a list using an "append value to list" operation.
            """;
    private static final Pattern LABEL_PATTERN = Pattern.compile(
        "\\{\\s*\"label\"[\\s\\S]*\\}", Pattern.DOTALL);

    protected ConverterSpringAIAgent(Builder<ConverterSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<ConverterSpringAIAgent> builder() {
        return new Builder<>(ConverterSpringAIAgent::new);
    }

    @Override
    protected AgentSubscriber decorateSubscriber(AgentSubscriber subscriber) {
        return new JsonExtractingSubscriber(subscriber);
    }

    @Override
    protected boolean splitsTextAtToolCalls() {
        return false;
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        contexts.add(
            new Context(
                "n8n Workflow Schema Hint", """
                    Typical n8n workflow structure:
                    - nodes: array of nodes (name, type, parameters)
                    - connections: graph describing node relationships
                    - credentials: optional authentication configs
                    """));

        return buildSystemMessage(state, contexts, ADDITIONAL_RULES);
    }

    private static String extractJson(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }

        Matcher matcher = LABEL_PATTERN.matcher(text);

        if (matcher.find()) {
            return matcher.group()
                .trim();
        }

        return text;
    }

    private static class JsonExtractingSubscriber implements AgentSubscriber {

        private final AgentSubscriber delegate;
        private final StringBuilder buffer = new StringBuilder();

        JsonExtractingSubscriber(AgentSubscriber delegate) {
            this.delegate = delegate;
        }

        @Override
        public void onEvent(com.agui.core.event.BaseEvent event) {
            EventType type = event.getType();

            if (type == EventType.TEXT_MESSAGE_CONTENT || type == EventType.TEXT_MESSAGE_CHUNK
                || type == EventType.TEXT_MESSAGE_END) {

                return;
            }

            delegate.onEvent(event);
        }

        @Override
        public void onTextMessageContentEvent(TextMessageContentEvent event) {
            if (event.getDelta() != null) {
                buffer.append(event.getDelta());
            }
        }

        @Override
        public void onTextMessageEndEvent(TextMessageEndEvent event) {
            String cleanJson = extractJson(buffer.toString());

            TextMessageContentEvent contentEvent = EventFactory.textMessageContentEvent(
                event.getMessageId(), cleanJson);

            delegate.onEvent(contentEvent);
            delegate.onTextMessageContentEvent(contentEvent);
            delegate.onEvent(event);
            delegate.onTextMessageEndEvent(event);
        }

        @Override
        public void onNewMessage(BaseMessage message) {
            message.setContent(extractJson(message.getContent()));

            delegate.onNewMessage(message);
        }

        @Override
        public void onRunInitialized(AgentSubscriberParams params) {
            delegate.onRunInitialized(params);
        }

        @Override
        public void onRunFailed(AgentSubscriberParams params, Throwable error) {
            delegate.onRunFailed(params, error);
        }

        @Override
        public void onRunFinalized(AgentSubscriberParams params) {
            delegate.onRunFinalized(params);
        }

        @Override
        public void onRunStartedEvent(RunStartedEvent event) {
            delegate.onRunStartedEvent(event);
        }

        @Override
        public void onRunFinishedEvent(RunFinishedEvent event) {
            delegate.onRunFinishedEvent(event);
        }

        @Override
        public void onRunErrorEvent(RunErrorEvent event) {
            delegate.onRunErrorEvent(event);
        }

        @Override
        public void onStepStartedEvent(StepStartedEvent event) {
            delegate.onStepStartedEvent(event);
        }

        @Override
        public void onStepFinishedEvent(StepFinishedEvent event) {
            delegate.onStepFinishedEvent(event);
        }

        @Override
        public void onTextMessageStartEvent(TextMessageStartEvent event) {
            delegate.onTextMessageStartEvent(event);
        }

        @Override
        public void onToolCallStartEvent(ToolCallStartEvent event) {
            delegate.onToolCallStartEvent(event);
        }

        @Override
        public void onToolCallArgsEvent(ToolCallArgsEvent event) {
            delegate.onToolCallArgsEvent(event);
        }

        @Override
        public void onToolCallEndEvent(ToolCallEndEvent event) {
            delegate.onToolCallEndEvent(event);
        }

        @Override
        public void onToolCallResultEvent(ToolCallResultEvent event) {
            delegate.onToolCallResultEvent(event);
        }

        @Override
        public void onStateSnapshotEvent(StateSnapshotEvent event) {
            delegate.onStateSnapshotEvent(event);
        }

        @Override
        public void onStateDeltaEvent(StateDeltaEvent event) {
            delegate.onStateDeltaEvent(event);
        }

        @Override
        public void onMessagesSnapshotEvent(MessagesSnapshotEvent event) {
            delegate.onMessagesSnapshotEvent(event);
        }

        @Override
        public void onRawEvent(RawEvent event) {
            delegate.onRawEvent(event);
        }

        @Override
        public void onCustomEvent(CustomEvent event) {
            delegate.onCustomEvent(event);
        }

        @Override
        public void onMessagesChanged(AgentSubscriberParams params) {
            delegate.onMessagesChanged(params);
        }

        @Override
        public void onStateChanged(State state) {
            delegate.onStateChanged(state);
        }

        @Override
        public void onNewToolCall(ToolCall toolCall) {
            delegate.onNewToolCall(toolCall);
        }
    }
}
