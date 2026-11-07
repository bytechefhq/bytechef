/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.observation.ObservationRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @version ee
 *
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
    void testAToolOnlyInTheRunsCatalogIsKnown() {
        ToolCallback runCatalogTool = toolCallback("listComponents");

        RunCatalogToolCallingManager runCatalogToolCallingManager = new RunCatalogToolCallingManager(
            unknownToolRecoveringToolCallingManager());

        Prompt prompt = new Prompt(
            List.of(new UserMessage("hi")),
            ToolCallingChatOptions.builder()
                .toolContext(
                    RunCatalogToolCallingManager.RUN_CATALOG_TOOL_CALLBACKS_KEY,
                    Map.of("listComponents", runCatalogTool))
                .build());

        runCatalogToolCallingManager.executeToolCalls(
            prompt,
            chatResponse(toolCallMessage(new AssistantMessage.ToolCall("call_1", "function", "listComponents", "{}"))));

        verify(runCatalogTool).call(anyString(), any());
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
                ObservationRegistry.NOOP, new MapToolCallbackResolver(Map.of()),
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
