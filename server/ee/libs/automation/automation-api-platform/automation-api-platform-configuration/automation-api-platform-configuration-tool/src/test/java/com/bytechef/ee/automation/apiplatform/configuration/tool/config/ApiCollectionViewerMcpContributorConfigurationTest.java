/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint.HttpMethod;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionEndpointDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApiCollectionViewerMcpContributorConfigurationTest {

    private static final String WORKFLOW_UUID = "6f1c2f4e-2c1a-4f53-9d6e-1b5f0c7e8a90";

    private final ApiCollectionFacade apiCollectionFacade = mock(ApiCollectionFacade.class);
    private final ApiCollectionViewerMcpContributorConfiguration configuration =
        new ApiCollectionViewerMcpContributorConfiguration();
    private final ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @BeforeEach
    void beforeEach() {
        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(42L, "Workspace 42")));
    }

    @Test
    void testContributesTheReadToolsWorkspaceScoped() {
        List<ToolCallback> toolCallbacks = contributor().getToolCallbacks();

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactly("listApiCollections", "getApiCollection");
        assertThat(toolCallbacks)
            .allSatisfy(toolCallback -> {
                assertThat(toolCallback).isInstanceOf(WorkspaceScopedFlatToolCallback.class);
                assertThat(toolCallback.getToolDefinition()
                    .inputSchema()).contains("\"workspaceId\"", "\"environment\"");
            });
    }

    @Test
    void testGetApiCollectionReturnsTheEndpointsWithTheirLinkedWorkflows() {
        ProjectWorkflowDTO projectWorkflow = mock(ProjectWorkflowDTO.class);

        when(projectWorkflow.getLabel()).thenReturn("Get customer");
        when(projectWorkflow.getWorkflowUuid()).thenReturn(WORKFLOW_UUID);
        when(apiCollectionFacade.getApiCollection(7L)).thenReturn(apiCollection(42L));
        when(projectWorkflowFacade.getProjectVersionWorkflows(5L, 2, false)).thenReturn(List.of(projectWorkflow));

        String result = callGetApiCollection(42L);

        Map<String, Object> structuredContent = Objects.requireNonNull(shape(result), result);

        assertThat(structuredContent)
            .containsEntry("name", "Customers API")
            .containsEntry("contextPath", "customers")
            .containsEntry("environment", "PRODUCTION")
            .containsEntry("projectName", "CRM");

        List<Map<String, Object>> endpoints = getEndpoints(structuredContent);

        assertThat(endpoints).hasSize(2);
        assertThat(endpoints.getFirst())
            .containsEntry("httpMethod", "GET")
            .containsEntry("path", "/customers/{id}")
            .containsEntry("enabled", true)
            .containsEntry("workflowUuid", WORKFLOW_UUID)
            .containsEntry("workflowLabel", "Get customer");
        assertThat(endpoints.get(1))
            .containsEntry("httpMethod", "DELETE")
            .containsEntry("enabled", false)
            .containsEntry("workflowLabel", null);
    }

    @Test
    void testContributesTheApiCollectionViewerDescriptor() {
        McpAppUiDescriptor descriptor = contributor().getMcpAppUiDescriptors()
            .get("getApiCollection");

        assertThat(descriptor.resourceUri())
            .isEqualTo(ApiCollectionViewerMcpContributorConfiguration.API_COLLECTION_VIEWER_URI);
        assertThat(descriptor.viewerInstruction()).contains("getApiCollection", "listApiCollections");
    }

    @Test
    void testApiCollectionShaperReturnsNullForAnErrorResult() {
        assertThat(shape("{\"error\":\"API collection 7 not found.\"}")).isNull();
        assertThat(shape("[{\"id\":1}]")).isNull();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getEndpoints(Map<String, Object> structuredContent) {
        return (List<Map<String, Object>>) structuredContent.get("endpoints");
    }

    private String callGetApiCollection(long workspaceId) {
        ToolCallback toolCallback = contributor().getToolCallbacks()
            .stream()
            .filter(candidate -> "getApiCollection".equals(candidate.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();

        return toolCallback.call(
            JsonUtils.write(
                Map.of("workspaceId", workspaceId, "environment", "PRODUCTION", "apiCollectionId", 7)));
    }

    private Map<String, Object> shape(String result) {
        McpAppUiDescriptor descriptor = contributor().getMcpAppUiDescriptors()
            .get("getApiCollection");

        return descriptor.structuredContentShaper()
            .apply(result);
    }

    private McpServerToolCallbackContributor contributor() {
        return configuration.apiCollectionViewerMcpContributor(
            apiCollectionFacade, projectWorkflowFacade, workspaceFacade);
    }

    private static ApiCollectionDTO apiCollection(long workspaceId) {
        Project project = new Project();

        project.setId(5L);
        project.setName("CRM");
        project.setWorkspaceId(workspaceId);

        List<ApiCollectionEndpointDTO> endpoints = List.of(
            new ApiCollectionEndpointDTO(
                7L, null, null, true, HttpMethod.GET, 11L, null, null, "getCustomer", "/customers/{id}", 21L, 0,
                WORKFLOW_UUID),
            new ApiCollectionEndpointDTO(
                7L, null, null, false, HttpMethod.DELETE, 12L, null, null, "deleteCustomer", "/customers/{id}", 22L,
                0, "unknown-workflow"));

        return new ApiCollectionDTO(
            1, "customers", null, null, "Customer endpoints", true, endpoints, Environment.PRODUCTION, 7L, null, null,
            "Customers API", project, 5L, null, 30L, 2, List.of(), 0, null);
    }
}
