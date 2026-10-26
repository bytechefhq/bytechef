/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenAiAgentTabToolCallbackTest {

    private static final ToolContext TOOL_CONTEXT = new ToolContext(
        new AiHubToolInvocationContext(7L, 42L, null, null, 0L, "thread-9").toToolContext());

    private final AiHubChatArtifactRecorder artifactRecorder = mock(AiHubChatArtifactRecorder.class);
    private final JsonMapper jsonMapper = new JsonMapper();
    private final AiHubWorkspaceResources workspaceResources = mock(AiHubWorkspaceResources.class);

    @Test
    void testToolDefinitionExposesOpenAiAgentTabName() {
        OpenAiAgentTabToolCallback openAiAgentTabToolCallback =
            new OpenAiAgentTabToolCallback(workspaceResources, null);

        assertThat(openAiAgentTabToolCallback.getToolDefinition()
            .name()).isEqualTo("openAiAgentTab");
    }

    @Test
    void testCallEchoesArgumentsAndRecordsTheAgentReference() {
        when(workspaceResources.isAiAgentVisible(12L)).thenReturn(true);

        OpenAiAgentTabToolCallback openAiAgentTabToolCallback = new OpenAiAgentTabToolCallback(
            workspaceResources, artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(
            openAiAgentTabToolCallback.call("{\"aiAgentId\":\"12\",\"name\":\"Support Agent\"}", TOOL_CONTEXT));

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
        assertThat(resultJsonNode.get("aiAgentId")
            .asText()).isEqualTo("12");
        assertThat(resultJsonNode.get("name")
            .asText()).isEqualTo("Support Agent");

        verify(workspaceResources).isAiAgentVisible(12L);
        verify(artifactRecorder).recordReference("thread-9", 42L, "AI_AGENT_REFERENCED", "12", "Support Agent");
    }

    @Test
    void testCallReturnsErrorAndRecordsNothingWhenAgentIsNotVisible() {
        when(workspaceResources.isAiAgentVisible(14L)).thenReturn(false);

        assertErrorWithoutRecord("{\"aiAgentId\":\"14\",\"name\":\"Hidden\"}");

        verify(workspaceResources).isAiAgentVisible(14L);
    }

    @Test
    void testCallReturnsErrorForNonNumericAgentId() {
        assertErrorWithoutRecord("{\"aiAgentId\":\"agent-42\",\"name\":\"Bad\"}");
    }

    @Test
    void testCallReturnsErrorWhenRequiredFieldsAreMissing() {
        assertErrorWithoutRecord("{\"name\":\"No Id\"}");
        assertErrorWithoutRecord("{\"aiAgentId\":\"12\"}");

        verifyNoInteractions(workspaceResources);
    }

    @Test
    void testCallReturnsErrorOnInvalidJson() {
        assertErrorWithoutRecord("not-json");
    }

    private void assertErrorWithoutRecord(String toolInput) {
        OpenAiAgentTabToolCallback openAiAgentTabToolCallback = new OpenAiAgentTabToolCallback(
            workspaceResources, artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(openAiAgentTabToolCallback.call(toolInput, TOOL_CONTEXT));

        assertThat(resultJsonNode.has("error")).isTrue();
        assertThat(resultJsonNode.has("opened")).isFalse();

        verify(artifactRecorder, never()).recordReference(anyString(), any(), anyString(), anyString(), anyString());
    }
}
