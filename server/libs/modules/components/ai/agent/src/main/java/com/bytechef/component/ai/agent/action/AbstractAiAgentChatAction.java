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

package com.bytechef.component.ai.agent.action;

import static com.bytechef.component.ai.agent.constant.AiAgentConstants.AI_AGENT;
import static com.bytechef.component.ai.agent.constant.AiAgentConstants.MAX_TOOL_CALLS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_FORMAT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_SCHEMA;
import static com.bytechef.component.ai.llm.constant.LLMConstants.SUBAGENT_CONVERSATION_ID;
import static com.bytechef.component.ai.llm.constant.LLMConstants.SYSTEM_PROMPT;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.RESPONSE_PROMPT;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.SIMULATION_MODEL;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.TOOL_SIMULATIONS;
import static com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction.CHAT_MEMORY;
import static com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction.CONVERSATION_SCOPE;
import static com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction.GUARDRAILS;
import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;
import static com.bytechef.platform.component.definition.ai.agent.RagFunction.RAG;
import static com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailCheckFunction.CHECK_FOR_VIOLATIONS;
import static com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailSanitizerFunction.SANITIZE_TEXT;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.ai.agent.action.event.ToolExecutionEvent;
import com.bytechef.component.ai.agent.action.event.listener.ToolExecutionListener;
import com.bytechef.component.ai.agent.tool.AgentToolCallingManagerFactory;
import com.bytechef.component.ai.agent.tool.AgentToolSuspension;
import com.bytechef.component.ai.agent.tool.AgentToolSuspensionStorage;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.ai.agent.tool.DeferredToolCallReplay;
import com.bytechef.component.ai.agent.tool.NestedAgentSuspension;
import com.bytechef.component.ai.agent.tool.PendingToolCall;
import com.bytechef.component.ai.agent.tool.ResumedTurn;
import com.bytechef.component.ai.agent.tool.SuspendableToolCallingManager;
import com.bytechef.component.ai.agent.tool.WorkflowNodeToolCallback;
import com.bytechef.component.ai.llm.ChatModel.ResponseFormat;
import com.bytechef.component.ai.llm.advisor.CodeFenceStrippingAdvisor;
import com.bytechef.component.ai.llm.advisor.ContextLoggerAdvisor;
import com.bytechef.component.ai.llm.advisor.JsonSchemaValidationAdvisor;
import com.bytechef.component.ai.llm.converter.JsonSchemaStructuredOutputConverter;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.AgentToolPause;
import com.bytechef.component.ai.llm.tool.AttributedToolCallback;
import com.bytechef.component.ai.llm.tool.ClusterElementCallObservingToolCallback;
import com.bytechef.component.ai.llm.tool.ClusterElementConnections;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.ai.llm.tool.DelegatingToolCallback;
import com.bytechef.component.ai.llm.tool.GatedToolCallback;
import com.bytechef.component.ai.llm.tool.ToolCallLoggingToolCallback;
import com.bytechef.component.ai.llm.util.InterruptUtils;
import com.bytechef.component.ai.llm.util.ModelUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.platform.ai.advisor.TextGenerationFirstAdvisor;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.GateDecision;
import com.bytechef.platform.ai.tool.GatedToolSuspension;
import com.bytechef.platform.ai.tool.QuestionSuspension;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.ai.util.ToolCallHolder;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.AgentSubflowMessages;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallTarget;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementFailureAttributingAdvisor;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementFailureAttributingChatModel;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementFailureRecording;
import com.bytechef.platform.component.definition.ai.agent.ConversationHistoryReader;
import com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.RagFunction;
import com.bytechef.platform.component.definition.ai.agent.rag.QueryAugmenterFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.util.ComponentRuleEnforcerUtils;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.template.NoOpTemplateRenderer;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.augment.AugmentedToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
public abstract class AbstractAiAgentChatAction {

    private static final Logger log = LoggerFactory.getLogger(AbstractAiAgentChatAction.class);

    private static final String NESTED_AGENT_APPROVAL_REASON =
        "Nothing was approved, because an agent that another agent calls cannot pause for an approval. Do not " +
            "perform the action that needed approval. Ask the user to run it from the main agent instead.";

    private static final String ANONYMOUS_RULE_APPROVAL_REASON =
        "Not approved: a component rule requires this approval, and it was resolved without an identified reviewer. " +
            "That request is closed. Calling the tool again raises a new one, which an administrator can decide in ByteChef under "
            +
            "Approval Tasks, or a reviewer with the buttons of a Slack, Telegram, Discord or WhatsApp message.";
    private static final String APPROVED = "approved";
    private static final int MAX_CONVERSATION_ID_LENGTH = 255;
    private static final String SELF_RULE_APPROVAL_REASON =
        "Not approved: a component rule requires this approval, and the person who started the run cannot approve " +
            "it. That request is closed. Calling the tool again raises a new one, which someone else must approve.";
    private static final String TOOL_SIMULATION_UNAVAILABLE = "[tool simulation unavailable]";

    static final String NO_HUMAN_RESPONSE_TOOL_RESULT = "{\"status\":\"NO_RESPONSE\",\"message\":\"No response was " +
        "received from the user: the request expired or the response was empty. Treat any requested approval as not " +
        "granted and any questions as unanswered, and do not perform actions that depended on this response.\"}";

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ClusterElementToolCallbacks clusterElementToolCallbacks;
    private final AgentToolCallingManagerFactory agentToolCallingManagerFactory;

