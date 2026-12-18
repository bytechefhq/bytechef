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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenAiAgentTabToolCallbackTest {

    private static final ToolContext TOOL_CONTEXT = new ToolContext(
        AgentToolInvocationContext.builder()
            .workspaceId(7L)
            .userId(42L)
            .environmentId(0L)
            .conversationId("thread-9")
            .build()
            .toToolContext());

    private final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
    private final ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);
    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testToolDefinitionExposesOpenAiAgentTabName() {
        OpenAiAgentTabToolCallback openAiAgentTabToolCallback =
            new OpenAiAgentTabToolCallback(aiAgentFacade, null);

        assertThat(openAiAgentTabToolCallback.getToolDefinition()
            .name()).isEqualTo("openAiAgentTab");
    }

    @Test
    void testCallEchoesArgumentsAndRecordsTheAgentReference() {
        OpenAiAgentTabToolCallback openAiAgentTabToolCallback = new OpenAiAgentTabToolCallback(
            aiAgentFacade, artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(
            openAiAgentTabToolCallback.call("{\"aiAgentId\":\"12\",\"name\":\"Support Agent\"}", TOOL_CONTEXT));

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
        assertThat(resultJsonNode.get("aiAgentId")
            .asText()).isEqualTo("12");
        assertThat(resultJsonNode.get("name")
            .asText()).isEqualTo("Support Agent");

        verify(aiAgentFacade).getAgent(12L);
        verify(artifactRecorder).recordReference("thread-9", 42L, "AI_AGENT", "12", "Support Agent");
    }

    @Test
    void testCallReturnsErrorAndRecordsNothingWhenAgentIsNotVisible() {
        doThrow(new AccessDeniedException("denied")).when(aiAgentFacade)
            .getAgent(14L);

        assertErrorWithoutRecord("{\"aiAgentId\":\"14\",\"name\":\"Hidden\"}");

        verify(aiAgentFacade).getAgent(14L);
    }

    @Test
    void testCallReturnsErrorForNonNumericAgentId() {
        assertErrorWithoutRecord("{\"aiAgentId\":\"agent-42\",\"name\":\"Bad\"}");
    }

    @Test
    void testCallReturnsErrorWhenRequiredFieldsAreMissing() {
        assertErrorWithoutRecord("{\"name\":\"No Id\"}");
        assertErrorWithoutRecord("{\"aiAgentId\":\"12\"}");

        verifyNoInteractions(aiAgentFacade);
    }

    @Test
    void testCallReturnsErrorOnInvalidJson() {
        assertErrorWithoutRecord("not-json");
    }

    private void assertErrorWithoutRecord(String toolInput) {
        OpenAiAgentTabToolCallback openAiAgentTabToolCallback = new OpenAiAgentTabToolCallback(
            aiAgentFacade, artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(openAiAgentTabToolCallback.call(toolInput, TOOL_CONTEXT));

        assertThat(resultJsonNode.has("error")).isTrue();
        assertThat(resultJsonNode.has("opened")).isFalse();

        verify(artifactRecorder, never()).recordReference(anyString(), any(), anyString(), anyString(), anyString());
    }
}
