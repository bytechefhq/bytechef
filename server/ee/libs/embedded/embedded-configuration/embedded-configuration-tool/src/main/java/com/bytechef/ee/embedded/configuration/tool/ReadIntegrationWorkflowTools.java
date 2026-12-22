/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowInfo;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ReadIntegrationWorkflowTools {

    private final IntegrationWorkflowTools delegate;

    @SuppressFBWarnings("EI")
    public ReadIntegrationWorkflowTools(IntegrationWorkflowTools integrationWorkflowTools) {
        this.delegate = integrationWorkflowTools;
    }

    @Tool(description = IntegrationWorkflowTools.GET_WORKFLOW_DESCRIPTION)
    public IntegrationWorkflowInfo getWorkflow(
        @ToolParam(description = "The ID of the workflow to retrieve") String workflowId,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.GET_WORKFLOW_VIEW_DESCRIPTION) @Nullable WorkflowView view,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.GET_WORKFLOW_NODE_NAMES_DESCRIPTION) @Nullable List<String> nodeNames) {

        return delegate.getWorkflow(workflowId, view, nodeNames);
    }

    @Tool(
        description = "List all workflows in an integration. Returns a list of workflows with their basic information including workflow_id, integration_workflow_id, name and description")
    public List<IntegrationWorkflowInfo> listWorkflows(
        @ToolParam(description = "The ID of the integration") long integrationId) {
        return delegate.listWorkflows(integrationId);
    }

    @Tool(
        description = "Full-text search across integration workflows. Returns a list of workflows matching the search query in name or description.")
    public List<IntegrationWorkflowInfo> searchWorkflows(
        @ToolParam(description = "The search query to match against workflow names and descriptions") String query,
        @ToolParam(required = false, description = "The ID of the integration") Long integrationId) {
        return delegate.searchWorkflows(query, integrationId);
    }
}