    protected AbstractAiAgentChatAction(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        AgentToolCallingManagerFactory agentToolCallingManagerFactory,
        List<ComponentRuleEnforcer> componentRuleEnforcers) {

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.clusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, componentRuleEnforcers);
        this.agentToolCallingManagerFactory = agentToolCallingManagerFactory;
    }

    protected TypingIndicatorRefresher startTypingIndicators(
        Map<String, ComponentConnection> connectionParameters, Parameters extensions, ActionContext context) {

        return TypingIndicatorRefresher.start(
            connectionParameters, extensions, clusterElementDefinitionService, context);
    }

    protected ChatClient.ChatClientRequestSpec getChatClientRequestSpec(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContext context) throws Exception {

        return getChatClientRequestSpec(
            inputParameters, connectionParameters, extensions, toolExecutionListener, context,
            ModelUtils.getMessages(inputParameters, context), false);
    }

    private ChatModel resolveChatModel(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters,
        ClusterElementMap clusterElementMap, ActionContext context) {

        Optional<ClusterElement> modelClusterElementOptional = clusterElementMap.fetchClusterElement(MODEL);

        ClusterElement modelClusterElement = modelClusterElementOptional.orElseThrow(
            () -> new IllegalStateException("The AI agent has no model. Select a model and try again."));

        ModelFunction modelFunction = clusterElementDefinitionService.getClusterElement(
            modelClusterElement.getComponentName(), modelClusterElement.getComponentVersion(),
            modelClusterElement.getClusterElementName());

        ComponentConnection modelConnection = connectionParameters.get(modelClusterElement.getWorkflowNodeName());

        if (modelConnection == null) {
            throw new IllegalStateException(
                "The AI agent's model '" + modelClusterElement.getComponentName() +
                    "' has no connection. Select a connection for the model and try again.");
        }

        Map<String, Object> concatenatedInputParameters = MapUtils.concat(
            new HashMap<>(inputParameters.toMap()), new HashMap<>(modelClusterElement.getParameters()));

        try {
            return (ChatModel) modelFunction.apply(
                ParametersFactory.create(concatenatedInputParameters),
                ParametersFactory.create(modelConnection.getParameters()), isResponseFormatRequired(inputParameters));
        } catch (Exception e) {
            throw clusterElementInitializationException(modelClusterElement, "model", e, context);
        }
    }

    protected ChatClient.ChatClientRequestSpec getChatClientRequestSpec(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContext context,
        List<Message> messages, boolean resumedTurn) throws Exception {

        return getChatClientRequestSpec(
            inputParameters, connectionParameters, extensions, toolExecutionListener, context, messages, resumedTurn,
            null, Map.of());
    }

    private ChatClient.ChatClientRequestSpec getChatClientRequestSpec(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContext context,
        List<Message> messages, boolean resumedTurn, @Nullable DeferredToolCallReplay deferredToolCallReplay,
        Map<String, String> toolWorkflowNodeNames)
        throws Exception {

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        ChatModel providerChatModel = resolveChatModel(
            inputParameters, connectionParameters, clusterElementMap, context);

        ChatModel chatModel = attributeModelFailures(providerChatModel, clusterElementMap, context);

        String conversationId = clusterElementMap.fetchClusterElement(CHAT_MEMORY)
            .map(clusterElement -> resolveConversationId(inputParameters, clusterElement, context))
            .orElse(null);

        Optional<ChatMemoryFunction.Result> chatMemoryResult =
            clusterElementMap.fetchClusterElement(CHAT_MEMORY)
                .map(clusterElement -> buildChatMemoryResult(connectionParameters, clusterElement, context));

        @SuppressWarnings("unchecked")
        Map<String, Map<String, String>> toolSimulations =
            (Map<String, Map<String, String>>) inputParameters.get(TOOL_SIMULATIONS);

        ChatClient chatClient = ChatClient.builder(
            deferredToolCallReplay == null ? chatModel : deferredToolCallReplay.replayingChatModel(chatModel))
            .build();

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = (resumedTurn
            ? chatClient.prompt() : createPrompt(chatClient, inputParameters, context))
                .advisors(
                    getAdvisors(
                        clusterElementMap, connectionParameters, chatModel, context, chatMemoryResult, conversationId,
                        resumedTurn, inputParameters.getInteger(MAX_TOOL_CALLS)))
                .advisors(getConversationAdvisor(conversationId))
                .advisors(new TextGenerationFirstAdvisor())
                .messages(messages)
                .tools(
                    concatToolCallbacks(
                        getToolCallbacks(
                            clusterElementMap.getClusterElements(BaseToolFunction.TOOLS),
                            connectionParameters, toolExecutionListener, toolSimulations, providerChatModel,
                            conversationId, true, context),
                        chatMemoryResult, toolExecutionListener, context)
                            .toArray());

        if (conversationId != null && hasChatMemoryToolCallbacks(chatMemoryResult)) {
            chatClientRequestSpec.toolContext(Map.of(ChatMemory.CONVERSATION_ID, conversationId));
        }

        return chatClientRequestSpec;
    }

    /**
     * Creates the client of one agent that runs inside a container of agents. The container keeps the conversation, so
     * chat memory is not attached.
     *
     * @param chatModelDecorator wraps the model that answers the agent
     * @param suspendable        whether the tools may pause the run
     * @param resumedTurn        what the agent goes on with, {@code null} when it starts
     */
    protected ChatClient createMemberChatClient(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters,
        ClusterElementMap clusterElementMap, @Nullable ToolExecutionListener toolExecutionListener,
        UnaryOperator<ChatModel> chatModelDecorator, ActionContext context, boolean suspendable,
        @Nullable ResumedTurn resumedTurn) {

        ChatModel providerChatModel = resolveChatModel(
            inputParameters, connectionParameters, clusterElementMap, context);

        ChatModel chatModel = attributeModelFailures(providerChatModel, clusterElementMap, context);

        @SuppressWarnings("unchecked")
        Map<String, Map<String, String>> toolSimulations =
            (Map<String, Map<String, String>>) inputParameters.get(TOOL_SIMULATIONS);

        List<String> instructions = new ArrayList<>();

        String systemPrompt = inputParameters.getString(SYSTEM_PROMPT);

        if (StringUtils.isNotBlank(systemPrompt)) {
            instructions.add(systemPrompt);
        }

        DeferredToolCallReplay deferredToolCallReplay = resumedTurn == null
            ? null : resumedTurn.deferredToolCallReplay();

        ChatModel memberChatModel = chatModelDecorator.apply(chatModel);

        ChatClient.Builder chatClientBuilder = ChatClient.builder(
            deferredToolCallReplay == null
                ? memberChatModel : deferredToolCallReplay.replayingChatModel(memberChatModel))
            .defaultTemplateRenderer(new NoOpTemplateRenderer())
            .defaultAdvisors(
                getAdvisors(
                    clusterElementMap, connectionParameters, chatModel, context, Optional.empty(), null, false,
                    inputParameters.getInteger(MAX_TOOL_CALLS)))
            .defaultAdvisors(new TextGenerationFirstAdvisor())
            .defaultToolCallbacks(
                getToolCallbacks(
                    clusterElementMap.getClusterElements(BaseToolFunction.TOOLS), connectionParameters,
                    toolExecutionListener, toolSimulations, providerChatModel, null, suspendable, context))
            .defaultToolContext(new AiAgentToolContext(context).toMap());

        if (isResponseFormatRequired(inputParameters)) {
            JsonSchemaStructuredOutputConverter converter = new JsonSchemaStructuredOutputConverter(
                inputParameters.getFromPath(RESPONSE + "." + RESPONSE_SCHEMA, String.class), context);

            instructions.add(converter.getFormat());

            chatClientBuilder.defaultAdvisors(
                new JsonSchemaValidationAdvisor(converter.getJsonSchema()), new CodeFenceStrippingAdvisor());
        }

        if (resumedTurn != null) {
            // the stored conversation starts with the instructions
            chatClientBuilder.defaultAdvisors(new ResumedConversationAdvisor(resumedTurn.conversation()));
        } else if (!instructions.isEmpty()) {
            chatClientBuilder.defaultSystem(String.join("\n\n", instructions));
        }

        return chatClientBuilder.build();
    }

    /**
     * Runs guardrails over a text that is not sent to a model. A model that repeats its prompt stands in for it, so the
     * result is the text that the guardrails let through, or their blocked message.
     */
    protected ModelUtils.ChatActionResult applyGuardrails(
        String text, Map<String, ComponentConnection> connectionParameters, ClusterElementMap clusterElementMap,
        ActionContext context) {

        List<Advisor> advisors = clusterElementMap.getClusterElements(GUARDRAILS)
            .stream()
            .map(clusterElement -> getGuardrailsAdvisor(connectionParameters, clusterElement, context, List.of()))
            .toList();

        ChatModel echoChatModel = prompt -> new ChatResponse(
            List.of(new Generation(new AssistantMessage(prompt.getUserMessage()
                .getText()))));

        ChatClient chatClient = ChatClient.builder(echoChatModel)
            .defaultAdvisors(advisors)
            .build();

        return ModelUtils.getChatActionResult(
            chatClient.prompt()
                .messages(new UserMessage(text))
                .call(),
            ParametersFactory.create(Map.of()), false, context);
    }

    /**
     * Creates the request of a container of agents. Its chat memory and guardrails wrap the whole run, which the given
     * chat model stands for.
     *
     * @param resumed whether the run goes on after a pause, so the memory holds the messages already
     */
    protected ChatClient.ChatClientRequestSpec createContainerRequestSpec(
        ChatModel containerChatModel, Parameters inputParameters,
        Map<String, ComponentConnection> connectionParameters, ClusterElementMap clusterElementMap,
        List<Message> messages, boolean resumed, ActionContext context) {

        Optional<ClusterElement> chatMemoryClusterElement = clusterElementMap.fetchClusterElement(CHAT_MEMORY);

        String conversationId = chatMemoryClusterElement
            .map(clusterElement -> resolveConversationId(inputParameters, clusterElement, context))
            .orElse(null);

        Optional<ChatMemoryFunction.Result> chatMemoryResult = chatMemoryClusterElement
            .map(clusterElement -> buildChatMemoryResult(connectionParameters, clusterElement, context))
            .map(result -> resumed ? toResumedContainerResult(result) : result);

        ChatClient chatClient = ChatClient.builder(containerChatModel)
            .build();

        return chatClient.prompt()
            .advisors(
                getAdvisors(
                    clusterElementMap, connectionParameters, containerChatModel, context, chatMemoryResult,
                    conversationId, resumed, null))
            .advisors(getConversationAdvisor(conversationId))
            .messages(messages);
    }

    /**
     * A container has no tool messages, so a memory that keeps them only gets the final answer, like any other memory.
     */
    private static ChatMemoryFunction.Result toResumedContainerResult(ChatMemoryFunction.Result chatMemoryResult) {
        return new ChatMemoryFunction.Result(
            chatMemoryResult.advisor(), chatMemoryResult.conversationHistoryReader(), List.of(), false);
    }

    private static ChatModel attributeModelFailures(
        ChatModel chatModel, ClusterElementMap clusterElementMap, ActionContext context) {

        return ClusterElementCallTarget.of(context)
            .<ChatModel>map(clusterElementCallTarget -> {
                ClusterElement modelClusterElement = clusterElementMap.getClusterElement(MODEL);

                return new ClusterElementFailureAttributingChatModel(
                    chatModel, modelClusterElement.getWorkflowNodeName(), modelClusterElement.getComponentName(),
                    clusterElementCallTarget);
            })
            .orElse(chatModel);
    }

    protected static ToolExecutionListener createToolExecutionListener(
        List<ToolExecutionEvent> toolExecutionEvents, ActionContext context) {

        return toolExecutionEvent -> {
            Map<String, @Nullable Object> toolExecutionLogEntry = new LinkedHashMap<>();

            toolExecutionLogEntry.put("confidence", toolExecutionEvent.confidence());
            toolExecutionLogEntry.put("inputs", toolExecutionEvent.inputs());
            toolExecutionLogEntry.put("output", toolExecutionEvent.output());
            toolExecutionLogEntry.put("reasoning", toolExecutionEvent.reasoning());
            toolExecutionLogEntry.put("toolName", toolExecutionEvent.toolName());

            context.log(log -> log.info(JsonUtils.write(toolExecutionLogEntry)));

            if (context.isEditorEnvironment() &&
                (!(context instanceof ActionContextAware actionContextAware) ||
                    actionContextAware.getJobId() == null)) {

                toolExecutionEvents.add(toolExecutionEvent);
            }
        };
    }

    /**
     * {@code toolExecutions} is listed only in the editor without a job id.
     */
    protected static @Nullable Object toOutput(
        ModelUtils.ChatActionResult chatActionResult, List<ToolExecutionEvent> toolExecutionEvents,
        ActionContext context) {

        Object chatResponse = chatActionResult.response();

        boolean editorWithToolEvents = context.isEditorEnvironment() && !toolExecutionEvents.isEmpty();
        boolean hasGuardrailMetadata = chatActionResult.hasGuardrailMetadata();

        if (!editorWithToolEvents && !hasGuardrailMetadata) {
            return chatResponse;
        }

        Map<String, @Nullable Object> response = new LinkedHashMap<>();

        response.put("response", chatResponse);

        if (editorWithToolEvents) {
            List<Map<String, @Nullable Object>> toolExecutions = toolExecutionEvents.stream()
                .map(toolExecutionEvent -> {
                    Map<String, @Nullable Object> eventData = new LinkedHashMap<>();

                    eventData.put("confidence", toolExecutionEvent.confidence());
                    eventData.put("inputs", toolExecutionEvent.inputs());
                    eventData.put("output", toolExecutionEvent.output());
                    eventData.put("reasoning", toolExecutionEvent.reasoning());
                    eventData.put("toolName", toolExecutionEvent.toolName());

                    return eventData;
                })
                .toList();

            response.put("toolExecutions", toolExecutions);
        }

        if (hasGuardrailMetadata) {
            response.put("guardrail", chatActionResult.guardrailMetadata());
        }

        return response;
    }

    private static boolean hasChatMemoryToolCallbacks(Optional<ChatMemoryFunction.Result> chatMemoryResult) {
        return chatMemoryResult
            .map(ChatMemoryFunction.Result::toolCallbacks)
            .filter(toolCallbacks -> !toolCallbacks.isEmpty())
            .isPresent();
    }

    private ChatMemoryFunction.Result buildChatMemoryResult(
        Map<String, ComponentConnection> componentConnections, ClusterElement clusterElement,
        ActionContext context) {

        ChatMemoryFunction chatMemoryFunction = clusterElementDefinitionService.getClusterElement(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());

        try {
            return chatMemoryFunction.apply(
                ParametersFactory.create(clusterElement.getParameters()),
                getConnectionParameters(componentConnections, clusterElement),
                ParametersFactory.create(clusterElement.getExtensions()), componentConnections, context);
        } catch (Exception e) {
            throw clusterElementInitializationException(clusterElement, "chat memory advisor", e, context);
        }
    }

    private static RuntimeException clusterElementInitializationException(
        ClusterElement clusterElement, String kind, Throwable cause, ActionContext context) {

        Class<? extends Throwable> causeClass = cause.getClass();

        String message = String.format(
            "Failed to initialize %s for cluster element '%s' (component=%s v%d): %s",
            kind, clusterElement.getClusterElementName(), clusterElement.getComponentName(),
            clusterElement.getComponentVersion(),
            cause.getMessage() == null ? causeClass.getSimpleName() : cause.getMessage());

        context.log(log -> log.error(message, cause));

        ClusterElementCallTarget.of(context)
            .ifPresent(target -> recordInitializationFailure(target, clusterElement, cause, message));

        return new IllegalStateException(message, cause);
    }

    private static void recordInitializationFailure(
        ClusterElementCallTarget target, ClusterElement clusterElement, Throwable cause, String message) {

        ClusterElementCallRecorder recorder = target.recorder();

        if (!recorder.claimFailure(target.taskExecutionId(), cause)) {
            return;
        }

        ClusterElementCallRef parent = ClusterElementCallScope.current();

        recorder.recordOutcome(
            target.jobId(), target.taskExecutionId(), clusterElement.getWorkflowNodeName(),
            clusterElement.getComponentName(), parent == null ? null : parent.id(),
            ClusterElementCallRecord.Status.FAILED, null, message);
    }

    static ToolCallback createObservableToolCallback(
        ToolCallback delegate, AtomicReference<@Nullable AgentThinking> thinkingReference,
        ToolExecutionListener toolExecutionListener, ActionContext context) {

        return new ToolCallback() {

            private final ToolDefinition toolDefinition = delegate.getToolDefinition();

            @Override
            public ToolDefinition getToolDefinition() {
                return toolDefinition;
            }

            @Override
            public String call(String toolInput) {
                return observeAndCall(toolInput, () -> delegate.call(toolInput));
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                return observeAndCall(toolInput, () -> delegate.call(toolInput, toolContext));
            }

            private String observeAndCall(String toolInput, Supplier<String> execution) {
                log.debug("Tool '{}' request: {}", toolDefinition.name(), toolInput);

                Map<String, Object> inputs = parseToolInputs(toolDefinition.name(), toolInput, context);

                String result;

                try {
                    result = execution.get();
                } catch (RuntimeException exception) {
                    if (!ToolSuspension.isToolSuspensionFailure(exception)) {
                        logToolFailure(toolDefinition.name(), inputs, exception, context);
                    }

                    throw exception;
                }

                AgentThinking agentThinking = thinkingReference.getAndSet(null);

                if (context instanceof ActionContextAware actionContextAware &&
                    isSuspendedOrDeferredToolResult(result, actionContextAware)) {

                    ToolCallLoggingToolCallback.logCall(context, toolDefinition.name(), inputs, null);

                    return result;
                }

                notifyToolExecution(
                    toolExecutionListener,
                    new ToolExecutionEvent(
                        toolDefinition.name(), inputs, result,
                        agentThinking != null ? agentThinking.reasoning() : null,
                        agentThinking != null ? agentThinking.confidence() : null),
                    context);

                return result;
            }
        };
    }

    private static boolean isSuspendedOrDeferredToolResult(String result, ActionContextAware actionContextAware) {
        ActionContext.Suspend suspend = actionContextAware.getSuspend();

        return ToolSuspension.isSuspendedToolResult(result, suspend) ||
            (ToolSuspension.isDeferredToolResult(result) &&
                (actionContextAware.isSuspendDeferred() || ToolSuspension.isSubflowBatch(suspend)));
    }

    private static Map<String, Object> parseToolInputs(
        String toolName, @Nullable String toolInput, ActionContext context) {

        if (toolInput == null) {
            return Map.of();
        }

        try {
            Map<String, Object> inputs = JsonUtils.read(toolInput, new TypeReference<>() {});

            return inputs == null ? Map.of() : inputs;
        } catch (Exception exception) {
            context.log(
                log -> log.debug(
                    "Failed to parse tool input as JSON for '{}': {}", toolName, exception.getMessage()));

            return Map.of("rawInput", toolInput);
        }
    }

    private static void notifyToolExecution(
        ToolExecutionListener toolExecutionListener, ToolExecutionEvent toolExecutionEvent, ActionContext context) {

        try {
            toolExecutionListener.onToolExecution(toolExecutionEvent);
        } catch (Exception exception) {
            context.log(
                log -> log.warn(
                    "Tool execution listener failed for '{}'", toolExecutionEvent.toolName(), exception));
        }
    }

    /**
     * Never fails the resume: a call that cannot be reported is logged and skipped.
     */
    private static void notifyResumedToolExecutions(
        AgentToolSuspension agentToolSuspension, Map<String, String> toolResults,
        ToolExecutionListener toolExecutionListener, ActionContext context) {

        List<ConversationState.ToolCallEntry> toolCallEntries;

        try {
            toolCallEntries = agentToolSuspension.findPendingToolCallEntries();
        } catch (RuntimeException exception) {
            context.log(log -> log.warn("Failed to find the resumed tool calls to report", exception));

            return;
        }

        for (ConversationState.ToolCallEntry toolCallEntry : toolCallEntries) {
            try {
                notifyToolExecution(
                    toolExecutionListener,
                    new ToolExecutionEvent(
                        toolCallEntry.name(),
                        parseToolInputs(toolCallEntry.name(), toolCallEntry.arguments(), context),
                        toolResults.get(toolCallEntry.id()), null, null),
                    context);
            } catch (RuntimeException exception) {
                context.log(
                    log -> log.warn(
                        "Failed to report the resumed tool call '{}'", toolCallEntry.id(), exception));
            }
        }
    }

    private static boolean isSubflowResume(
        AgentToolSuspension agentToolSuspension, Parameters continueParameters, Map<String, ?> resumeData) {

        Map<String, ?> continueParameterMap = continueParameters.toMap();
        List<PendingToolCall> pendingToolCalls = agentToolSuspension.pending();

        return resumeData.get(MetadataConstants.SUBFLOW_OUTCOMES) instanceof Map<?, ?> || pendingToolCalls.size() > 1 ||
            Boolean.TRUE.equals(continueParameterMap.get(MetadataConstants.SUBFLOW_RESUME));
    }

    protected ModelUtils.@Nullable ChatActionResult resumeChat(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        Parameters continueParameters, Parameters data, @Nullable ToolExecutionListener toolExecutionListener,
        ActionContext context) throws Exception {

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = buildResumedRequestSpec(
            inputParameters, connectionParameters, extensions, continueParameters, data, toolExecutionListener,
            context);

        if (chatClientRequestSpec == null) {
            return null;
        }

        applyStructuredOutputValidation(chatClientRequestSpec, inputParameters, context);

        chatClientRequestSpec.toolContext(new AiAgentToolContext(context).toMap());

        return ModelUtils.getChatActionResult(
            chatClientRequestSpec.call(), inputParameters, isResponseFormatRequired(inputParameters), context);
    }

    protected ChatClient.@Nullable ChatClientRequestSpec buildResumedRequestSpec(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        Parameters continueParameters, Parameters data, @Nullable ToolExecutionListener toolExecutionListener,
        ActionContext context) throws Exception {

        ResumedTurn resumedTurn = resolveResumedTurn(
            inputParameters, connectionParameters, extensions, continueParameters, data,
            toolExecutionListener, context);

        if (resumedTurn == null) {
            return null;
        }

        return getChatClientRequestSpec(
            inputParameters, connectionParameters, extensions, toolExecutionListener, context,
            resumedTurn.conversation(), true, resumedTurn.deferredToolCallReplay());
    }

    /**
     * Turns the answer the paused agent was waiting for into the conversation it goes on with. An approved tool runs
     * here, and the result is {@code null} when it paused the run again.
     */
    protected @Nullable ResumedTurn resolveResumedTurn(
        Parameters inputParameters, Map<String, ComponentConnection> connectionParameters,
        Map<String, ?> extensions, Parameters continueParameters, Parameters data,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContext context) throws Exception {

        AgentToolSuspension agentToolSuspension;

        try {
            agentToolSuspension = AgentToolSuspensionStorage.fetch(continueParameters, context);
        } catch (RuntimeException exception) {
            throw new IllegalStateException(
                "The resumed task's stored agent conversation (continue parameter '" +
                    AgentToolSuspension.CONTINUE_PARAMETER_KEY + "') could not be read, so the agent's tool-calling " +
                    "loop cannot continue. It was most likely stored by a different version of the agent.",
                exception);
        }

        if (agentToolSuspension == null) {
            throw new IllegalStateException(
                "The resumed task has no stored agent conversation (continue parameter '" +
                    AgentToolSuspension.CONTINUE_PARAMETER_KEY + "'), so the agent's tool-calling loop cannot " +
                    "continue. The task was suspended by something other than an agent tool, or by a build that " +
                    "did not store the conversation.");
        }

        Map<String, ?> resumeData = data.toMap();

        Parameters nestedContinueParameters = NestedAgentSuspension.fetch(continueParameters.toMap());

        if (nestedContinueParameters != null) {
            return resumeToolCall(
                agentToolSuspension, nestedContinueParameters, data, connectionParameters, extensions,
                toolExecutionListener, context);
        }

        Map<String, String> toolResults;

        Optional<GatedToolSuspension> gatedToolSuspensionOptional = GatedToolSuspension.from(
            continueParameters.toMap());
        Optional<QuestionSuspension> questionSuspensionOptional = QuestionSuspension.from(continueParameters.toMap());

        GateDecision gateDecision = null;

        if (gatedToolSuspensionOptional.isPresent()) {
            gateDecision = GateDecision.from(data.toMap());

            PendingToolCall pendingToolCall = agentToolSuspension.single();

            String toolResult = resolveGatedToolResumeData(
                inputParameters, continueParameters, gatedToolSuspensionOptional.get(), gateDecision,
                connectionParameters, extensions, context, getSuspendedCallRef(pendingToolCall),
                agentToolSuspension.toolWorkflowNodeNames());

            if (context instanceof ActionContextAware actionContextAware &&
                ToolSuspension.isSuspendedToolResult(toolResult, actionContextAware.getSuspend())) {

                suspendUntilTheApprovedToolResumes(actionContextAware, agentToolSuspension, toolResult, gateDecision);

                return null;
            }

            toolResults = Map.of(pendingToolCall.toolCallId(), toolResult);
        } else if (questionSuspensionOptional.isPresent()) {
            PendingToolCall pendingToolCall = agentToolSuspension.single();

            toolResults = Map.of(
                pendingToolCall.toolCallId(), getQuestionToolResult(questionSuspensionOptional.get(), resumeData));
        } else {
            toolResults = getToolResults(agentToolSuspension, resumeData);
        }

        for (PendingToolCall pendingToolCall : agentToolSuspension.pending()) {
            endSuspendedCall(
                agentToolSuspension, pendingToolCall, toolResults.get(pendingToolCall.toolCallId()), gateDecision,
                context);
        }

        if (toolExecutionListener != null && gatedToolSuspensionOptional.isEmpty() &&
            isSubflowResume(agentToolSuspension, continueParameters, resumeData)) {

            notifyResumedToolExecutions(agentToolSuspension, toolResults, toolExecutionListener, context);
        }

        List<Message> resumedConversation = agentToolSuspension.resumeConversation(toolResults);

        if (questionSuspensionOptional.isPresent() || Boolean.FALSE.equals(resumeData.get(APPROVED))) {
            return new ResumedTurn(resumedConversation, null);
        }

        return ResumedTurn.withDeferredToolCalls(resumedConversation);
    }

    /**
     * Calls a tool again whose own agent paused the run, so that this agent gets the answer. The result is {@code null}
     * when it paused the run again.
     */
    private @Nullable ResumedTurn resumeToolCall(
        AgentToolSuspension agentToolSuspension, Parameters nestedContinueParameters, Parameters data,
        Map<String, ComponentConnection> connectionParameters, Map<String, ?> extensions,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContext context) {

        PendingToolCall pendingToolCall = agentToolSuspension.single();

        List<ConversationState.ToolCallEntry> toolCallEntries = agentToolSuspension.findPendingToolCallEntries();

        ConversationState.ToolCallEntry toolCallEntry = toolCallEntries.getFirst();

        AgentTool agentTool = findAgentTool(
            toolCallEntry.name(), ClusterElementMap.of(extensions), connectionParameters, context);

        if (agentTool == null) {
            throw new IllegalStateException(
                "The paused tool '" + toolCallEntry.name() + "' is no longer configured on the agent node, so it " +
                    "cannot go on.");
        }

        // the gate has let the call pass before it paused the run
        ToolCallback toolCallback = DelegatingToolCallback.unwrap(agentTool.toolCallback());
        ToolContext toolContext = new ToolContext(new AiAgentToolContext(context).toMap());

        String toolResult;

        try {
            toolResult = ClusterElementCallScope.callWith(
                getSuspendedCallRef(pendingToolCall),
                () -> AgentToolPause.callResumed(
                    nestedContinueParameters, data, () -> toolCallback.call(toolCallEntry.arguments(), toolContext)));
        } catch (RuntimeException exception) {
            if (ToolSuspension.isToolSuspensionFailure(exception)) {
                throw exception;
            }

            throwIfInterrupted(exception, "The agent was stopped while it was running a resumed tool.");

            context.log(log -> log.warn("The resumed tool '{}' failed", toolCallEntry.name(), exception));

            toolResult = Objects.toString(exception.getMessage(), "The tool failed after the run was resumed.");
        }

        if (context instanceof ActionContextAware actionContextAware &&
            ToolSuspension.isSuspendedToolResult(toolResult, actionContextAware.getSuspend())) {

            suspendUntilTheApprovedToolResumes(actionContextAware, agentToolSuspension, toolResult, null);

            return null;
        }

        Map<String, String> toolResults = Map.of(pendingToolCall.toolCallId(), toolResult);

        endSuspendedCall(agentToolSuspension, pendingToolCall, toolResult, null, context);

        if (toolExecutionListener != null) {
            notifyResumedToolExecutions(agentToolSuspension, toolResults, toolExecutionListener, context);
        }

        return ResumedTurn.withDeferredToolCalls(agentToolSuspension.resumeConversation(toolResults));
    }

    private @Nullable AgentTool findAgentTool(
        String toolName, ClusterElementMap clusterElementMap, Map<String, ComponentConnection> connectionParameters,
        ActionContext context) {

        for (ClusterElement clusterElement : clusterElementMap.getClusterElements(BaseToolFunction.TOOLS)) {
            for (ToolCallback toolCallback : clusterElementToolCallbacks.build(
                clusterElement, connectionParameters, context)) {

                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                if (toolName.equals(toolDefinition.name())) {
                    return new AgentTool(clusterElement, toolCallback);
                }
            }
        }

        return null;
    }

    private static String getQuestionToolResult(QuestionSuspension questionSuspension, Map<String, ?> resumeData) {
        if (resumeData.isEmpty()) {
            return NO_HUMAN_RESPONSE_TOOL_RESULT;
        }

        return JsonUtils.write(questionSuspension.toResult(resumeData));
    }

    /**
     * Keyed by tool call id.
     */
    private static Map<String, String> getToolResults(
        AgentToolSuspension agentToolSuspension, Map<String, ?> resumeData) {

        List<PendingToolCall> pendingToolCalls = agentToolSuspension.pending();
        Map<String, String> toolResults = new LinkedHashMap<>();

        if (resumeData.get(MetadataConstants.SUBFLOW_OUTCOMES) instanceof Map<?, ?> subflowOutcomes) {
            for (PendingToolCall pendingToolCall : pendingToolCalls) {
                String requestId = pendingToolCall.requestId();

                Object subflowOutcome = requestId == null ? null : subflowOutcomes.get(requestId);

                if (subflowOutcome == null) {
                    throw new IllegalStateException(
                        "sub-workflow batch resumed without an outcome for request %s".formatted(
                            requestId == null ? pendingToolCall.suspendedToolResult() : requestId));
                }

                toolResults.put(pendingToolCall.toolCallId(), JsonUtils.write(subflowOutcome));
            }

            return toolResults;
        }

        if (pendingToolCalls.size() > 1) {
            String lostRequestResult = JsonUtils.write(createLostRequestOutcome());

            for (PendingToolCall pendingToolCall : pendingToolCalls) {
                toolResults.put(pendingToolCall.toolCallId(), lostRequestResult);
            }

            return toolResults;
        }

        PendingToolCall pendingToolCall = agentToolSuspension.single();

        toolResults.put(
            pendingToolCall.toolCallId(),
            resumeData.isEmpty() ? NO_HUMAN_RESPONSE_TOOL_RESULT : JsonUtils.write(resumeData));

        return toolResults;
    }

    private static Map<String, Object> createLostRequestOutcome() {
        Map<String, Object> lostRequestOutcome = new LinkedHashMap<>();

        lostRequestOutcome.put("status", "failed");
        lostRequestOutcome.put("error", AgentSubflowMessages.LOST_REQUEST_ERROR);

        return lostRequestOutcome;
    }

    private static @Nullable ClusterElementCallRef getSuspendedCallRef(PendingToolCall pendingToolCall) {
        String callId = pendingToolCall.clusterElementCallId();
        String workflowNodeName = pendingToolCall.workflowNodeName();

        if (callId == null || workflowNodeName == null) {
            return null;
        }

        return new ClusterElementCallRef(callId, workflowNodeName);
    }

    static void endSuspendedCall(
        AgentToolSuspension agentToolSuspension, PendingToolCall pendingToolCall, String toolResult,
        @Nullable GateDecision gateDecision, ActionContext context) {

        if (!agentToolSuspension.pending()
            .contains(pendingToolCall)) {

            throw new IllegalArgumentException(
                "The tool call '" + pendingToolCall.toolCallId() + "' is not pending in the agent tool suspension");
        }

        ClusterElementCallRef clusterElementCallRef = getSuspendedCallRef(pendingToolCall);

        if (clusterElementCallRef == null || !(context instanceof ActionContextAware actionContext)) {
            return;
        }

        Long jobId = actionContext.getJobId();
        Long taskExecutionId = actionContext.getTaskExecutionId();

        if (jobId == null || taskExecutionId == null) {
            return;
        }

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        if (gateDecision instanceof GateDecision.Denied) {
            clusterElementCallRecorder.callDenied(jobId, taskExecutionId, clusterElementCallRef, toolResult);
        } else if (gateDecision instanceof GateDecision.Approved approved) {
            clusterElementCallRecorder.callApproved(
                jobId, taskExecutionId, clusterElementCallRef, createApprovalDetails(approved));
        } else {
            clusterElementCallRecorder.callCompleted(jobId, taskExecutionId, clusterElementCallRef, toolResult);
        }

        ClusterElementCallScope.callWith(clusterElementCallRef, () -> {
            ToolCallLoggingToolCallback.logCall(
                context, clusterElementCallRef.workflowNodeName(), null, toolResult);

            return null;
        });
    }

    private static String createApprovalDetails(GateDecision.Approved approved) {
        Map<String, Object> approval = new HashMap<>();

        approval.put("approved", true);

        String reviewer = approved.reviewer();

        if (reviewer != null) {
            approval.put("approvedBy", reviewer);
        }

        String comment = approved.comment();

        if (comment != null) {
            approval.put("comment", comment);
        }

        return JsonUtils.write(approval);
    }

    String resolveGatedToolResumeData(
        Parameters inputParameters, Parameters continueParameters, GatedToolSuspension gatedToolSuspension,
        GateDecision gateDecision, Map<String, ComponentConnection> connectionParameters, Map<String, ?> extensions,
        ActionContext context, @Nullable ClusterElementCallRef suspendedCallRef)
        throws Exception {

        return resolveGatedToolResumeData(
            inputParameters, continueParameters, gatedToolSuspension, gateDecision, connectionParameters, extensions,
            context, suspendedCallRef, Map.of());
    }

    @SuppressWarnings("unchecked")
    String resolveGatedToolResumeData(
        Parameters inputParameters, Parameters continueParameters, GatedToolSuspension gatedToolSuspension,
        GateDecision gateDecision, Map<String, ComponentConnection> connectionParameters, Parameters extensions,
        ActionContext context, @Nullable ClusterElementCallRef suspendedCallRef,
        Map<String, String> toolWorkflowNodeNames)
        throws Exception {

        String comment = gateDecision.comment();
        String reviewer = gateDecision.reviewer();
        String gatedToolName = gatedToolSuspension.toolName();

        List<Long> ruleIds = continueParameters.getList(ToolSuspendConstants.RULE_IDS, Long.class, List.of());
        String ruleComponentName = continueParameters.getString(ToolSuspendConstants.RULE_COMPONENT_NAME, "");
        String ruleToolName = continueParameters.getString(ToolSuspendConstants.RULE_TOOL_NAME, "");

        if (gateDecision instanceof GateDecision.Denied) {
            if (!ruleIds.isEmpty()) {
                ActionContextAware ruleActionContext = (ActionContextAware) context;

                clusterElementToolCallbacks.recordRuleApprovalResolution(
                    ruleIds, ruleComponentName, ruleToolName, gatedToolName, false, reviewer, null,
                    ruleActionContext.getJobId(), ruleActionContext.getTaskExecutionId());
            }

            return createDenialResult(comment, reviewer);
        }

        if (!ruleIds.isEmpty()) {
            String triggeredBy = continueParameters.getString(ToolSuspendConstants.RULE_TRIGGERED_BY);

            String rejectionReason = getRuleApprovalRejectionReason(reviewer, triggeredBy);

            if (rejectionReason != null) {
                ActionContextAware ruleActionContext = (ActionContextAware) context;

                clusterElementToolCallbacks.recordRuleApprovalResolution(
                    ruleIds, ruleComponentName, ruleToolName, gatedToolName, false, reviewer, rejectionReason,
                    ruleActionContext.getJobId(), ruleActionContext.getTaskExecutionId());

                return JsonUtils.write(
                    Map.of(
                        "denied", true, "reason",
                        ComponentRuleEnforcer.SELF_APPROVAL.equals(rejectionReason)
                            ? SELF_RULE_APPROVAL_REASON : ANONYMOUS_RULE_APPROVAL_REASON));
            }
        }

        String gatedToolInput = gatedToolSuspension.toolInput();
        String resolvedApprovedBy = reviewer == null ? "anonymous" : reviewer;

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        AgentTool agentTool = findAgentTool(gatedToolName, clusterElementMap, connectionParameters, context);

        if (agentTool == null) {
            throw new IllegalStateException(
                "The approved tool '" + gatedToolName + "' is no longer configured on the agent node; the " +
                    "approval cannot be applied.");
        }

        ClusterElement gatedClusterElement = agentTool.clusterElement();
        ToolCallback gatedToolCallback = agentTool.toolCallback();

        GatedToolCallback gate = findDelegate(gatedToolCallback, GatedToolCallback.class);
        AttributedToolCallback attributedToolCallback = findDelegate(gatedToolCallback, AttributedToolCallback.class);
        ToolCallback approvedToolCallback = DelegatingToolCallback.unwrap(gatedToolCallback);

        String approvedToolComponentName = gatedClusterElement == null ? "" : gatedClusterElement.getComponentName();
        String approvedToolWorkflowNodeName =
            gatedClusterElement == null ? "" : gatedClusterElement.getWorkflowNodeName();

        if (gate != null) {
            approvedToolComponentName = gate.getGatedComponentName();
            approvedToolWorkflowNodeName = gate.getGatedWorkflowNodeName();
        } else if (attributedToolCallback != null) {
            approvedToolComponentName = attributedToolCallback.getComponentName();
            approvedToolWorkflowNodeName = attributedToolCallback.getWorkflowNodeName();
        }

        if (!ruleIds.isEmpty()) {
            ActionContextAware ruleActionContext = (ActionContextAware) context;

            clusterElementToolCallbacks.recordRuleApprovalResolution(
                ruleIds, ruleComponentName, ruleToolName, gatedToolName, true, resolvedApprovedBy, null,
                ruleActionContext.getJobId(), ruleActionContext.getTaskExecutionId());
        }

        Map<String, Map<String, String>> toolSimulations =
            (Map<String, Map<String, String>>) inputParameters.get(TOOL_SIMULATIONS);

        ToolCallback effectiveToolCallback = observeApprovedToolCallback(
            toolSimulations == null || toolSimulations.isEmpty()
                ? approvedToolCallback
                : createSimulationAwareToolCallback(
                    approvedToolCallback, toolSimulations,
                    resolveChatModel(inputParameters, connectionParameters, clusterElementMap, context), context),
            approvedToolWorkflowNodeName, approvedToolComponentName, context);

        Map<String, Object> approvedResult = createApprovedResult(comment, reviewer);

        Map<String, Object> toolContextMap = new HashMap<>(new AiAgentToolContext(context).toMap());

        if (!ruleIds.isEmpty()) {
            toolContextMap.put(AiAgentToolContext.APPROVED_BY_KEY, resolvedApprovedBy);
        }

        ToolContext toolContext = new ToolContext(toolContextMap);

        try {
            String result = ClusterElementCallScope.callWith(
                suspendedCallRef, () -> effectiveToolCallback.call(gatedToolInput, toolContext));

            if (context instanceof ActionContextAware actionContextAware &&
                ToolSuspension.isSuspendedToolResult(result, actionContextAware.getSuspend())) {

                return result;
            }

            approvedResult.put("result", result);
        } catch (Exception exception) {
            throwIfInterrupted(exception, "The agent was stopped while it was running an approved tool.");

            approvedResult.put(
                "error", Objects.toString(exception.getMessage(), "Tool execution failed after approval"));
        }

        return JsonUtils.write(approvedResult);
    }

    private static Map<String, Object> createApprovedResult(@Nullable String comment, @Nullable String reviewer) {
        Map<String, Object> approvedResult = new HashMap<>();

        approvedResult.put("approvedByReviewer", true);

        if (comment != null) {
            approvedResult.put("reviewerComment", comment);
        }

        if (reviewer != null) {
            approvedResult.put("reviewer", reviewer);
        }

        return approvedResult;
    }

    private Optional<ToolCallback> fetchDisabledToolCallback(
        ClusterElementMap clusterElementMap, String toolName, @Nullable ClusterElementCallRef suspendedCallRef,
        Map<String, String> toolWorkflowNodeNames) {

        String workflowNodeName = toolWorkflowNodeNames.get(toolName);

        if (workflowNodeName == null && suspendedCallRef != null) {
            workflowNodeName = suspendedCallRef.workflowNodeName();
        }

        if (workflowNodeName == null) {
            return Optional.empty();
        }

        return clusterElementToolCallbacks.fetchDisabledToolCallback(
            clusterElementMap.getClusterElements(BaseToolFunction.TOOLS), workflowNodeName, toolName);
    }

    private static void throwIfInterrupted(Exception exception, String message) {
        InterruptUtils.restoreInterrupt(exception);

        Thread thread = Thread.currentThread();

        if (thread.isInterrupted()) {
            throw new CancellationException(message);
        }
    }

    private static @Nullable String getRuleApprovalRejectionReason(
        @Nullable String reviewer, @Nullable String triggeredBy) {

        if (reviewer == null) {
            return ComponentRuleEnforcer.ANONYMOUS_REVIEWER;
        }

        return reviewer.equalsIgnoreCase(triggeredBy) ? ComponentRuleEnforcer.SELF_APPROVAL : null;
    }

    private static String createDenialResult(@Nullable String comment, @Nullable String reviewer) {
        Map<String, Object> denial = new HashMap<>();

        denial.put("denied", true);
        denial.put("reason", comment == null ? "Denied by reviewer." : "Denied by reviewer: " + comment);

        if (reviewer != null) {
            denial.put("deniedBy", reviewer);
        }

        return JsonUtils.write(denial);
    }

    private static <T extends DelegatingToolCallback> @Nullable T findDelegate(
        ToolCallback toolCallback, Class<T> delegateClass) {

        ToolCallback current = toolCallback;

        while (current instanceof DelegatingToolCallback delegatingToolCallback) {
            if (delegateClass.isInstance(current)) {
                return delegateClass.cast(current);
            }

            current = delegatingToolCallback.getDelegate();
        }

        return null;
    }

    private static ToolCallback observeApprovedToolCallback(
        ToolCallback toolCallback, String workflowNodeName, String componentName, ActionContext context) {

        if (!(context instanceof ActionContextAware actionContextAware)) {
            return toolCallback;
        }

        return ClusterElementCallTarget.of(context)
            .<ToolCallback>map(target -> new ClusterElementCallObservingToolCallback(
                toolCallback, workflowNodeName, componentName, target.jobId(), target.taskExecutionId(),
                target.recorder(), actionContextAware::getSuspend))
            .orElse(toolCallback);
    }

    private static void suspendUntilTheApprovedToolResumes(
        ActionContextAware actionContextAware, AgentToolSuspension agentToolSuspension, String approvedToolResult,
        @Nullable GateDecision gateDecision) {

        ActionContext.Suspend suspend = Objects.requireNonNull(actionContextAware.getSuspend());

        Map<String, Object> continueParameters = new HashMap<>(suspend.continueParameters());

        AgentToolSuspensionStorage.put(
            continueParameters,
            recordApprovalOfSuspendedTool(
                actionContextAware, agentToolSuspension, findSuspendedToolResult(approvedToolResult, suspend),
                !NestedAgentSuspension.isNested(continueParameters) &&
                    Boolean.TRUE.equals(continueParameters.get(MetadataConstants.SUBFLOW_RESUME)),
                gateDecision),
            actionContextAware);

        actionContextAware.suspend(new ActionContext.Suspend(continueParameters, suspend.expiresAt()));
    }

    private static String findSuspendedToolResult(String approvedToolResult, ActionContext.Suspend suspend) {
        for (String suspendedToolResult : ToolSuspension.getSuspendedToolResults(suspend)) {
            if (ToolSuspension.isSuspendedToolResult(approvedToolResult, suspendedToolResult)) {
                return suspendedToolResult;
            }
        }

        throw new IllegalStateException("The approved tool's result is not a suspended tool result of its suspend");
    }

    private static AgentToolSuspension recordApprovalOfSuspendedTool(
        ActionContextAware actionContextAware, AgentToolSuspension agentToolSuspension,
        String approvedSuspendedToolResult, boolean subflowSuspend, @Nullable GateDecision gateDecision) {

        PendingToolCall pendingToolCall = agentToolSuspension.single();

        String requestId = subflowSuspend ? approvedSuspendedToolResult : null;
        ClusterElementCallRef callRef = getSuspendedCallRef(pendingToolCall);

        Long jobId = actionContextAware.getJobId();
        Long taskExecutionId = actionContextAware.getTaskExecutionId();

        if (jobId != null && taskExecutionId != null) {
            ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

            if (callRef != null && gateDecision instanceof GateDecision.Approved approved) {
                clusterElementCallRecorder.callApproved(jobId, taskExecutionId, callRef,
                    createApprovalDetails(approved));
            }

            Optional<ClusterElementCallRef> approvedToolCallRefOptional = clusterElementCallRecorder.findSuspendedCall(
                taskExecutionId, approvedSuspendedToolResult);

            if (approvedToolCallRefOptional.isPresent()) {
                callRef = approvedToolCallRefOptional.get();
            }
        }

        return new AgentToolSuspension(
            agentToolSuspension.conversation(),
            List.of(
                new PendingToolCall(
                    pendingToolCall.toolCallId(), pendingToolCall.suspendedToolResult(), requestId,
                    callRef == null ? null : callRef.id(), callRef == null ? null : callRef.workflowNodeName())),
            agentToolSuspension.toolWorkflowNodeNames());
    }

    private static ChatClient.ChatClientRequestSpec createPrompt(
        ChatClient chatClient, Parameters inputParameters, ActionContext context) {

        if (!isResponseFormatRequired(inputParameters)) {
            return chatClient.prompt();
        }

        JsonSchemaStructuredOutputConverter converter = new JsonSchemaStructuredOutputConverter(
            inputParameters.getFromPath(RESPONSE + "." + RESPONSE_SCHEMA, String.class), context);

        return chatClient.prompt(converter.getFormat());
    }

    protected static boolean isResponseFormatRequired(Parameters inputParameters) {
        ResponseFormat responseFormat = inputParameters.getFromPath(
            RESPONSE + "." + RESPONSE_FORMAT, ResponseFormat.class, ResponseFormat.TEXT);

        return responseFormat != ResponseFormat.TEXT;
    }

    protected static void applyStructuredOutputValidation(
        ChatClient.ChatClientRequestSpec chatClientRequestSpec, Parameters inputParameters, ActionContext context) {

        if (!isResponseFormatRequired(inputParameters)) {
            return;
        }

        JsonSchemaStructuredOutputConverter converter = new JsonSchemaStructuredOutputConverter(
            inputParameters.getFromPath(RESPONSE + "." + RESPONSE_SCHEMA, String.class), context);

        chatClientRequestSpec.advisors(
            new JsonSchemaValidationAdvisor(converter.getJsonSchema()),
            new CodeFenceStrippingAdvisor());
    }

    private static ToolCallback createToolCallRecordingToolCallback(ToolCallback delegate) {
        return new ToolCallback() {

            private final ToolDefinition toolDefinition = delegate.getToolDefinition();

            @Override
            public ToolDefinition getToolDefinition() {
                return toolDefinition;
            }

            @Override
            public ToolMetadata getToolMetadata() {
                return delegate.getToolMetadata();
            }

            @Override
            public String call(String toolInput) {
                return ToolCallHolder.record(toolDefinition.name(), toolInput, () -> delegate.call(toolInput));
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                return ToolCallHolder.record(
                    toolDefinition.name(), toolInput, () -> delegate.call(toolInput, toolContext));
            }
        };
    }

    private static ToolCallback createSimulationAwareToolCallback(
        ToolCallback delegate, Map<String, Map<String, String>> toolSimulations, ChatModel chatModel,
        ActionContext context) {

        String toolName = delegate.getToolDefinition()
            .name();

        Map<String, String> simulation = toolSimulations.get(toolName);

        if (simulation == null) {
            return delegate;
        }

        return new ToolCallback() {

            private final ToolDefinition toolDefinition = delegate.getToolDefinition();

            @Override
            public ToolDefinition getToolDefinition() {
                return toolDefinition;
            }

            @Override
            public String call(String toolInput) {
                return getSimulatedResult(toolInput, simulation, chatModel, context);
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                return getSimulatedResult(toolInput, simulation, chatModel, context);
            }
        };
    }

    List<Advisor> getAdvisors(
        ClusterElementMap clusterElementMap, Map<String, ComponentConnection> connectionParameters,
        ChatModel chatModel, ActionContext context, Optional<ChatMemoryFunction.Result> chatMemoryResult,
        @Nullable String conversationId) {

        return getAdvisors(
            clusterElementMap, connectionParameters, chatModel, context, chatMemoryResult, conversationId, false,
            null);
    }

    List<Advisor> getAdvisors(
        ClusterElementMap clusterElementMap, Map<String, ComponentConnection> connectionParameters,
        ChatModel chatModel, ActionContext context, Optional<ChatMemoryFunction.Result> chatMemoryResult,
        @Nullable String conversationId, boolean resumedTurn, @Nullable Integer maxToolCalls) {

        List<Advisor> advisors = new ArrayList<>();

        List<ClusterElement> guardrailClusterElements = clusterElementMap.getClusterElements(GUARDRAILS);

        long checkForViolationsCount = guardrailClusterElements.stream()
            .filter(clusterElement -> Objects.equals(CHECK_FOR_VIOLATIONS.key(), clusterElement.getComponentName()))
            .count();

        if (checkForViolationsCount > 1) {
            throw new IllegalStateException(
                "Multiple CheckForViolations parent cluster elements configured — advisor order collides at " +
                    "HIGHEST_PRECEDENCE and Spring AI ordering becomes undefined. Configure at most one.");
        }

        long sanitizeTextCount = guardrailClusterElements.stream()
            .filter(clusterElement -> Objects.equals(SANITIZE_TEXT.key(), clusterElement.getComponentName()))
            .count();

        if (sanitizeTextCount > 1) {
            throw new IllegalStateException(
                "Multiple SanitizeText parent cluster elements configured — advisor order collides at " +
                    "DEFAULT_CHAT_MEMORY_PRECEDENCE_ORDER - 1 and Spring AI ordering becomes undefined. " +
                    "Configure at most one.");
        }

        if (!guardrailClusterElements.isEmpty()) {
            List<Message> conversationHistory = chatMemoryResult
                .map(result -> loadConversationHistory(result.conversationHistoryReader(), conversationId, context))
                .orElse(List.of());

            for (ClusterElement clusterElement : guardrailClusterElements) {
                advisors.add(getGuardrailsAdvisor(connectionParameters, clusterElement, context, conversationHistory));
            }
        }

        // memory

        Optional<ClusterElementCallTarget> clusterElementCallTarget = ClusterElementCallTarget.of(context);

        Optional<ClusterElement> chatMemoryClusterElement = clusterElementMap.fetchClusterElement(CHAT_MEMORY);

        chatMemoryResult
            .map(result -> result.supportsToolMessagePersistence() ? (Advisor) result.advisor()
                : resumedTurn ? getResumedTurnChatMemoryAdvisor(result)
                    : new BlankReplySkippingChatMemoryAdvisor(result.advisor()))
            .map(advisor -> attributeFailures(advisor, chatMemoryClusterElement, clusterElementCallTarget))
            .ifPresent(advisors::add);

        // tool call

        boolean persistToolMessagesInLoop = chatMemoryResult
            .map(ChatMemoryFunction.Result::supportsToolMessagePersistence)
            .orElse(false);

        ToolCallingManager agentToolCallingManager = agentToolCallingManagerFactory.create(maxToolCalls);

        if (context instanceof ActionContextAware actionContextAware) {
            agentToolCallingManager = new SuspendableToolCallingManager(agentToolCallingManager, actionContextAware);
        }

        ToolCallingAdvisor toolCallingAdvisor = persistToolMessagesInLoop
            ? ToolCallingAdvisor.builder()
                .toolCallingManager(agentToolCallingManager)
                .disableInternalConversationHistory()
                .build()
            : ToolCallingAdvisor.builder()
                .toolCallingManager(agentToolCallingManager)
                .build();

        advisors.add(toolCallingAdvisor);

        List<ClusterElement> ragClusterElements = clusterElementMap.getClusterElements(RAG);

        List<Advisor> ragAdvisors = ragClusterElements.stream()
            .map(clusterElement -> getRagAdvisor(connectionParameters, clusterElement, context))
            .toList();

        Stream<Advisor> ragAdvisorStream = ragAdvisors.stream();

        boolean combinableRagAdvisors = ragAdvisorStream.allMatch(ragAdvisor -> ragAdvisor instanceof BaseAdvisor);

        if (ragAdvisors.size() > 1 && combinableRagAdvisors) {
            List<CombinedRagAdvisor.RagAdvisor> combinedRagAdvisors = new ArrayList<>();

            for (int i = 0; i < ragAdvisors.size(); i++) {
                combinedRagAdvisors.add(
                    new CombinedRagAdvisor.RagAdvisor(
                        (BaseAdvisor) ragAdvisors.get(i), hasQueryAugmenter(ragClusterElements.get(i)),
                        getFailureRecorder(ragClusterElements.get(i), clusterElementCallTarget)));
            }

            advisors.add(new CombinedRagAdvisor(combinedRagAdvisors));
        } else {
            for (int i = 0; i < ragAdvisors.size(); i++) {
                advisors.add(
                    attributeFailures(
                        ragAdvisors.get(i), Optional.of(ragClusterElements.get(i)), clusterElementCallTarget));
            }
        }

        advisors.add(new ContextLoggerAdvisor(context));

        return advisors;
    }

    private static boolean hasQueryAugmenter(ClusterElement ragClusterElement) {
        ClusterElementMap clusterElementMap = ClusterElementMap.of(ragClusterElement.getExtensions());

        Optional<ClusterElement> queryAugmenterClusterElement = clusterElementMap.fetchClusterElement(
            QueryAugmenterFunction.QUERY_AUGMENTER);

        return queryAugmenterClusterElement.isPresent();
    }

    private static Advisor attributeFailures(
        Advisor advisor, Optional<ClusterElement> clusterElement,
        Optional<ClusterElementCallTarget> clusterElementCallTarget) {

        if (clusterElement.isEmpty() || clusterElementCallTarget.isEmpty()) {
            return advisor;
        }

        ClusterElement element = clusterElement.get();

        return new ClusterElementFailureAttributingAdvisor(
            advisor, element.getWorkflowNodeName(), element.getComponentName(), clusterElementCallTarget.get());
    }

    private static Consumer<RuntimeException> getFailureRecorder(
        ClusterElement clusterElement, Optional<ClusterElementCallTarget> clusterElementCallTarget) {

        return exception -> clusterElementCallTarget.ifPresent(
            target -> ClusterElementFailureRecording.record(
                target, clusterElement.getWorkflowNodeName(), clusterElement.getComponentName(), exception));
    }

    private static Advisor getResumedTurnChatMemoryAdvisor(ChatMemoryFunction.Result chatMemoryResult) {
        return new ResumedTurnChatMemoryAdvisor(chatMemoryResult.advisor());
    }

    private static Parameters getConnectionParameters(
        Map<String, ComponentConnection> componentConnections, ClusterElement clusterElement) {

        ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

        return ParametersFactory.create(componentConnection);
    }

    private static Consumer<ChatClient.AdvisorSpec> getConversationAdvisor(@Nullable String conversationId) {
        return advisor -> {
            if (conversationId != null) {
                advisor.param(ChatMemory.CONVERSATION_ID, conversationId);
            }
        };
    }

    private Advisor getGuardrailsAdvisor(
        Map<String, ComponentConnection> componentConnections, ClusterElement clusterElement, ActionContext context,
        List<Message> conversationHistory) {

        GuardrailsFunction guardrailsFunction = clusterElementDefinitionService.getClusterElement(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());

        try {
            return guardrailsFunction.apply(
                ParametersFactory.create(clusterElement.getParameters()),
                getConnectionParameters(componentConnections, clusterElement),
                ParametersFactory.create(clusterElement.getExtensions()), componentConnections, context,
                conversationHistory, clusterElement.getWorkflowNodeName(), clusterElement.getComponentName());
        } catch (Exception e) {
            throw clusterElementInitializationException(clusterElement, "guardrails advisor", e, context);
        }
    }

    private Advisor getRagAdvisor(
        Map<String, ComponentConnection> componentConnections, ClusterElement clusterElement,
        ActionContext context) {

        RagFunction ragFunction = clusterElementDefinitionService.getClusterElement(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());

        try {
            return ragFunction.apply(
                ParametersFactory.create(clusterElement.getParameters()),
                getConnectionParameters(componentConnections, clusterElement),
                ParametersFactory.create(clusterElement.getExtensions()), componentConnections, context);
        } catch (Exception e) {
            throw clusterElementInitializationException(clusterElement, "RAG advisor", e, context);
        }
    }

    @SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
    private static String getSimulatedResult(
        String toolInput, Map<String, String> simulation, ChatModel chatModel, ActionContext context) {

        String responsePrompt = simulation.get(RESPONSE_PROMPT);
        String simulationModel = simulation.get(SIMULATION_MODEL);

        try {
            ChatClient simulationClient = ChatClient.builder(chatModel)
                .defaultAdvisors(new TextGenerationFirstAdvisor())
                .build();

            String prompt =
                "Given this tool call input: %s\n\nGenerate a realistic response following these instructions: %s"
                    .formatted(toolInput, responsePrompt);

            ChatClient.ChatClientRequestSpec requestSpec = simulationClient.prompt()
                .user(prompt);

            if (simulationModel != null && !simulationModel.isEmpty()) {
                requestSpec = requestSpec.options(
                    ChatOptions.builder()
                        .model(simulationModel));
            }

            String generatedResponse = requestSpec.call()
                .content();

            return generatedResponse != null ? generatedResponse : TOOL_SIMULATION_UNAVAILABLE;
        } catch (Exception exception) {
            throwIfInterrupted(exception, "The agent was stopped while it was simulating a tool.");

            context.log(log -> log.warn("Failed to generate simulated response", exception));

            return TOOL_SIMULATION_UNAVAILABLE;
        }
    }

    static List<ToolCallback> concatToolCallbacks(
        List<? extends ToolCallback> toolCallbacks, Optional<ChatMemoryFunction.Result> chatMemoryResult,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContext context) {

        List<ToolCallback> combinedToolCallbacks = new ArrayList<>(toolCallbacks);

        List<ToolCallback> chatMemoryToolCallbacks = chatMemoryResult
            .map(ChatMemoryFunction.Result::toolCallbacks)
            .orElse(List.of());

        for (ToolCallback chatMemoryToolCallback : chatMemoryToolCallbacks) {
            combinedToolCallbacks.add(
                toolExecutionListener == null
                    ? chatMemoryToolCallback
                    : createObservableToolCallback(
                        chatMemoryToolCallback, new AtomicReference<>(), toolExecutionListener, context));
        }

        return combinedToolCallbacks;
    }

    private List<ToolCallback> getToolCallbacks(
        ClusterElementMap clusterElementMap, Map<String, ComponentConnection> connectionParameters,
        @Nullable ToolExecutionListener toolExecutionListener,
        @Nullable Map<String, Map<String, String>> toolSimulations, ChatModel chatModel,
        @Nullable String conversationId, boolean suspendable, ActionContext context) {

        AtomicReference<@Nullable AgentThinking> thinkingReference = new AtomicReference<>();
        List<ToolCallback> toolCallbacks = new ArrayList<>();
        Map<String, String> toolWorkflowNodeNames = new HashMap<>();

        for (ClusterElement clusterElement : toolClusterElements) {
            List<ToolCallback> clusterElementCallbacks = suspendable
                ? clusterElementToolCallbacks.build(
                    clusterElement, connectionParameters, getSubagentConversationId(clusterElement, conversationId),
                    context)
                : clusterElementToolCallbacks.buildNonSuspending(clusterElement, connectionParameters, context);

            for (ToolCallback clusterElementCallback : clusterElementCallbacks) {
                AttributedToolCallback attributedToolCallback = findDelegate(
                    clusterElementCallback, AttributedToolCallback.class);

                ToolCallback toolCallback = clusterElementCallback;

                if (toolSimulations != null && !toolSimulations.isEmpty()) {
                    toolCallback = createSimulationAwareToolCallback(toolCallback, toolSimulations, chatModel, context);
                }

                String workflowNodeName = attributedToolCallback == null
                    ? clusterElement.getWorkflowNodeName() : attributedToolCallback.getWorkflowNodeName();
                String componentName = attributedToolCallback == null
                    ? clusterElement.getComponentName() : attributedToolCallback.getComponentName();

                toolCallbacks.addAll(
                    observeToolCallback(
                        toolCallback, workflowNodeName, componentName, thinkingReference, toolExecutionListener,
                        context));

                GatedToolCallback gatedToolCallback = findDelegate(clusterElementCallback, GatedToolCallback.class);

                toolWorkflowNodeNames.put(
                    getToolName(clusterElementCallback),
                    gatedToolCallback == null ? workflowNodeName : gatedToolCallback.getGatedWorkflowNodeName());
            }
        }

        for (Map.Entry<String, String> entry : suspendedToolWorkflowNodeNames.entrySet()) {
            if (toolWorkflowNodeNames.containsKey(entry.getKey())) {
                continue;
            }

            Optional<ToolCallback> disabledToolCallbackOptional = clusterElementToolCallbacks.fetchDisabledToolCallback(
                clusterElementMap.getClusterElements(BaseToolFunction.TOOLS), entry.getValue(), entry.getKey());

            if (disabledToolCallbackOptional.isEmpty()) {
                continue;
            }

            ToolCallback disabledToolCallback = disabledToolCallbackOptional.get();

            AttributedToolCallback attributedToolCallback = Objects.requireNonNull(
                findDelegate(disabledToolCallback, AttributedToolCallback.class));

            toolCallbacks.addAll(
                observeToolCallback(
                    disabledToolCallback, attributedToolCallback.getWorkflowNodeName(),
                    attributedToolCallback.getComponentName(), thinkingReference, toolExecutionListener, context));

            toolWorkflowNodeNames.put(entry.getKey(), entry.getValue());
        }

        if (toolExecutionListener == null) {
            return toolCallbacks.stream()
                .map(toolCallback -> createWorkflowNodeToolCallback(toolCallback, toolWorkflowNodeNames, context))
                .toList();
        }

        AugmentedToolCallbackProvider<AgentThinking> augmentedToolCallbackProvider =
            AugmentedToolCallbackProvider.<AgentThinking>builder()
                .delegate(() -> toolCallbacks.toArray(ToolCallback[]::new))
                .argumentType(AgentThinking.class)
                .argumentConsumer(event -> thinkingReference.set(event.arguments()))
                .removeExtraArgumentsAfterProcessing(true)
                .build();

        return Arrays.stream(augmentedToolCallbackProvider.getToolCallbacks())
            .map(toolCallback -> createWorkflowNodeToolCallback(toolCallback, toolWorkflowNodeNames, context))
            .toList();
    }

    private static List<ToolCallback> observeToolCallback(
        ToolCallback delegate, String workflowNodeName, String componentName,
        AtomicReference<@Nullable AgentThinking> thinkingReference,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContext context) {

        ToolCallback toolCallback = createToolCallRecordingToolCallback(delegate);

        if (toolExecutionListener != null) {
            toolCallback = createObservableToolCallback(
                toolCallback, thinkingReference, toolExecutionListener, context);
        }

        return ClusterElementCallObservingToolCallback.wrap(
            List.of(toolCallback), workflowNodeName, componentName, context);
    }

    private static String getToolName(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return toolDefinition.name();
    }

    private static ToolCallback createWorkflowNodeToolCallback(
        ToolCallback delegate, Map<String, String> toolWorkflowNodeNames, ActionContext context) {

        String workflowNodeName = Objects.requireNonNull(toolWorkflowNodeNames.get(getToolName(delegate)));

        return new WorkflowNodeToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return delegate.getToolDefinition();
            }

            @Override
            public ToolMetadata getToolMetadata() {
                return delegate.getToolMetadata();
            }

            @Override
            public String getWorkflowNodeName() {
                return workflowNodeName;
            }

            @Override
            public String call(String toolInput) {
                return handleToolSuspensionFailure(delegate, () -> delegate.call(toolInput), context);
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                return handleToolSuspensionFailure(delegate, () -> delegate.call(toolInput, toolContext), context);
            }
        };
    }

    private static void logToolFailure(
        String toolName, Map<String, Object> inputs, RuntimeException exception, ActionContext context) {

        Map<String, @Nullable Object> toolFailureLogEntry = new LinkedHashMap<>();

        toolFailureLogEntry.put("error", exception.getMessage());
        toolFailureLogEntry.put("inputs", inputs);
        toolFailureLogEntry.put("toolName", toolName);

        context.log(log -> log.error(JsonUtils.write(toolFailureLogEntry), exception));
    }

    private static String handleToolSuspensionFailure(
        ToolCallback delegate, Supplier<String> toolCall, ActionContext context) {

        try {
            return toolCall.get();
        } catch (RuntimeException exception) {
            Throwable cause = exception;

            while (cause != null) {
                if (cause instanceof ToolSuspensionException toolSuspensionException) {
                    if (context instanceof ActionContextAware) {
                        throw toolSuspensionException;
                    }

                    return refuseApproval(delegate, toolSuspensionException, context);
                }

                cause = cause.getCause();
            }

            throw exception;
        }
    }

    private static String refuseApproval(
        ToolCallback toolCallback, ToolSuspensionException toolSuspensionException, ActionContext context) {

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        String toolName = toolDefinition.name();

        log.warn("Tool '{}' of a nested agent could not ask for an approval", toolName, toolSuspensionException);

        Map<String, String> toolFailureLogEntry = new LinkedHashMap<>();

        toolFailureLogEntry.put("error", NESTED_AGENT_APPROVAL_REASON);
        toolFailureLogEntry.put("toolName", toolName);

        context.log(contextLog -> contextLog.error(JsonUtils.write(toolFailureLogEntry)));

        return JsonUtils.write(ComponentRuleEnforcerUtils.toDenial(NESTED_AGENT_APPROVAL_REASON));
    }

    private static List<Message> loadConversationHistory(
        ConversationHistoryReader conversationHistoryReader, @Nullable String conversationId,
        ActionContext context) {

        if (conversationId == null) {
            return List.of();
        }

        List<Message> messages;

        try {
            messages = conversationHistoryReader.read(conversationId);
        } catch (RuntimeException exception) {
            String message = "Failed to load conversation history for guardrails, conversationId=" + conversationId;

            context.log(log -> log.error(message, exception));

            throw new IllegalStateException(message, exception);
        }

        int size = messages.size();

        return size <= 3 ? List.copyOf(messages) : List.copyOf(messages.subList(size - 3, size));
    }

    static String resolveConversationId(
        Parameters inputParameters, ClusterElement chatMemoryClusterElement, ActionContext context) {

        String subagentConversationId = inputParameters.getString(SUBAGENT_CONVERSATION_ID);

        if (subagentConversationId != null && !subagentConversationId.isBlank()) {
            return subagentConversationId;
        }

        Parameters chatMemoryParameters = ParametersFactory.create(chatMemoryClusterElement.getParameters());

        String conversationId = chatMemoryParameters.getString("conversationId");

        if (conversationId == null) {
            conversationId = String.valueOf(UUID.randomUUID());
        }

        String conversationScope = chatMemoryParameters.getString(CONVERSATION_SCOPE);

        if (StringUtils.isBlank(conversationScope)) {
            return conversationId;
        }

        return getScopedConversationId(conversationScope, conversationId, (ActionContextAware) context);
    }

    private static String getScopedConversationId(
        String conversationScope, String conversationId, ActionContextAware actionContextAware) {

        String prefix = "%s:%s:%s:".formatted(
            conversationScope, actionContextAware.getEnvironmentId(),
            actionContextAware.isEditorEnvironment() ? "test" : "live");

        String scopedConversationId = prefix + conversationId;

        if (scopedConversationId.length() <= MAX_CONVERSATION_ID_LENGTH) {
            return scopedConversationId;
        }

        return prefix + UUID.nameUUIDFromBytes(conversationId.getBytes(StandardCharsets.UTF_8));
    }

    private static @Nullable String getSubagentConversationId(
        ClusterElement clusterElement, @Nullable String parentConversationId) {

        if (parentConversationId == null || !AI_AGENT.equals(clusterElement.getComponentName()) ||
            !AI_AGENT.equals(clusterElement.getClusterElementName())) {

            return null;
        }

        return parentConversationId + ":" + clusterElement.getWorkflowNodeName();
    }

    private record AgentTool(ClusterElement clusterElement, ToolCallback toolCallback) {
    }
}
