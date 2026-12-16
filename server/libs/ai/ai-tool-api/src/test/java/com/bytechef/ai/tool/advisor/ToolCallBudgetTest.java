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

package com.bytechef.ai.tool.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.tool.SubAgentToolCallLimitException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ToolCallBudgetTest {

    @Test
    void testAThirdIdenticalCallInATurnEndsTheTurnWithAnExplanation() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);
        ToolCallingManager guard = ToolCallBudget.guard(delegate);

        List<Message> instructions = turnWithCalls("listProjects", "{\"workspaceId\": 1}", 2);

        assertThatThrownBy(
            () -> guard.executeToolCalls(
                new Prompt(instructions), toolCallResponse("listProjects", "{\"workspaceId\":1}")))
                    .isInstanceOfSatisfying(ToolCallLimitExceededException.class, exception -> {
                        Generation generation = exception.buildGeneration();

                        AssistantMessage output = generation.getOutput();

                        assertThat(output.getText()).contains("listProjects", "same arguments in 3 replies");
                    });

        verify(delegate, never()).executeToolCalls(any(), any());
    }

    @Test
    void testCallsWithTheSameArgumentsInAnotherKeyOrderCountAsIdentical() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);
        ToolCallingManager guard = ToolCallBudget.guard(delegate);

        List<Message> instructions = turnWithCalls("listWorkflows", "{\"projectId\": 1, \"query\": \"a\"}", 2);

        assertThatThrownBy(
            () -> guard.executeToolCalls(
                new Prompt(instructions), toolCallResponse("listWorkflows", "{\"query\":\"a\",\"projectId\":1}")))
                    .isInstanceOf(ToolCallLimitExceededException.class);

        verify(delegate, never()).executeToolCalls(any(), any());
    }

    @Test
    void testASecondIdenticalCallStillRuns() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);
        ToolExecutionResult toolExecutionResult = ToolExecutionResult.builder()
            .conversationHistory(List.of())
            .build();

        when(delegate.executeToolCalls(any(), any())).thenReturn(toolExecutionResult);

        ToolCallingManager guard = ToolCallBudget.guard(delegate);

        ToolExecutionResult result = guard.executeToolCalls(
            new Prompt(turnWithCalls("listProjects", "{}", 1)), toolCallResponse("listProjects", "{}"));

        assertThat(result).isSameAs(toolExecutionResult);
    }

    @Test
    void testIdenticalCallsInOneReplyCountOnce() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);
        ToolExecutionResult toolExecutionResult = ToolExecutionResult.builder()
            .conversationHistory(List.of())
            .build();

        when(delegate.executeToolCalls(any(), any())).thenReturn(toolExecutionResult);

        ToolCallingManager guard = ToolCallBudget.guard(delegate);

        List<Message> instructions = new ArrayList<>();

        instructions.add(new UserMessage("Do it"));

        ChatResponse chatResponse = repeatedToolCallResponse("listProjects", "{}", 3);

        ToolExecutionResult firstResult = guard.executeToolCalls(new Prompt(instructions), chatResponse);

        for (Generation generation : chatResponse.getResults()) {
            instructions.add(generation.getOutput());
        }

        ToolExecutionResult secondResult = guard.executeToolCalls(new Prompt(instructions), chatResponse);

        assertThat(firstResult).isSameAs(toolExecutionResult);
        assertThat(secondResult).isSameAs(toolExecutionResult);
    }

    @Test
    void testCallsWithOtherArgumentsOrFromEarlierTurnsDoNotCount() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);
        ToolExecutionResult toolExecutionResult = ToolExecutionResult.builder()
            .conversationHistory(List.of())
            .build();

        when(delegate.executeToolCalls(any(), any())).thenReturn(toolExecutionResult);

        ToolCallingManager guard = ToolCallBudget.guard(delegate);

        List<Message> instructions = new ArrayList<>(turnWithCalls("getProject", "{\"id\":1}", 3));

        instructions.addAll(turnWithCalls("getProject", "{\"id\":2}", 2));

        ToolExecutionResult result = guard.executeToolCalls(
            new Prompt(instructions), toolCallResponse("getProject", "{\"id\":1}"));

        assertThat(result).isSameAs(toolExecutionResult);
    }

    @Test
    void testTheLimitedManagerStopsATurnAfterTheToolCallBudget() {
        ToolCallingManager manager = ToolCallBudget.limit(ToolCallingManager.builder())
            .build();

        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("searchTools")
                .description("Search tools")
                .inputSchema("{}")
                .build());

        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
            .toolCallbacks(List.of(toolCallback))
            .build();

        List<Message> instructions = new ArrayList<>();

        instructions.add(new UserMessage("Build a workflow"));

        for (int index = 0; index < ToolCallBudget.MAX_CALLS_PER_TOOL; index++) {
            addRound(instructions, "searchTools", "{\"query\":\"q" + index + "\"}", "call-" + index);
        }

        assertThatThrownBy(
            () -> manager.executeToolCalls(
                new Prompt(instructions, chatOptions), toolCallResponse("searchTools", "{\"query\":\"next\"}")))
                    .isInstanceOf(ToolCallLimitExceededException.class);
    }

    @Test
    void testTheLimitedManagerLetsABuildMakeFortyCallsInATurn() {
        ToolCallingManager manager = ToolCallBudget.limit(ToolCallingManager.builder())
            .build();

        List<String> toolNames = List.of(
            "searchTasks", "getTaskDefinition", "getTaskProperties", "searchClusterElements", "getClusterElement",
            "getTaskOutputProperty", "lookupPropertyOptions");

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (String toolName : toolNames) {
            ToolCallback toolCallback = mock(ToolCallback.class);

            when(toolCallback.getToolDefinition()).thenReturn(
                ToolDefinition.builder()
                    .name(toolName)
                    .description("Look something up")
                    .inputSchema("{}")
                    .build());
            when(toolCallback.getToolMetadata()).thenReturn(ToolMetadata.builder()
                .build());
            when(toolCallback.call(anyString(), any())).thenReturn("{\"found\":true}");

            toolCallbacks.add(toolCallback);
        }

        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
            .toolCallbacks(toolCallbacks)
            .build();

        List<Message> instructions = new ArrayList<>();

        instructions.add(new UserMessage("Build an agent with a model, memory, five tools and a guardrail"));

        for (int index = 0; index < 39; index++) {
            addRound(
                instructions, toolNames.get(index % toolNames.size()), "{\"position\":" + index + "}",
                "call-" + index);
        }

        ToolExecutionResult toolExecutionResult = manager.executeToolCalls(
            new Prompt(instructions, chatOptions), toolCallResponse("lookupPropertyOptions", "{\"position\":39}"));

        assertThat(toolExecutionResult.conversationHistory()).isNotEmpty();

        addRound(instructions, "lookupPropertyOptions", "{\"position\":39}", "call-39");

        assertThatThrownBy(
            () -> manager.executeToolCalls(
                new Prompt(instructions, chatOptions), toolCallResponse("getTaskOutputProperty", "{\"position\":40}")))
                    .isInstanceOf(ToolCallLimitExceededException.class)
                    .hasMessageContaining("Total tool call limit (40)");
    }

    @ParameterizedTest
    @FieldSource("com.bytechef.ai.tool.advisor.ToolCallBudget#AI_AGENT_ELEMENT_TOOL_NAMES")
    void testTheLimitedManagerLetsAnAgentBuilderChangeMoreElementsThanTheToolCallBudget(String toolName) {
        assertToolMayBeCalledMoreOften(toolName, ToolCallBudget.MAX_CALLS_PER_AI_AGENT_ELEMENT_TOOL);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "getClusterElement", "getTaskDefinition", "searchClusterElements"
    })
    void testTheLimitedManagerLetsAWorkflowBuilderLookUpMoreDefinitionsThanTheToolCallBudget(String toolName) {
        assertToolMayBeCalledMoreOften(toolName, 16);
    }

    private static void assertToolMayBeCalledMoreOften(String toolName, int maxCalls) {
        ToolCallingManager manager = ToolCallBudget.limit(ToolCallingManager.builder())
            .build();

        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(toolName)
                .description("Work with an element")
                .inputSchema("{}")
                .build());
        when(toolCallback.getToolMetadata()).thenReturn(ToolMetadata.builder()
            .build());
        when(toolCallback.call(anyString(), any())).thenReturn("{\"created\":true}");

        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
            .toolCallbacks(List.of(toolCallback))
            .build();

        List<Message> instructions = new ArrayList<>();

        instructions.add(new UserMessage("Build an agent"));

        for (int index = 0; index < ToolCallBudget.MAX_CALLS_PER_TOOL; index++) {
            addRound(instructions, toolName, "{\"position\":" + index + "}", "call-" + index);
        }

        ToolExecutionResult toolExecutionResult = manager.executeToolCalls(
            new Prompt(instructions, chatOptions), toolCallResponse(toolName, "{\"position\":99}"));

        assertThat(toolExecutionResult.conversationHistory()).isNotEmpty();

        for (int index = ToolCallBudget.MAX_CALLS_PER_TOOL; index < maxCalls; index++) {
            addRound(instructions, toolName, "{\"position\":" + index + "}", "call-" + index);
        }

        assertThatThrownBy(
            () -> manager.executeToolCalls(
                new Prompt(instructions, chatOptions), toolCallResponse(toolName, "{\"position\":99}")))
                    .isInstanceOf(ToolCallLimitExceededException.class);
    }

    @Test
    void testAChatClientFromTheBuilderFailsWhenTheModelReachesAToolCallLimit() {
        AtomicInteger modelCalls = new AtomicInteger();
        AtomicInteger toolCalls = new AtomicInteger();

        ChatModel chatModel = new ChatModel() {

            @Override
            public ChatResponse call(Prompt prompt) {
                modelCalls.incrementAndGet();

                return toolCallResponse("listProjects", "{\"workspaceId\":1}");
            }

            @Override
            public ChatOptions getOptions() {
                return ToolCallingChatOptions.builder()
                    .build();
            }
        };

        ToolCallback toolCallback = FunctionToolCallback.<Map<String, Object>, String>builder(
            "listProjects", (input, toolContext) -> {
                toolCalls.incrementAndGet();

                return "[]";
            })
            .description("List projects")
            .inputType(Map.class)
            .build();

        ChatClient chatClient = ToolCallBudget.chatClientBuilder(chatModel)
            .defaultTools(toolCallback)
            .build();

        assertThatThrownBy(
            () -> chatClient.prompt("List my projects")
                .call()
                .content())
                    .isInstanceOf(SubAgentToolCallLimitException.class);

        assertThat(modelCalls).hasValue(ToolCallBudget.MAX_IDENTICAL_CALLS + 1);
        assertThat(toolCalls).hasValue(ToolCallBudget.MAX_IDENTICAL_CALLS);
    }

    @Test
    void testChatClientReturnsTheAnswerThatFollowsTheModelsThinking() {
        ChatModel chatModel = mock(ChatModel.class);

        Generation thinkingGeneration = new Generation(
            AssistantMessage.builder()
                .content("")
                .properties(Map.of("signature", "Eu0LCpABCBIYAipA"))
                .build());
        Generation answerGeneration = new Generation(new AssistantMessage("It creates tickets."));

        when(chatModel.getOptions()).thenReturn(ChatOptions.builder()
            .build());
        when(chatModel.call(any(Prompt.class)))
            .thenReturn(new ChatResponse(List.of(thinkingGeneration, answerGeneration)));

        ChatClient chatClient = ToolCallBudget.chatClientBuilder(chatModel)
            .build();

        String content = chatClient.prompt("Explain the component")
            .call()
            .content();

        assertThat(content).isEqualTo("It creates tickets.");
    }

    private static List<Message> turnWithCalls(String toolName, String arguments, int count) {
        List<Message> instructions = new ArrayList<>();

        instructions.add(new UserMessage("Do it"));

        for (int index = 0; index < count; index++) {
            addRound(instructions, toolName, arguments, toolName + "-" + index);
        }

        return instructions;
    }

    private static void addRound(List<Message> instructions, String toolName, String arguments, String callId) {
        instructions.add(
            AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall(callId, "function", toolName, arguments)))
                .build());
        instructions.add(
            ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(callId, toolName, "[]")))
                .build());
    }

    private static ChatResponse toolCallResponse(String toolName, String arguments) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("next-call", "function", toolName, arguments)))
            .build();

        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }

    private static ChatResponse repeatedToolCallResponse(String toolName, String arguments, int count) {
        List<AssistantMessage.ToolCall> toolCalls = new ArrayList<>();

        for (int index = 0; index < count; index++) {
            toolCalls.add(new AssistantMessage.ToolCall("call-" + index, "function", toolName, arguments));
        }

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(toolCalls)
            .build();

        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }
}
