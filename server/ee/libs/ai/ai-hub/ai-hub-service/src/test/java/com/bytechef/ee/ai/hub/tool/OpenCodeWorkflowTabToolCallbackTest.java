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

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenCodeWorkflowTabToolCallbackTest {

    private static final String TOOL_INPUT =
        "{\"projectId\":\"7\",\"language\":\"JAVASCRIPT\",\"name\":\"My Code Workflow\"}";

    private static final ToolContext TOOL_CONTEXT = new ToolContext(
        AgentToolInvocationContext.builder()
            .workspaceId(7L)
            .userId(42L)
            .environmentId(0L)
            .conversationId("thread-9")
            .build()
            .toToolContext());

    private final ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);
    private final JsonMapper jsonMapper = new JsonMapper();
    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade = mock(ProjectCodeWorkflowFacade.class);

    @Test
    void testToolDefinitionName() {
        OpenCodeWorkflowTabToolCallback openCodeWorkflowTabToolCallback = new OpenCodeWorkflowTabToolCallback(
            projectCodeWorkflowFacade, null);

        assertThat(openCodeWorkflowTabToolCallback.getToolDefinition()
            .name()).isEqualTo("openCodeWorkflowTab");
    }

    @Test
    void testCallOpensAndRecordsAVisibleCodeWorkflow() {
        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project(7L, 7L)));

        OpenCodeWorkflowTabToolCallback openCodeWorkflowTabToolCallback = new OpenCodeWorkflowTabToolCallback(
            projectCodeWorkflowFacade, artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(openCodeWorkflowTabToolCallback.call(TOOL_INPUT, TOOL_CONTEXT));

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
        assertThat(resultJsonNode.get("projectId")
            .asText()).isEqualTo("7");
        assertThat(resultJsonNode.get("language")
            .asText()).isEqualTo("JAVASCRIPT");
        assertThat(resultJsonNode.get("name")
            .asText()).isEqualTo("My Code Workflow");

        verify(artifactRecorder).recordReference(
            "thread-9", 42L, "CODE_WORKFLOW", "7", "My Code Workflow");
    }

    @Test
    void testCallOpensAVisibleCodeWorkflowWithoutARecorder() {
        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project(7L, 7L)));

        OpenCodeWorkflowTabToolCallback openCodeWorkflowTabToolCallback = new OpenCodeWorkflowTabToolCallback(
            projectCodeWorkflowFacade, null);

        JsonNode resultJsonNode = jsonMapper.readTree(openCodeWorkflowTabToolCallback.call(TOOL_INPUT, TOOL_CONTEXT));

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
    }

    @Test
    void testCallReturnsErrorAndRecordsNothingForAProjectThatIsNotAVisibleCodeWorkflow() {
        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project(8L, 7L)));

        assertErrorWithoutRecord(TOOL_INPUT);

        verify(projectCodeWorkflowFacade).getCodeWorkflowProjects();
    }

    @Test
    void testCallReturnsErrorAndRecordsNothingForACodeWorkflowOfAnotherWorkspace() {
        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project(7L, 8L)));

        assertErrorWithoutRecord(TOOL_INPUT);
    }

    @Test
    void testCallReturnsErrorWithoutAChatWorkspace() {
        OpenCodeWorkflowTabToolCallback openCodeWorkflowTabToolCallback = new OpenCodeWorkflowTabToolCallback(
            projectCodeWorkflowFacade, artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(openCodeWorkflowTabToolCallback.call(TOOL_INPUT, null));

        assertThat(resultJsonNode.has("error")).isTrue();

        verifyNoInteractions(projectCodeWorkflowFacade, artifactRecorder);
    }

    @Test
    void testCallReturnsErrorForANonNumericProjectId() {
        assertErrorWithoutRecord("{\"projectId\":\"project-7\",\"language\":\"JAVASCRIPT\",\"name\":\"Bad\"}");

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    @Test
    void testCallReturnsErrorWhenRequiredFieldsAreMissing() {
        assertErrorWithoutRecord("{\"projectId\":\"\",\"language\":\"JAVASCRIPT\",\"name\":\"My Code Workflow\"}");
        assertErrorWithoutRecord("{\"projectId\":\"7\",\"language\":\"\",\"name\":\"My Code Workflow\"}");
        assertErrorWithoutRecord("{\"projectId\":\"7\",\"language\":\"JAVASCRIPT\",\"name\":\"\"}");

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    private void assertErrorWithoutRecord(String toolInput) {
        OpenCodeWorkflowTabToolCallback openCodeWorkflowTabToolCallback = new OpenCodeWorkflowTabToolCallback(
            projectCodeWorkflowFacade, artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(openCodeWorkflowTabToolCallback.call(toolInput, TOOL_CONTEXT));

        assertThat(resultJsonNode.has("error")).isTrue();
        assertThat(resultJsonNode.has("opened")).isFalse();

        verify(artifactRecorder, never()).recordReference(anyString(), any(), anyString(), anyString(), anyString());
    }

    private static Project project(long id, long workspaceId) {
        Project project = new Project();

        project.setId(id);
        project.setWorkspaceId(workspaceId);

        return project;
    }
}
