/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowTools.CodeWorkflowSourceSaveInfo;
import com.bytechef.ee.automation.configuration.tool.exception.CodeWorkflowToolErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class CodeWorkflowToolsTest {

    private static final String VERSION_CONFLICT_MESSAGE =
        "Code workflow project 5 was modified after version 2 was read (current version 3), so nothing was " +
            "written. Call getCodeWorkflowSource to read the source again, re-apply your changes to it and retry " +
            "updateCodeWorkflowSource with the version it returns.";

    @Mock
    private ProjectCodeWorkflowFacade projectCodeWorkflowFacade;

    @Test
    void testCreateCodeWorkflowReturnsConfirmationMessage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        Project project = new Project();

        project.setId(7L);
        project.setName("my-code-project");

        when(projectCodeWorkflowFacade.createEmptyCodeWorkflow(1L, "my-code-project", Language.JAVASCRIPT))
            .thenReturn(project);

        String result = tools.createCodeWorkflow(1L, "my-code-project", "JAVASCRIPT");

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(1L, "my-code-project", Language.JAVASCRIPT);
        assertThat(result).contains("7")
            .contains("my-code-project");
    }

    @Test
    void testCreateCodeWorkflowDefaultsWorkspaceIdWhenOmitted() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        Project project = new Project();

        project.setId(7L);
        project.setName("my-code-project");

        when(projectCodeWorkflowFacade.createEmptyCodeWorkflow(
            Workspace.DEFAULT_WORKSPACE_ID, "my-code-project", Language.JAVASCRIPT))
                .thenReturn(project);

        String result = tools.createCodeWorkflow(null, "my-code-project", "JAVASCRIPT");

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(
            Workspace.DEFAULT_WORKSPACE_ID, "my-code-project", Language.JAVASCRIPT);
        assertThat(result).contains("7")
            .contains("my-code-project");
    }

    @Test
    void testCreateCodeWorkflowUsesExplicitWorkspaceIdWhenProvided() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        Project project = new Project();

        project.setId(9L);
        project.setName("my-code-project");

        when(projectCodeWorkflowFacade.createEmptyCodeWorkflow(42L, "my-code-project", Language.JAVASCRIPT))
            .thenReturn(project);

        String result = tools.createCodeWorkflow(42L, "my-code-project", "JAVASCRIPT");

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(42L, "my-code-project", Language.JAVASCRIPT);
        assertThat(result).contains("9")
            .contains("my-code-project");
    }

    @Test
    void testCreateCodeWorkflowAcceptsLanguageNameCaseInsensitively() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        Project project = new Project();

        project.setId(3L);
        project.setName("my-code-project");

        when(projectCodeWorkflowFacade.createEmptyCodeWorkflow(1L, "my-code-project", Language.PYTHON))
            .thenReturn(project);

        tools.createCodeWorkflow(1L, "my-code-project", "python");

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(1L, "my-code-project", Language.PYTHON);
    }

    @Test
    void testCreateCodeWorkflowThrowsExecutionExceptionOnFacadeFailure() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        when(projectCodeWorkflowFacade.createEmptyCodeWorkflow(anyLong(), anyString(), any()))
            .thenThrow(new RuntimeException("boom"));

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "JAVASCRIPT"))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.CREATE.getErrorKey());
    }

    @Test
    void testCreateCodeWorkflowRejectsJavaLanguage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "JAVA"))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    @Test
    void testCreateCodeWorkflowRejectsUnknownLanguage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "COBOL"))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    @Test
    void testCreateCodeWorkflowRejectsBlankLanguage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "   "))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    @Test
    void testUpdateSourceSavesAndRaisesVersion() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        when(projectCodeWorkflowFacade.updateCodeWorkflowSource(5L, "({name: 'my-code-project'})", 3))
            .thenReturn(4);

        CodeWorkflowSourceSaveInfo result = tools.updateCodeWorkflowSource(5L, "({name: 'my-code-project'})", 3);

        assertThat(result).isEqualTo(new CodeWorkflowSourceSaveInfo(5L, 4));
    }

    @Test
    void testUpdateSourceRefusesStaleVersion() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        doThrow(new ConfigurationException(VERSION_CONFLICT_MESSAGE, CodeWorkflowToolErrorType.UPDATE_SOURCE))
            .when(projectCodeWorkflowFacade)
            .updateCodeWorkflowSource(5L, "content", 2);

        ToolCallback toolCallback = findToolCallback(tools, "updateCodeWorkflowSource");

        assertThatThrownBy(
            () -> toolCallback.call("{\"projectId\":5,\"content\":\"content\",\"version\":2}"))
                .isInstanceOf(ToolExecutionException.class)
                .hasMessage("Failed to update code workflow source: " + VERSION_CONFLICT_MESSAGE)
                .hasMessageContaining("read the source again");
    }

    @Test
    void testUpdateSourceWithoutVersionStillSaves() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        when(projectCodeWorkflowFacade.updateCodeWorkflowSource(5L, "content", null)).thenReturn(4);

        ToolCallback toolCallback = findToolCallback(tools, "updateCodeWorkflowSource");

        String result = toolCallback.call("{\"projectId\":5,\"content\":\"content\"}");

        Map<String, Object> resultMap = JsonUtils.readMap(result, Object.class);

        assertThat(resultMap).containsEntry("projectId", 5)
            .containsEntry("version", 4);

        verify(projectCodeWorkflowFacade).updateCodeWorkflowSource(5L, "content", null);
    }

    @Test
    void testUpdateSourceRefusesSourceThatDoesNotLoad() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        String loadFailureMessage = "Failed to load code workflow source: SyntaxError: <unknown>:1:5 Expected ; " +
            "but found is";

        doThrow(new ConfigurationException(loadFailureMessage, CodeWorkflowToolErrorType.UPDATE_SOURCE))
            .when(projectCodeWorkflowFacade)
            .updateCodeWorkflowSource(5L, "this is not valid", 3);

        ToolCallback toolCallback = findToolCallback(tools, "updateCodeWorkflowSource");

        assertThatThrownBy(
            () -> toolCallback.call("{\"projectId\":5,\"content\":\"this is not valid\",\"version\":3}"))
                .isInstanceOf(ToolExecutionException.class)
                .hasMessage("Failed to update code workflow source: " + loadFailureMessage);
    }

    @Test
    void testUpdateSourceDescribesTheVersionAsTheGuardAgainstOverwritingAnotherEdit() {
        ToolCallback toolCallback = findToolCallback(
            new CodeWorkflowTools(projectCodeWorkflowFacade), "updateCodeWorkflowSource");

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema()).contains("getCodeWorkflowSource")
            .contains("someone else");
    }

    @Test
    void testUpdateCodeWorkflowSourceThrowsExecutionExceptionOnFacadeFailure() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        doThrow(new RuntimeException("boom"))
            .when(projectCodeWorkflowFacade)
            .updateCodeWorkflowSource(5L, "content", null);

        assertThatThrownBy(() -> tools.updateCodeWorkflowSource(5L, "content", null))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UPDATE_SOURCE.getErrorKey());
    }

    @Test
    void testCreateCodeWorkflowReportsTheExceptionTypeInsteadOfItsMessage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        when(projectCodeWorkflowFacade.createEmptyCodeWorkflow(anyLong(), anyString(), any()))
            .thenThrow(new IllegalStateException("jdbc:postgresql://db.internal:5432/bytechef refused"));

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "JAVASCRIPT"))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to create code workflow project: IllegalStateException");
    }

    @Test
    void testCreateCodeWorkflowReportsAccessDeniedWithoutItsMessage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        when(projectCodeWorkflowFacade.createEmptyCodeWorkflow(anyLong(), anyString(), any()))
            .thenThrow(new AccessDeniedException("Access Denied for user admin@localhost.com"));

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "JAVASCRIPT"))
            .isInstanceOf(ExecutionException.class)
            .hasMessage(
                "Failed to create code workflow project: not permitted, the current user lacks permission for " +
                    "this operation");
    }

    @Test
    void testUpdateCodeWorkflowSourceKeepsAUserFacingMessage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        doThrow(new IllegalArgumentException("Project 5 is not a code workflow"))
            .when(projectCodeWorkflowFacade)
            .updateCodeWorkflowSource(5L, "content", null);

        assertThatThrownBy(() -> tools.updateCodeWorkflowSource(5L, "content", null))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to update code workflow source: Project 5 is not a code workflow");
    }

    @Test
    void testUpdateCodeWorkflowSourceRethrowsAnExecutionExceptionUnchanged() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        ExecutionException executionException = new ExecutionException(
            "Source does not compile", CodeWorkflowToolErrorType.UPDATE_SOURCE);

        doThrow(executionException)
            .when(projectCodeWorkflowFacade)
            .updateCodeWorkflowSource(5L, "content", null);

        assertThatThrownBy(() -> tools.updateCodeWorkflowSource(5L, "content", null))
            .isSameAs(executionException);
    }

    @Test
    void testUpdateCodeWorkflowSourceReportsTheExceptionTypeInsteadOfItsMessage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade);

        doThrow(new IllegalStateException("/var/lib/bytechef/code-workflows/5.js is locked"))
            .when(projectCodeWorkflowFacade)
            .updateCodeWorkflowSource(5L, "content", null);

        assertThatThrownBy(() -> tools.updateCodeWorkflowSource(5L, "content", null))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to update code workflow source: IllegalStateException");
    }

    private static ToolCallback findToolCallback(Object tools, String toolName) {
        return Arrays.stream(ToolCallbacks.from(tools))
            .filter(toolCallback -> {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                return toolName.equals(toolDefinition.name());
            })
            .findFirst()
            .orElseThrow();
    }
}
