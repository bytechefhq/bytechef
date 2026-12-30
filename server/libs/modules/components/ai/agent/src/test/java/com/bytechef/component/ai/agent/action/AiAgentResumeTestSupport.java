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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.agent.tool.AgentToolCallingManagerFactory;
import com.bytechef.component.ai.agent.tool.AgentToolCallingManagerFactoryImpl;
import com.bytechef.component.ai.llm.ChatModel.Format;
import com.bytechef.component.ai.llm.ChatModel.ResponseFormat;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import io.micrometer.observation.ObservationRegistry;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.ai.tool.resolution.DelegatingToolCallbackResolver;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
final class AiAgentResumeTestSupport {

    static final String COMPONENT_DISABLED_MESSAGE =
        "Component 'testComponent' is disabled by an administrator and cannot be executed.";
    static final String CONVERSATION_ID = "conversation_1";
    static final String FAILING_TOOL_NAME = "failingApproval";
    static final String LOOK_UP_TOOL_NAME = "lookUp";
    static final String LOOK_UP_TOOL_RESULT = "looked up";
    static final String SUSPEND_THEN_FAIL_TOOL_NAME = "suspendThenFail";
    static final String SUSPENDING_TOOL_NAME = "requestApproval";
    static final String USER_PROMPT = "please get approval";

    private AiAgentResumeTestSupport() {
    }

    static AgentToolCallingManagerFactory createToolCallingManagerFactory() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        ToolCallbackResolver toolCallbackResolver = new DelegatingToolCallbackResolver(List.of());

        beanFactory.registerSingleton("toolCallbackResolver", toolCallbackResolver);

