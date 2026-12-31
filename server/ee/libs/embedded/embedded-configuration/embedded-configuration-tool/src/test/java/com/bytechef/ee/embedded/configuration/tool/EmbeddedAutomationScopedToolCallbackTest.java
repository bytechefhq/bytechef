/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedAutomationScopedToolCallbackTest {

    private final AtomicReference<String> delegatedInput = new AtomicReference<>();
    private final AtomicReference<ToolContext> delegatedToolContext = new AtomicReference<>();

    private AutomationProjectFacade automationProjectFacade;
    private ToolCallback delegate;

    @BeforeEach
    void beforeEach() {
        automationProjectFacade = mock(AutomationProjectFacade.class);
        delegate = new RecordingToolCallback();
    }

    @Test
    void testRefusesACallNamingNoEmbeddedAutomation() {
        String result = scopedToolCallback().call("{}", null);

        assertThat(result).contains("Supply the projectId of an Embedded automation");
        verify(automationProjectFacade, never()).getProjectWorkflowProjectId(anyString());
        assertThat(delegatedInput.get()).isNull();
    }

    @Test
    void testRefusesInputThatIsNotAJsonObject() {
        String result = scopedToolCallback().call("[1]", null);

        assertThat(result).contains("expected a JSON object");
        assertThat(delegatedInput.get()).isNull();
    }

    @Test
    void testTheAddedProjectIdParameterIsRequiredAndRemovedBeforeDelegating() {
        ToolCallback toolCallback = EmbeddedAutomationScopedToolCallback.withProjectIdParameter(
            delegate, automationProjectFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        JsonNode schemaNode = JsonUtils.readTree(toolDefinition.inputSchema());

        assertThat(schemaNode.at("/properties/projectId/type")
            .asString()).isEqualTo("integer");
        assertThat(schemaNode.get("required")
            .values()).extracting(JsonNode::asString)
                .containsExactlyInAnyOrder("request", "projectId");

        toolCallback.call("{\"request\":\"add a step\",\"projectId\":5}", null);

        assertThat(delegatedInput.get()).isEqualTo("{\"request\":\"add a step\"}");
        assertThat(delegatedToolContext.get()
            .getContext()).containsEntry(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, 5L);
    }

    @Test
    void testOtherFailuresOfTheLookupPropagate() {
        when(automationProjectFacade.getProject(any(Long.class))).thenThrow(new IllegalStateException("down"));

        ToolCallback toolCallback = scopedToolCallback();

        assertThatThrownBy(() -> toolCallback.call("{\"projectId\":6}", null))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testRefusesAWorkflowIdThatIsNotAString() {
        String result = scopedToolCallback().call("{\"workflowId\":123,\"projectId\":7}", null);

        assertThat(result).contains("workflowId must be a string");
        assertThat(delegatedInput.get()).isNull();
    }

    @Test
    void testRefusesAProjectIdThatIsNotAWholeNumber() {
        assertThat(scopedToolCallback().call("{\"projectId\":9.5}", null))
            .contains("Supply the projectId of an Embedded automation");
        assertThat(scopedToolCallback().call("{\"projectId\":\"9\"}", null))
            .contains("Supply the projectId of an Embedded automation");
        assertThat(delegatedInput.get()).isNull();
    }

    @Test
    void testACallerWhoIsNotATenantAdminIsRefused() {
        when(automationProjectFacade.getProject(12L)).thenThrow(new AccessDeniedException("Access Denied"));

        assertThat(scopedToolCallback().call("{\"projectId\":12}", null))
            .contains("do not have permission");
        assertThat(delegatedInput.get()).isNull();
    }

    @Test
    void testTheScopeOverridesAScopeAlreadyInTheCallersContext() {
        scopedToolCallback().call(
            "{\"projectId\":9}",
            new ToolContext(
                Map.of(
                    ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, 99L,
                    ScopedToolContextKeys.TOOL_CONTEXT_PROJECT_OWNER_KEY, "AUTOMATION")));

        assertThat(delegatedToolContext.get()
            .getContext()).containsEntry(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, 9L)
                .containsEntry(
                    ScopedToolContextKeys.TOOL_CONTEXT_PROJECT_OWNER_KEY,
                    ProjectOwner.EMBEDDED_AUTOMATION_PROJECT.name());
    }

    private ToolCallback scopedToolCallback() {
        return EmbeddedAutomationScopedToolCallback.of(
            delegate, delegate.getToolDefinition(), automationProjectFacade);
    }

    private final class RecordingToolCallback implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("getEmbeddedAutomationWorkflow")
                .description("Get a workflow")
                .inputSchema(
                    "{\"type\":\"object\",\"properties\":{\"request\":{\"type\":\"string\"}},"
                        + "\"required\":[\"request\"]}")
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
