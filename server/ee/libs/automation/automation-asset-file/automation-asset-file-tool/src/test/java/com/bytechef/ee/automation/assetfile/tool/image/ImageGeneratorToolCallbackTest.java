/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.tool.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClient.CallResponseSpec;
import org.springframework.ai.chat.client.ChatClient.ChatClientRequestSpec;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ImageGeneratorToolCallbackTest {

    private final ChatClient chatClient = mock(ChatClient.class);
    private final JsonMapper jsonMapper = new JsonMapper();
    private final ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
    private final CallResponseSpec responseSpec = mock(CallResponseSpec.class);

    @Test
    void testCallReturnsTheSubagentSummary() {
        stubSubagent("Saved hero-banner.png, a sunrise over mountains.");

        JsonNode node = jsonMapper.readTree(newCallback().call("{\"prompt\":\"a sunrise\"}"));

        assertThat(node.get("summary")
            .asString()).isEqualTo("Saved hero-banner.png, a sunrise over mountains.");
    }

    @Test
    void testCallHandsTheSubagentTheHintsAndTheParentContext() {
        stubSubagent("Saved.");

        Map<String, Object> parentContext = Map.of(AgentToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 3L);

        newCallback().call(
            "{\"prompt\":\"a sunrise\",\"size\":\"1792x1024\",\"style\":\"flat\",\"filename\":\"hero.png\"}",
            new ToolContext(parentContext));

        verify(chatClient).prompt(
            "a sunrise\n\nRequested size: 1792x1024\nRequested style: flat\nSave as filename: hero.png");
        verify(requestSpec).toolContext(parentContext);
    }

    @Test
    void testCallReturnsErrorWhenPromptIsBlank() {
        assertThat(newCallback().call("{\"prompt\":\"\"}")).contains("prompt is required");

        verifyNoInteractions(chatClient);
    }

    @Test
    void testCallReturnsToolErrorWhenSubagentReturnsNull() {
        stubSubagent(null);

        assertThat(newCallback().call("{\"prompt\":\"a sunrise\"}")).contains("image_generator subagent returned null");
    }

    @Test
    void testCallReturnsErrorOnInvalidJson() {
        assertThat(newCallback().call("not-json")).containsIgnoringCase("invalid input");
    }

    @Test
    void testToolDefinitionIsNamedImageGenerator() {
        assertThat(newCallback().getToolDefinition()
            .name()).isEqualTo("image_generator");
    }

    private ImageGeneratorToolCallback newCallback() {
        return new ImageGeneratorToolCallback(candidateChatModel -> chatClient, null);
    }

    private void stubSubagent(String content) {
        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        when(requestSpec.toolContext(anyMap())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn(content);
    }
}
