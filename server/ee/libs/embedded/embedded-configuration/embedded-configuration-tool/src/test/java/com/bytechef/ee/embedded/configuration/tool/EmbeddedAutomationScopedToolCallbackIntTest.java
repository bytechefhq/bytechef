/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedAutomationScopedToolCallbackIntTest extends AbstractEmbeddedConfigurationToolIntTest {

    private final AtomicReference<String> delegatedInput = new AtomicReference<>();
    private final AtomicReference<ToolContext> delegatedToolContext = new AtomicReference<>();

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Test
    void testScopesAWorkflowCallToTheWorkflowsEmbeddedAutomation() {
        long projectId = automationProjectFacade.createProject("Sync", null, null, null, null);

        String workflowId = addWorkflow(projectId);

        String result = scopedToolCallback().call(
            "{\"workflowId\":\"" + workflowId + "\"}", new ToolContext(Map.of("callerKey", "callerValue")));

        assertThat(result).isEqualTo("delegated");
        assertThat(delegatedToolContext.get()
            .getContext()).containsEntry(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, projectId)
                .containsEntry(
                    ScopedToolContextKeys.TOOL_CONTEXT_PROJECT_OWNER_KEY,
                    ProjectOwner.EMBEDDED_AUTOMATION_PROJECT.name())
                .containsEntry("callerKey", "callerValue");
    }

    @Test
    void testTheWorkflowDecidesTheScopeWhenBothIdsAreGiven() {
        long projectId = automationProjectFacade.createProject("Sync", null, null, null, null);
        long otherProjectId = automationProjectFacade.createProject("Other", null, null, null, null);

        String workflowId = addWorkflow(projectId);

        scopedToolCallback().call(
            "{\"workflowId\":\"" + workflowId + "\",\"projectId\":" + otherProjectId + "}", null);

        verify(automationProjectFacade, never()).getProject(anyLong());
        assertThat(delegatedToolContext.get()
            .getContext()).containsEntry(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, projectId);
        assertThat(delegatedInput.get()).contains("\"projectId\":" + otherProjectId);
    }

    @Test
    void testRefusesAWorkflowOutsideTheEmbeddedAutomations() {
        long projectId = createWorkspaceProject();

        String workflowId = addWorkflow(projectId);

        String result = scopedToolCallback().call("{\"workflowId\":\"" + workflowId + "\"}", null);

        assertThat(result).contains("Embedded automation workflow " + workflowId + " was not found");
        assertThat(delegatedInput.get()).isNull();
    }

    @Test
    void testScopesAProjectCallAfterCheckingItIsAnEmbeddedAutomation() {
        long projectId = automationProjectFacade.createProject("Sync", null, null, null, null);

        String result = scopedToolCallback().call("{\"projectId\":" + projectId + "}", null);

        assertThat(result).isEqualTo("delegated");
        assertThat(delegatedToolContext.get()
            .getContext()).containsEntry(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, projectId);
        assertThat(delegatedInput.get()).contains("\"projectId\":" + projectId);
    }

    @Test
    void testRefusesAProjectOutsideTheEmbeddedAutomations() {
        long projectId = createWorkspaceProject();

        String result = scopedToolCallback().call("{\"projectId\":" + projectId + "}", null);

        assertThat(result).contains("Embedded automation " + projectId + " was not found");
        assertThat(delegatedInput.get()).isNull();
    }

    @Test
    void testAnUnknownProjectIsReportedAsNotFound() {
        String result = scopedToolCallback().call("{\"projectId\":" + Long.MAX_VALUE + "}", null);

        assertThat(result).contains("Embedded automation " + Long.MAX_VALUE + " was not found");
        assertThat(delegatedInput.get()).isNull();
    }

    private String addWorkflow(long projectId) {
        Project project = projectService.getProject(projectId);

        String workflowId = "workflow-" + UUID.randomUUID();

        projectWorkflowService.addWorkflow(projectId, project.getLastProjectVersion(), workflowId);

        return workflowId;
    }

    private long createWorkspaceProject() {
        Project project = new Project();

        project.setName("Workspace project");
        project.setWorkspaceId(Workspace.DEFAULT_WORKSPACE_ID);

        project = projectService.create(project);

        return project.getId();
    }

    private ToolCallback scopedToolCallback() {
        ToolCallback delegate = new RecordingToolCallback();

        return EmbeddedAutomationScopedToolCallback.of(
            delegate, delegate.getToolDefinition(), automationProjectFacade);
    }

    private final class RecordingToolCallback implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("getEmbeddedAutomationWorkflow")
                .description("Get a workflow")
                .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            delegatedInput.set(toolInput);
            delegatedToolContext.set(toolContext);

            return "delegated";
        }
    }
}
