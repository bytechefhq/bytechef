/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint.HttpMethod;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionEndpointDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class GetApiCollectionToolCallback implements ToolCallback {

    static final String TOOL_NAME = "getApiCollection";

    private static final String DESCRIPTION = """
        Get one API collection of the current workspace by its id (listApiCollections finds the id). Returns
        {id, name, description, contextPath, collectionVersion, environment, enabled, projectId, projectName,
        projectVersion, endpoints}; each endpoint is {id, name, httpMethod, path, enabled, workflowUuid,
        workflowLabel}, where the workflow is the project workflow the endpoint runs.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "apiCollectionId": {
                    "type": "number",
                    "description": "The id of the API collection."
                }
            },
            "required": ["apiCollectionId"]
        }""";

    private final ApiCollectionFacade apiCollectionFacade;
    private final ProjectWorkflowFacade projectWorkflowFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GetApiCollectionToolCallback(
        ApiCollectionFacade apiCollectionFacade, ProjectWorkflowFacade projectWorkflowFacade) {

        this.apiCollectionFacade = apiCollectionFacade;
        this.projectWorkflowFacade = projectWorkflowFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            AutomationToolInvocationContext context = AutomationToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = context == null ? null : context.workspaceId();

            if (workspaceId == null) {
                return ToolErrors.toolError("Workspace context unavailable - open this chat from a workspace.");
            }

            GetApiCollectionInput input = JsonUtils.read(toolInput, GetApiCollectionInput.class);

            Long apiCollectionId = input.apiCollectionId();

            if (apiCollectionId == null) {
                return ToolErrors.toolError("apiCollectionId is required.");
            }

            ApiCollectionDTO apiCollection = fetchWorkspaceApiCollection(
                apiCollectionId, workspaceId, context.environmentId());

            if (apiCollection == null) {
                return ToolErrors.toolError("API collection " + apiCollectionId + " not found.");
            }

            return JsonUtils.write(toDetail(apiCollection));
        } catch (JacksonException exception) {
            return ToolErrors.toolError("Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(GetApiCollectionToolCallback.class, TOOL_NAME, exception);
        }
    }

    private @Nullable ApiCollectionDTO fetchWorkspaceApiCollection(
        long apiCollectionId, long workspaceId, @Nullable Long environmentId) {

        ApiCollectionDTO apiCollection;

        try {
            apiCollection = apiCollectionFacade.getApiCollection(apiCollectionId);
        } catch (NoSuchElementException exception) {
            return null;
        }

        Project project = apiCollection.project();

        if (project == null || !Objects.equals(project.getWorkspaceId(), workspaceId)) {
            return null;
        }

        Environment environment = apiCollection.environment();

        if (environmentId != null && (environment == null || environment.ordinal() != environmentId)) {
            return null;
        }

        return apiCollection;
    }

    private ApiCollectionDetail toDetail(ApiCollectionDTO apiCollection) {
        Project project = apiCollection.project();
        Environment environment = apiCollection.environment();

        Map<String, String> workflowLabels = getWorkflowLabels(apiCollection);

        List<ApiCollectionEndpointDetail> endpoints = apiCollection.endpoints()
            .stream()
            .map(endpoint -> toEndpointDetail(endpoint, workflowLabels))
            .toList();

        return new ApiCollectionDetail(
            apiCollection.id(), apiCollection.name(), apiCollection.description(), apiCollection.contextPath(),
            apiCollection.collectionVersion(), environment == null ? null : environment.name(),
            apiCollection.enabled(), apiCollection.projectId(), project.getName(), apiCollection.projectVersion(),
            endpoints);
    }

    private Map<String, String> getWorkflowLabels(ApiCollectionDTO apiCollection) {
        Map<String, String> workflowLabels = new HashMap<>();

        List<ProjectWorkflowDTO> projectWorkflows = projectWorkflowFacade.getProjectVersionWorkflows(
            apiCollection.projectId(), apiCollection.projectVersion(), false);

        for (ProjectWorkflowDTO projectWorkflow : projectWorkflows) {
            String workflowUuid = projectWorkflow.getWorkflowUuid();
            String label = projectWorkflow.getLabel();

            if (workflowUuid != null && label != null) {
                workflowLabels.put(workflowUuid, label);
            }
        }

        return workflowLabels;
    }

    private static ApiCollectionEndpointDetail toEndpointDetail(
        ApiCollectionEndpointDTO endpoint, Map<String, String> workflowLabels) {

        HttpMethod httpMethod = endpoint.httpMethod();
        String workflowUuid = endpoint.workflowUuid();

        return new ApiCollectionEndpointDetail(
            endpoint.id(), endpoint.name(), httpMethod == null ? null : httpMethod.name(), endpoint.path(),
            endpoint.enabled(), workflowUuid, workflowUuid == null ? null : workflowLabels.get(workflowUuid));
    }

    public record GetApiCollectionInput(@Nullable Long apiCollectionId) {
    }

    public record ApiCollectionDetail(
        @Nullable Long id, String name, @Nullable String description, String contextPath, int collectionVersion,
        @Nullable String environment, boolean enabled, long projectId, String projectName, int projectVersion,
        List<ApiCollectionEndpointDetail> endpoints) {

        public ApiCollectionDetail {
            endpoints = List.copyOf(endpoints);
        }
    }

    public record ApiCollectionEndpointDetail(
        @Nullable Long id, String name, @Nullable String httpMethod, String path, boolean enabled,
        @Nullable String workflowUuid, @Nullable String workflowLabel) {
    }
}
