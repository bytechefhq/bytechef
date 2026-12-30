/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AiHubChatTitleGeneratorTest {

    @Mock
    private ChatModel chatModel;

    @InjectMocks
    private AiHubChatTitleGenerator aiHubChatTitleGenerator;

    @Test
    void testGenerateTitleReturnsTrimmedResponse() {
        stubChatModel("  Create Workflow Automation  ");

        List<AiHubChatMessage> messages = List.of(
            new AiHubChatMessage("event-1", "USER", "How do I create a workflow?", Instant.now(), null),
            new AiHubChatMessage("event-2", "ASSISTANT", "You can create a workflow by...", Instant.now(), null));

        String title = aiHubChatTitleGenerator.generateTitle(messages);

        assertThat(title).isEqualTo("Create Workflow Automation");
    }

    @Test
    void testGenerateTitleReturnsEmptyWhenResponseIsBlank() {
        stubChatModel("   ");

        List<AiHubChatMessage> messages = List.of(
            new AiHubChatMessage("event-1", "USER", "Hello", Instant.now(), null));

        String title = aiHubChatTitleGenerator.generateTitle(messages);

        assertThat(title).isEmpty();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testGenerateTitleTruncatesOverlyLongResponses(CapturedOutput capturedOutput) {
        String longResponse = "This is a very long title that exceeds the sixty character limit set by the service";

        assertThat(longResponse.length()).isGreaterThan(60);

        stubChatModel(longResponse);

        List<AiHubChatMessage> messages = List.of(
            new AiHubChatMessage("event-1", "USER", "Tell me something", Instant.now(), null),
            new AiHubChatMessage("event-2", "ASSISTANT", "Sure, here is something", Instant.now(), null));

        String title = aiHubChatTitleGenerator.generateTitle(messages);

        assertThat(title).isEmpty();
        assertThat(capturedOutput.getAll()).contains("over-length response")
            .doesNotContain("very long title");
    }

    @Test
    void testGenerateTitleReturnsEmptyForEmptyMessageList() {
        String title = aiHubChatTitleGenerator.generateTitle(List.of());

        assertThat(title).isEmpty();
    }

    @Test
    void testGenerateTitleThrowsWhenChatModelFails() {
        RuntimeException upstream = new RuntimeException("upstream model 503");

        stubDefaultChatOptions();

        when(chatModel.call(any(Prompt.class))).thenThrow(upstream);

        List<AiHubChatMessage> messages = List.of(
            new AiHubChatMessage("event-1", "USER", "Hello", Instant.now(), null));

        assertThatThrownBy(() -> aiHubChatTitleGenerator.generateTitle(messages))
            .isInstanceOf(ExecutionException.class)
            .hasCauseReference(upstream);
    }

    @Test
    void testGenerateTitleShowsWhyTheGuardrailsStoppedIt() {
        stubDefaultChatOptions();

        when(chatModel.call(any(Prompt.class))).thenThrow(
            new IllegalStateException(new GuardrailsException("The workspace guardrails could not be read")));

        List<AiHubChatMessage> messages = List.of(
            new AiHubChatMessage("event-1", "USER", "Hello", Instant.now(), null));

        assertThatThrownBy(() -> aiHubChatTitleGenerator.generateTitle(messages))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("The workspace guardrails could not be read");
    }

    private void stubDefaultChatOptions() {
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder()
            .build());
    }

    private void stubChatModel(String responseText) {
        stubDefaultChatOptions();

        AssistantMessage assistantMessage = new AssistantMessage(responseText);
        Generation generation = new Generation(assistantMessage);
        ChatResponse chatResponse = new ChatResponse(List.of(generation));

        when(chatModel.call(any(Prompt.class))).thenReturn(chatResponse);
    }
}
