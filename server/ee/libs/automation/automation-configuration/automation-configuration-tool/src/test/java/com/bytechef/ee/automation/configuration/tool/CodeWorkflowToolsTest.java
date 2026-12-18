/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.exception.CodeWorkflowToolErrorType;
import com.bytechef.exception.ExecutionException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class CodeWorkflowToolsTest {

    @Mock
    private ProjectCodeWorkflowFacade projectCodeWorkflowFacade;

    @Mock
    private ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier;

    @Mock
    private WorkspaceFacade workspaceFacade;

    @Test
    void testCreateCodeWorkflowRejectsJavaLanguage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade, workspaceFacade);

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "JAVA", workspaceToolContext(1L)))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    @Test
    void testCreateCodeWorkflowRejectsUnknownLanguage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade, workspaceFacade);

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "COBOL", workspaceToolContext(1L)))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    @Test
    void testCreateCodeWorkflowRejectsBlankLanguage() {
        CodeWorkflowTools tools = new CodeWorkflowTools(projectCodeWorkflowFacade, workspaceFacade);

        assertThatThrownBy(() -> tools.createCodeWorkflow(1L, "my-code-project", "   ", workspaceToolContext(1L)))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(projectCodeWorkflowFacade);
    }

    @Test
    void testListCodeWorkflowsReturnsNullLanguageWhenInfoUnavailable() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier, workspaceFacade);

        Project project = new Project();

        project.setId(1L);
        project.setName("my-code-project");
        project.setWorkspaceId(1L);

        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project));
        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(1L)).thenReturn(Optional.empty());

        List<ReadCodeWorkflowTools.CodeWorkflowProjectInfo> result =
            tools.listCodeWorkflows(null, workspaceToolContext(1L));

        assertThat(result).containsExactly(
            new ReadCodeWorkflowTools.CodeWorkflowProjectInfo(1L, "my-code-project", null));
    }

    private static ToolContext workspaceToolContext(long workspaceId) {
        return new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId));
    }
}