        return new AgentToolCallingManagerFactoryImpl(
            DefaultToolCallingManager.builder()
                .toolCallbackResolver(toolCallbackResolver)
                .build(),
            beanFactory.getBeanProvider(ObservationRegistry.class),
            beanFactory.getBeanProvider(ToolCallingObservationConvention.class),
            beanFactory.getBeanProvider(ToolCallbackResolver.class),
            beanFactory.getBeanProvider(ToolExecutionExceptionProcessor.class));
    }

    static ChatModel createChatModel(List<Prompt> prompts, Function<Integer, ChatResponse> responseFunction) {
        return new ChatModel() {

            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);

                return responseFunction.apply(prompts.size());
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                prompts.add(prompt);

                return Flux.just(responseFunction.apply(prompts.size()));
            }

            @Override
            public ToolCallingChatOptions getOptions() {
                return ToolCallingChatOptions.builder()
                    .build();
            }
        };
    }

    @SuppressWarnings("PMD.SignatureDeclareThrowsException")
    static ClusterElementDefinitionService createClusterElementDefinitionService(
        ChatModel chatModel, ChatMemoryFunction.@Nullable Result chatMemoryResult) throws Exception {

        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModelFunction modelFunction = mock(ModelFunction.class);

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testModel"))).thenReturn(modelFunction);
        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> {
            boolean responseFormatRequired = invocation.getArgument(2);

            if (responseFormatRequired) {
                Parameters inputParameters = invocation.getArgument(0);

                inputParameters.getRequiredFromPath("response.responseFormat", ResponseFormat.class);
            }

            return chatModel;
        });

        ToolCallbackProvider toolCallbackProvider = createToolCallbackProvider();

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> toolCallbackProvider;

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testTools"))).thenReturn(toolCallbackProviderFunction);

        if (chatMemoryResult != null) {
            ChatMemoryFunction chatMemoryFunction =
                (inputParameters, connectionParameters, extensions, componentConnections) -> chatMemoryResult;

            when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
                eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);
        }

        return clusterElementDefinitionService;
    }

    static void disableTestTools(ClusterElementDefinitionService clusterElementDefinitionService) {
        doThrow(new ComponentDisabledException(COMPONENT_DISABLED_MESSAGE, mock(ErrorType.class)))
            .when(clusterElementDefinitionService)
            .checkToolEnabled("testComponent", 1, "testTools");
    }

    static Parameters createInputParameters(String responseFormat) {
        Map<String, Object> response = new HashMap<>();

        response.put("responseFormat", responseFormat);

        if ("JSON".equals(responseFormat)) {
            response.put("responseSchema", "{\"type\":\"object\",\"properties\":{\"answer\":{\"type\":\"string\"}}}");
        }

        return MockParametersFactory.create(
            Map.of(
                "format", Format.SIMPLE.name(),
                "userPrompt", USER_PROMPT,
                "response", response));
    }

    static Parameters createInputParametersWithoutResponse() {
        return MockParametersFactory.create(Map.of("format", Format.SIMPLE.name(), "userPrompt", USER_PROMPT));
    }

    static Parameters createExtensions(boolean withChatMemory) {
        return createExtensions(withChatMemory, false);
    }

    static Parameters createExtensions(boolean withChatMemory, boolean withGuardrail) {
        return createExtensions(withChatMemory, withGuardrail, false);
    }

    static Parameters createExtensions(boolean withChatMemory, boolean withGuardrail, boolean withRag) {
        Map<String, Object> modelElementMap = new HashMap<>();

        modelElementMap.put("name", "model_1");
        modelElementMap.put("type", "testComponent/v1/testModel");
        modelElementMap.put("parameters", Map.of("model", "gpt-4o"));

        Map<String, Object> toolElementMap = new HashMap<>();

        toolElementMap.put("name", "tool_1");
        toolElementMap.put("type", "testComponent/v1/testTools");
        toolElementMap.put("parameters", Map.of());

        Map<String, Object> clusterElements = new HashMap<>();

        clusterElements.put("model", modelElementMap);
        clusterElements.put("tools", List.of(toolElementMap));

        if (withChatMemory) {
            Map<String, Object> chatMemoryElementMap = new HashMap<>();

            chatMemoryElementMap.put("name", "chatMemory_1");
            chatMemoryElementMap.put("type", "testComponent/v1/testChatMemory");
            chatMemoryElementMap.put("parameters", Map.of("conversationId", CONVERSATION_ID));

            clusterElements.put("chatMemory", chatMemoryElementMap);
        }

        if (withGuardrail) {
            Map<String, Object> guardrailElementMap = new HashMap<>();

            guardrailElementMap.put("name", "guardrail_1");
            guardrailElementMap.put("type", "testComponent/v1/testGuardrail");
            guardrailElementMap.put("parameters", Map.of());

            clusterElements.put("guardrails", List.of(guardrailElementMap));
        }

        if (withRag) {
            Map<String, Object> ragElementMap = new HashMap<>();

            ragElementMap.put("name", "rag_1");
            ragElementMap.put("type", "testComponent/v1/testRag");
            ragElementMap.put("parameters", Map.of());

            clusterElements.put("rag", ragElementMap);
        }

        return MockParametersFactory.create(Map.of("clusterElements", clusterElements));
    }

    static Map<String, ComponentConnection> createConnectionParameters() {
        Map<String, ComponentConnection> connectionParameters = new HashMap<>();

        connectionParameters.put("model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));
        connectionParameters.put("tool_1", new ComponentConnection("testComponent", 1, 2L, Map.of(), null));
        connectionParameters.put("chatMemory_1", new ComponentConnection("testComponent", 1, 3L, Map.of(), null));
        connectionParameters.put("rag_1", new ComponentConnection("testComponent", 1, 4L, Map.of(), null));

        return connectionParameters;
    }

    static ActionContextAware createActionContext(AtomicReference<ActionContext.Suspend> suspendReference) {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContext)
            .suspend(any());

        when(actionContext.getSuspend()).thenAnswer(invocation -> suspendReference.get());

        return actionContext;
    }

    @SuppressWarnings("unchecked")
    static void mockJson(ActionContext actionContext) {
        Context.Json json = mock(Context.Json.class);

        when(json.readMap(anyString(), eq(Object.class))).thenAnswer(
            invocation -> new HashMap<>(JsonUtils.readMap((String) invocation.getArgument(0), Object.class)));
        when(json.read(anyString(), any(TypeReference.class))).thenAnswer(
            invocation -> JsonUtils.read((String) invocation.getArgument(0)));
        when(json.write(any())).thenAnswer(invocation -> JsonUtils.write(invocation.getArgument(0)));
        when(actionContext.json(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.Json, Object> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(json);
        });
    }

    static Parameters toPersistedContinueParameters(ActionContext.Suspend suspend) {
        Map<String, ?> persistedContinueParameters = JsonUtils.readMap(JsonUtils.write(suspend.continueParameters()));

        return ParametersFactory.create(persistedContinueParameters);
    }

    static Parameters toPersistedGatedToolContinueParameters(ActionContext.Suspend suspend, String gatedToolName) {
        Map<String, Object> persistedContinueParameters = new HashMap<>(
            JsonUtils.readMap(JsonUtils.write(suspend.continueParameters())));

        persistedContinueParameters.put(ToolSuspendConstants.GATED_TOOL_NAME, gatedToolName);
        persistedContinueParameters.put(ToolSuspendConstants.GATED_TOOL_INPUT, "{}");

        return ParametersFactory.create(persistedContinueParameters);
    }

    static ChatResponse toolCallResponse(String toolName, String... toolCallIds) {
        List<AssistantMessage.ToolCall> toolCalls = Arrays.stream(toolCallIds)
            .map(toolCallId -> new AssistantMessage.ToolCall(toolCallId, "function", toolName, "{}"))
            .toList();

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(toolCalls)
            .build();

        return ChatResponse.builder()
            .generations(List.of(new Generation(assistantMessage)))
            .build();
    }

    static ChatResponse toolCallResponse(AssistantMessage.ToolCall... toolCalls) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(toolCalls))
            .build();

        return ChatResponse.builder()
            .generations(List.of(new Generation(assistantMessage)))
            .build();
    }

    static AssistantMessage.ToolCall toolCall(String toolName, String toolCallId) {
        return new AssistantMessage.ToolCall(toolCallId, "function", toolName, "{}");
    }

    static ChatResponse textResponse(String text) {
        return ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage(text))))
            .build();
    }

    static @Nullable ToolResponseMessage findLastToolResponseMessage(List<Message> messages) {
        ToolResponseMessage lastToolResponseMessage = null;

        for (Message message : messages) {
            if (message instanceof ToolResponseMessage toolResponseMessage) {
                lastToolResponseMessage = toolResponseMessage;
            }
        }

        return lastToolResponseMessage;
    }

    private static ToolCallbackProvider createToolCallbackProvider() {
        ToolDefinition suspendingToolDefinition = createToolDefinition(SUSPENDING_TOOL_NAME);

        ToolCallback suspendingToolCallback = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return suspendingToolDefinition;
            }

            @Override
            public String call(String toolInput) {
                throw new UnsupportedOperationException("must be called with ToolContext");
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                if (toolContext == null) {
                    throw new UnsupportedOperationException("must be called with ToolContext");
                }

                AiAgentToolContext aiAgentToolContext = Objects.requireNonNull(AiAgentToolContext.fetch(toolContext));

                ActionContext actionContext = aiAgentToolContext.actionContext();

                actionContext.suspend(
                    new ActionContext.Suspend(
                        new HashMap<>(), Instant.now()
                            .plusSeconds(60)));

                return ToolSuspension.suspendedToolResult(actionContext);
            }
        };

        ToolDefinition lookUpToolDefinition = createToolDefinition(LOOK_UP_TOOL_NAME);

        ToolCallback lookUpToolCallback = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return lookUpToolDefinition;
            }

            @Override
            public String call(String toolInput) {
                return LOOK_UP_TOOL_RESULT;
            }
        };

        ToolDefinition failingToolDefinition = createToolDefinition(FAILING_TOOL_NAME);

        ToolCallback failingToolCallback = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return failingToolDefinition;
            }

            @Override
            public String call(String toolInput) {
                throw new ToolExecutionException(
                    failingToolDefinition,
                    new ToolSuspensionException(
                        "The approval request could not be sent", new IllegalStateException("mail server down")));
            }
        };

        ToolDefinition suspendThenFailToolDefinition = createToolDefinition(SUSPEND_THEN_FAIL_TOOL_NAME);

        ToolCallback suspendThenFailToolCallback = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return suspendThenFailToolDefinition;
            }

            @Override
            public String call(String toolInput) {
                throw new UnsupportedOperationException("must be called with ToolContext");
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                if (toolContext == null) {
                    throw new UnsupportedOperationException("must be called with ToolContext");
                }

                AiAgentToolContext aiAgentToolContext = Objects.requireNonNull(AiAgentToolContext.fetch(toolContext));

                ActionContext actionContext = aiAgentToolContext.actionContext();

                actionContext.suspend(
                    new ActionContext.Suspend(
                        new HashMap<>(), Instant.now()
                            .plusSeconds(60)));

                throw new IllegalStateException("The notification could not be sent");
            }
        };

        return () -> new ToolCallback[] {
            suspendingToolCallback, lookUpToolCallback, failingToolCallback, suspendThenFailToolCallback
        };
    }

    private static ToolDefinition createToolDefinition(String name) {
        return DefaultToolDefinition.builder()
            .name(name)
            .description(name + " tool")
            .inputSchema("{\"type\":\"object\",\"properties\":{}}")
            .build();
    }

    static String getLastToolResult(ScriptedToolCallChatModel chatModel) {
        List<Prompt> prompts = chatModel.getPrompts();

        assertThat(prompts).hasSize(2);

        List<ToolResponseMessage.ToolResponse> toolResponses = getLastToolResponses(prompts.getLast());

        assertThat(toolResponses).hasSize(1);

        ToolResponseMessage.ToolResponse toolResponse = toolResponses.getFirst();

        return toolResponse.responseData();
    }

    static List<ToolResponseMessage.ToolResponse> getLastToolResponses(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.getLast();

        return toolResponseMessage.getResponses();
    }

    static @Nullable String getText(ChatResponse chatResponse) {
        Generation generation = Objects.requireNonNull(chatResponse.getResult());

        AssistantMessage assistantMessage = generation.getOutput();

        return assistantMessage.getText();
    }

    static ClusterElementCallRecord findRecord(List<ClusterElementCallRecord> records, String id) {
        for (ClusterElementCallRecord record : records) {
            if (id.equals(record.id())) {
                return record;
            }
        }

        throw new AssertionError("No call record with id " + id);
    }
}
