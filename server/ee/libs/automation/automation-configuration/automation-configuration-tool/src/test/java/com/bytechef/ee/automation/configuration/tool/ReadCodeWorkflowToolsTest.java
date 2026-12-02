/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.dto.CodeWorkflowSourceDTO;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.exception.CodeWorkflowToolErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ExecutionException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class ReadCodeWorkflowToolsTest {

    @Mock
    private ProjectCodeWorkflowFacade projectCodeWorkflowFacade;

    @Mock
    private ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier;

    @Test
    void testGetSourceReturnsVersion() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        CodeWorkflowSourceDTO codeWorkflowSourceDTO = new CodeWorkflowSourceDTO(
            3L, Language.JAVASCRIPT, "({name: 'my-code-project'})", 4);

        when(projectCodeWorkflowFacade.getCodeWorkflowSource(3L)).thenReturn(codeWorkflowSourceDTO);

        CodeWorkflowSourceDTO result = tools.getCodeWorkflowSource(3L);

        assertThat(result).isEqualTo(codeWorkflowSourceDTO);
    }

    @Test
    void testGetSourceReturnsTheVersionToTheToolCaller() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        when(projectCodeWorkflowFacade.getCodeWorkflowSource(3L))
            .thenReturn(new CodeWorkflowSourceDTO(3L, Language.PYTHON, "project = {}", 4));

        ToolCallback toolCallback = findToolCallback(tools, "getCodeWorkflowSource");

        String result = toolCallback.call("{\"projectId\":3}");

        Map<String, Object> resultMap = JsonUtils.readMap(result, Object.class);

        assertThat(resultMap).containsEntry("projectId", 3)
            .containsEntry("language", "PYTHON")
            .containsEntry("source", "project = {}")
            .containsEntry("version", 4);
    }

    @Test
    void testGetCodeWorkflowSourceThrowsExecutionExceptionOnFacadeFailure() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        when(projectCodeWorkflowFacade.getCodeWorkflowSource(3L)).thenThrow(new RuntimeException("boom"));

        assertThatThrownBy(() -> tools.getCodeWorkflowSource(3L))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.GET_SOURCE.getErrorKey());
    }

    @Test
    void testListCodeWorkflowsReturnsFacadeListWithResolvedLanguage() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        Project project = new Project();

        project.setId(1L);
        project.setName("my-code-project");

        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project));
        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(1L))
            .thenReturn(Optional.of(new CodeWorkflowInfo("JAVASCRIPT")));

        List<ReadCodeWorkflowTools.CodeWorkflowProjectInfo> result = tools.listCodeWorkflows();

        verify(projectCodeWorkflowFacade).getCodeWorkflowProjects();
        assertThat(result).containsExactly(
            new ReadCodeWorkflowTools.CodeWorkflowProjectInfo(1L, "my-code-project", "JAVASCRIPT"));
    }

    @Test
    void testListCodeWorkflowsReturnsNullLanguageWhenInfoUnavailable() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        Project project = new Project();

        project.setId(1L);
        project.setName("my-code-project");

        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project));
        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(1L)).thenReturn(Optional.empty());

        List<ReadCodeWorkflowTools.CodeWorkflowProjectInfo> result = tools.listCodeWorkflows();

        assertThat(result).containsExactly(
            new ReadCodeWorkflowTools.CodeWorkflowProjectInfo(1L, "my-code-project", null));
    }

    @Test
    void testListCodeWorkflowsThrowsExecutionExceptionOnFacadeFailure() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenThrow(new RuntimeException("boom"));

        assertThatThrownBy(tools::listCodeWorkflows)
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.LIST.getErrorKey());
    }

    @Test
    void testGetCodeWorkflowSourceReportsTheExceptionTypeInsteadOfItsMessage() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        when(projectCodeWorkflowFacade.getCodeWorkflowSource(3L))
            .thenThrow(new IllegalStateException("/var/lib/bytechef/code-workflows/3.js is missing"));

        assertThatThrownBy(() -> tools.getCodeWorkflowSource(3L))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to get code workflow source: IllegalStateException");
    }

    @Test
    void testListCodeWorkflowsReportsTheExceptionTypeInsteadOfItsMessage() {
        ReadCodeWorkflowTools tools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier);

        when(projectCodeWorkflowFacade.getCodeWorkflowProjects())
            .thenThrow(new IllegalStateException("connection to db.internal refused"));

        assertThatThrownBy(tools::listCodeWorkflows)
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to list code workflow projects: IllegalStateException");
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
