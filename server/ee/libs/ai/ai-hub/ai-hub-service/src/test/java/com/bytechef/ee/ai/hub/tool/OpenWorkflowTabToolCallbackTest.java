/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenWorkflowTabToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    private static ProjectWorkflowFacade visibleResources() {
        ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);

        when(projectWorkflowFacade.getWorkflowProjectId(anyString()))
            .thenAnswer(invocation -> "wf-1".equals(invocation.getArgument(0)) ? 9L : 99L);

        return projectWorkflowFacade;
    }

    @Test
    void testToolDefinitionExposesOpenWorkflowTabName() {
        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), null);

        ToolDefinition definition = openWorkflowTabToolCallback.getToolDefinition();

        assertThat(definition.name()).isEqualTo("openWorkflowTab");
        assertThat(definition.description()).isNotBlank();
        assertThat(definition.inputSchema()).contains("workflowId");
        assertThat(definition.inputSchema()).contains("projectId");
        assertThat(definition.inputSchema()).contains("projectWorkflowId");
        assertThat(definition.inputSchema()).contains("name");
    }

    @Test
    void testCallEchoesArgumentsAsOpenedPayload() throws Exception {
        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), null);

        String result = openWorkflowTabToolCallback.call(
            "{\"workflowId\":\"42\",\"projectId\":\"99\",\"projectWorkflowId\":7,\"name\":\"Leads Sync\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("opened")
            .asBoolean()).isTrue();
        assertThat(node.get("workflowId")
            .asText()).isEqualTo("42");
        assertThat(node.get("projectId")
            .asText()).isEqualTo("99");
        assertThat(node.get("projectWorkflowId")
            .asLong()).isEqualTo(7L);
        assertThat(node.get("name")
            .asText()).isEqualTo("Leads Sync");
    }

    @Test
    void testCallRecordsWorkflowReferenceViaDedupPath() {
        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), artifactRecorder);

        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .conversationId("thread-9")
                .build()
                .toToolContext());

        String input = "{\"workflowId\":\"wf-1\",\"projectId\":\"9\",\"projectWorkflowId\":55,\"name\":\"My Flow\"}";

        openWorkflowTabToolCallback.call(input, toolContext);

        verify(artifactRecorder).recordWorkflowReference("thread-9", 42L, "wf-1", 9L, 55L, "My Flow");
    }

    @ParameterizedTest
    @ValueSource(longs = {
        1L, 2L
    })
    void testCallPointsToTheDeploymentOutsideDevelopment(long environmentId) throws Exception {
        ProjectWorkflowFacade projectWorkflowFacade = visibleResources();
        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(projectWorkflowFacade, artifactRecorder);

        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(environmentId)
                .conversationId("thread-9")
                .build()
                .toToolContext());

        String result = openWorkflowTabToolCallback.call(
            "{\"workflowId\":\"wf-1\",\"projectId\":\"9\",\"projectWorkflowId\":55,\"name\":\"My Flow\"}", toolContext);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).contains("Development", "openProjectDeploymentTab");
        assertThat(node.has("opened")).isFalse();

        verifyNoInteractions(artifactRecorder);
        verify(projectWorkflowFacade, never()).getWorkflowProjectId(anyString());
    }

    @Test
    void testCallReturnsErrorOnInvalidJson() throws Exception {
        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), null);

        String result = openWorkflowTabToolCallback.call("not-json");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
    }

    @Test
    void testCallReturnsErrorWhenWorkflowIdMissing() throws Exception {
        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), null);

        String result =
            openWorkflowTabToolCallback.call("{\"projectId\":\"99\",\"projectWorkflowId\":7,\"name\":\"Leads Sync\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
    }

    @Test
    void testCallReturnsErrorWhenProjectIdMissing() throws Exception {
        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), null);

        String result =
            openWorkflowTabToolCallback.call("{\"workflowId\":\"42\",\"projectWorkflowId\":7,\"name\":\"Leads Sync\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
    }

    @Test
    void testCallReturnsErrorWhenProjectWorkflowIdMissing() throws Exception {
        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), null);

        String result =
            openWorkflowTabToolCallback.call("{\"workflowId\":\"42\",\"projectId\":\"99\",\"name\":\"Leads Sync\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
    }

    @Test
    void testCallReturnsErrorAndRecordsNothingForUnknownWorkflow() throws Exception {
        ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);
        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        when(projectWorkflowFacade.getWorkflowProjectId("nope"))
            .thenThrow(new IllegalArgumentException("ProjectWorkflow not found"));

        OpenWorkflowTabToolCallback openWorkflowTabToolCallback = new OpenWorkflowTabToolCallback(
            projectWorkflowFacade, artifactRecorder);

        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .conversationId("thread-9")
                .build()
                .toToolContext());

        String result = openWorkflowTabToolCallback.call(
            "{\"workflowId\":\"nope\",\"projectId\":\"9\",\"projectWorkflowId\":55,\"name\":\"X\"}", toolContext);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.has("opened")).isFalse();

        verify(artifactRecorder, never()).recordWorkflowReference(
            anyString(), any(), anyString(), anyLong(), any(), anyString());
    }

    @Test
    void testCallReturnsErrorAndRecordsNothingWhenWorkflowIsNotVisible() throws Exception {
        ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);
        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        when(projectWorkflowFacade.getWorkflowProjectId("wf-2")).thenThrow(new AccessDeniedException("denied"));

        OpenWorkflowTabToolCallback openWorkflowTabToolCallback = new OpenWorkflowTabToolCallback(
            projectWorkflowFacade, artifactRecorder);

        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .conversationId("thread-9")
                .build()
                .toToolContext());

        String result = openWorkflowTabToolCallback.call(
            "{\"workflowId\":\"wf-2\",\"projectId\":\"9\",\"projectWorkflowId\":55,\"name\":\"X\"}", toolContext);

        assertThat(jsonMapper.readTree(result)
            .has("error")).isTrue();

        verify(artifactRecorder, never()).recordWorkflowReference(
            anyString(), any(), anyString(), anyLong(), any(), anyString());
    }

    @Test
    void testCallReturnsErrorWhenProjectIdDoesNotMatchTheWorkflow() throws Exception {
        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        OpenWorkflowTabToolCallback openWorkflowTabToolCallback =
            new OpenWorkflowTabToolCallback(visibleResources(), artifactRecorder);

        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .conversationId("thread-9")
                .build()
                .toToolContext());

        String result = openWorkflowTabToolCallback.call(
            "{\"workflowId\":\"wf-1\",\"projectId\":\"10\",\"projectWorkflowId\":55,\"name\":\"X\"}", toolContext);

        assertThat(jsonMapper.readTree(result)
            .has("error")).isTrue();

        verify(artifactRecorder, never()).recordWorkflowReference(
            anyString(), any(), anyString(), anyLong(), any(), anyString());
    }
}
