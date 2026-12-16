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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.ai.tool.resolution.StaticToolCallbackResolver;

/**
 * @author Ivica Cardic
 */
class UnknownToolRecoveringToolCallingManagerTest {

    @Test
    void testUnknownToolNameProducesToolErrorRoundInsteadOfThrowing() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        UnknownToolRecoveringToolCallingManager unknownToolRecoveringToolCallingManager =
            new UnknownToolRecoveringToolCallingManager(delegate);

        UserMessage userMessage = new UserMessage("research my competitors");

        AssistantMessage assistantMessage = toolCallMessage(
            new AssistantMessage.ToolCall("call_1", "function", "research", "{\"topic\":\"x\"}"));

        ToolExecutionResult toolExecutionResult = unknownToolRecoveringToolCallingManager.executeToolCalls(
            new Prompt(List.of(userMessage)), chatResponse(assistantMessage));

        List<Message> conversationHistory = toolExecutionResult.conversationHistory();

        assertThat(conversationHistory).containsSubsequence(userMessage, assistantMessage);

        List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(toolExecutionResult);

        assertThat(toolResponses).hasSize(1);

        ToolResponseMessage.ToolResponse toolResponse = toolResponses.getFirst();

        assertThat(toolResponse.id()).isEqualTo("call_1");
        assertThat(toolResponse.name()).isEqualTo("research");
        assertThat(toolResponse.responseData()).contains("No ToolCallback found for tool name: research");
        verifyNoInteractions(delegate);
    }

    @Test
    void testABatchWithAnUnknownToolRunsNoneOfItsCalls() {
        ToolCallback knownTool = toolCallback("listDataTables");

        AssistantMessage assistantMessage = toolCallMessage(
            new AssistantMessage.ToolCall("call_1", "function", "listDataTables", "{}"),
            new AssistantMessage.ToolCall("call_2", "function", "research", "{}"));

        ToolExecutionResult toolExecutionResult = unknownToolRecoveringToolCallingManager().executeToolCalls(
            prompt(knownTool), chatResponse(assistantMessage));

        verify(knownTool, never()).call(anyString(), any());

        List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(toolExecutionResult);

        assertThat(toolResponses).extracting(ToolResponseMessage.ToolResponse::id)
            .containsExactly("call_1", "call_2");
        assertThat(toolResponses.getFirst()
            .responseData()).contains("was not run")
                .contains("research")
                .doesNotContain("No ToolCallback found");
        assertThat(toolResponses.getLast()
            .responseData()).contains("No ToolCallback found for tool name: research");
    }

    @Test
    void testABatchOfKnownToolsRunsThroughTheDelegate() {
        ToolCallback resolvedTool = toolCallback("listDataTables");
        ToolCallback promptTool = toolCallback("askUserQuestion");

        AssistantMessage assistantMessage = toolCallMessage(
            new AssistantMessage.ToolCall("call_1", "function", "listDataTables", "{}"),
            new AssistantMessage.ToolCall("call_2", "function", "askUserQuestion", "{}"));

        ToolExecutionResult toolExecutionResult = unknownToolRecoveringToolCallingManager().executeToolCalls(
            prompt(resolvedTool, promptTool), chatResponse(assistantMessage));

        verify(resolvedTool).call(anyString(), any());
        verify(promptTool).call(anyString(), any());

        assertThat(lastToolResponses(toolExecutionResult)).extracting(ToolResponseMessage.ToolResponse::responseData)
            .containsExactly("\"listDataTables\"", "\"askUserQuestion\"");
    }

    @Test
    void testTheErrorPointsAskModeToBuildMode() {
        ToolExecutionResult toolExecutionResult = unknownToolRecoveringToolCallingManager().executeToolCalls(
            prompt(), chatResponse(
                toolCallMessage(new AssistantMessage.ToolCall("call_1", "function", "updateWorkflow", "{}"))));

        List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(toolExecutionResult);

        assertThat(toolResponses.getFirst()
            .responseData()).contains("switch to Build mode");
    }

    @Test
    void testATurnThatKeepsCallingUnknownToolsIsStopped() {
        UnknownToolRecoveringToolCallingManager unknownToolRecoveringToolCallingManager =
            unknownToolRecoveringToolCallingManager();

        List<Message> instructions = List.of(new UserMessage("Change the workflow"));

        for (int round = 0; round < UnknownToolRecoveringToolCallingManager.MAX_UNKNOWN_TOOL_ROUNDS; round++) {
            ToolExecutionResult toolExecutionResult = unknownToolRecoveringToolCallingManager.executeToolCalls(
                new Prompt(instructions), unknownToolCallResponse(round));

            instructions = toolExecutionResult.conversationHistory();
        }

        Prompt exhaustedPrompt = new Prompt(instructions);

        assertThatThrownBy(() -> unknownToolRecoveringToolCallingManager.executeToolCalls(
            exhaustedPrompt, unknownToolCallResponse(UnknownToolRecoveringToolCallingManager.MAX_UNKNOWN_TOOL_ROUNDS)))
                .isInstanceOfSatisfying(ToolCallLimitExceededException.class, exception -> {
                    List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(
                        exception.getPartialToolExecutionResult());

                    assertThat(toolResponses.getFirst()
                        .responseData()).contains("not available in this chat (unknownTool5)");
                });

        List<Message> nextTurnInstructions = new ArrayList<>(instructions);

        nextTurnInstructions.add(new UserMessage("Try again"));

        ToolExecutionResult nextTurnResult = unknownToolRecoveringToolCallingManager.executeToolCalls(
            new Prompt(nextTurnInstructions), unknownToolCallResponse(0));

        assertThat(lastToolResponses(nextTurnResult)).hasSize(1);
    }

    @Test
    void testAResponseWithoutToolCallsPassesThrough() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        ToolExecutionResult delegateResult = ToolExecutionResult.builder()
            .conversationHistory(List.of(new UserMessage("hi")))
            .build();

        when(delegate.executeToolCalls(any(), any())).thenReturn(delegateResult);

        UnknownToolRecoveringToolCallingManager unknownToolRecoveringToolCallingManager =
            new UnknownToolRecoveringToolCallingManager(delegate);

        ChatResponse chatResponse = chatResponse(AssistantMessage.builder()
            .content("")
            .build());

        assertThat(unknownToolRecoveringToolCallingManager.executeToolCalls(new Prompt(List.of(new UserMessage("hi"))),
            chatResponse))
                .isSameAs(delegateResult);
    }

    @Test
    void testToolResponsesAnswerTheGenerationThatCarriesTheToolCalls() {
        AssistantMessage plainMessage = AssistantMessage.builder()
            .content("no tools here")
            .build();

        AssistantMessage toolCallMessage =
            toolCallMessage(new AssistantMessage.ToolCall("call_9", "function", "research", "{}"));

        ChatResponse chatResponse = ChatResponse.builder()
            .generations(List.of(new Generation(plainMessage), new Generation(toolCallMessage)))
            .build();

        ToolExecutionResult toolExecutionResult = unknownToolRecoveringToolCallingManager().executeToolCalls(
            new Prompt(List.of(new UserMessage("hi"))), chatResponse);

        List<Message> conversationHistory = toolExecutionResult.conversationHistory();

        assertThat(conversationHistory).contains(toolCallMessage);
        assertThat(conversationHistory).doesNotContain(plainMessage);
    }

    private static UnknownToolRecoveringToolCallingManager unknownToolRecoveringToolCallingManager() {
        return new UnknownToolRecoveringToolCallingManager(
            new DefaultToolCallingManager(
                ObservationRegistry.NOOP, new StaticToolCallbackResolver(List.of()),
                new DefaultToolExecutionExceptionProcessor(false)));
    }

    private static Prompt prompt(ToolCallback... toolCallbacks) {
        return new Prompt(
            List.of(new UserMessage("hi")),
            ToolCallingChatOptions.builder()
                .toolCallbacks(toolCallbacks)
                .build());
    }

    private static AssistantMessage toolCallMessage(AssistantMessage.ToolCall... toolCalls) {
        return AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(toolCalls))
            .build();
    }

    private static ChatResponse unknownToolCallResponse(int round) {
        return chatResponse(
            toolCallMessage(
                new AssistantMessage.ToolCall("call_" + round, "function", "unknownTool" + round, "{}")));
    }

    private static ChatResponse chatResponse(AssistantMessage assistantMessage) {
        return ChatResponse.builder()
            .generations(List.of(new Generation(assistantMessage)))
            .build();
    }

    private static List<ToolResponseMessage.ToolResponse> lastToolResponses(ToolExecutionResult toolExecutionResult) {
        List<Message> conversationHistory = toolExecutionResult.conversationHistory();

        Message lastMessage = conversationHistory.getLast();

        assertThat(lastMessage).isInstanceOf(ToolResponseMessage.class);

        return ((ToolResponseMessage) lastMessage).getResponses();
    }

    private static ToolCallback toolCallback(String name) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(name)
                .description(name)
                .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                .build());
        when(toolCallback.getToolMetadata()).thenReturn(ToolMetadata.builder()
            .build());
        when(toolCallback.call(anyString(), any())).thenReturn("\"" + name + "\"");

        return toolCallback;
    }
}
