/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.ee.automation.configuration.dto.CodeWorkflowSourceDTO;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CodeWorkflowViewerMcpContributorConfigurationTest {

    private final CodeWorkflowViewerMcpContributorConfiguration configuration =
        new CodeWorkflowViewerMcpContributorConfiguration();

    @Test
    void testContributesCodeWorkflowToolsWithDescriptor() {
        McpServerToolCallbackContributor contributor = configuration.codeWorkflowViewerMcpContributor(
            mock(ProjectCodeWorkflowFacade.class), mock(ProjectCodeWorkflowInfoSupplier.class),
            mock(WorkspaceFacade.class));

        List<String> toolNames = contributor.getToolCallbacks()
            .stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();

        assertThat(toolNames).containsExactlyInAnyOrder("getCodeWorkflowSource", "listCodeWorkflows");

        Map<String, McpAppUiDescriptor> descriptors = contributor.getMcpAppUiDescriptors();

        assertThat(descriptors.get("getCodeWorkflowSource")
            .resourceUri()).isEqualTo(CodeWorkflowViewerMcpContributorConfiguration.CODE_WORKFLOW_VIEWER_URI);
    }

    @Test
    void testRequiresAdminForTheToolsBackedByAdminOnlyFacadeMethods() {
        McpServerToolCallbackContributor contributor = configuration.codeWorkflowViewerMcpContributor(
            mock(ProjectCodeWorkflowFacade.class), mock(ProjectCodeWorkflowInfoSupplier.class),
            mock(WorkspaceFacade.class));

        assertThat(contributor.isAdminRequired("listCodeWorkflows")).isTrue();
        assertThat(contributor.isAdminRequired("getCodeWorkflowSource")).isTrue();
    }

    @Test
    void testShaperReadsTheSourceFromTheResultTheToolCallbackReturns() {
        String source = "({\n    name: \"leadEnricher\"\n})";

        ProjectCodeWorkflowFacade projectCodeWorkflowFacade = mock(ProjectCodeWorkflowFacade.class);

        Project project = new Project();

        project.setId(1056L);
        project.setWorkspaceId(7L);

        when(projectCodeWorkflowFacade.getCodeWorkflowProjects()).thenReturn(List.of(project));
        when(projectCodeWorkflowFacade.getCodeWorkflowSource(1056L))
            .thenReturn(new CodeWorkflowSourceDTO(1056L, Language.JAVASCRIPT, source, 4));

        McpServerToolCallbackContributor contributor = configuration.codeWorkflowViewerMcpContributor(
            projectCodeWorkflowFacade, mock(ProjectCodeWorkflowInfoSupplier.class), mock(WorkspaceFacade.class));

        Map<String, McpAppUiDescriptor> descriptors = contributor.getMcpAppUiDescriptors();

        String codeWorkflowResult = findToolCallback(contributor, "getCodeWorkflowSource").call(
            "{\"projectId\":1056}",
            new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L)));

        assertThat(descriptors.get("getCodeWorkflowSource")
            .structuredContentShaper()
            .apply(codeWorkflowResult)).containsEntry("source", source);
    }

    private static ToolCallback findToolCallback(McpServerToolCallbackContributor contributor, String toolName) {
        return contributor.getToolCallbacks()
            .stream()
            .filter(toolCallback -> toolName.equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();
    }
}
