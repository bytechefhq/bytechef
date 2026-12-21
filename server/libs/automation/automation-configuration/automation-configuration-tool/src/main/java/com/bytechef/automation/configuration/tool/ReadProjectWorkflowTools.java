/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.tool;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.tool.model.WorkflowCheck;
import com.bytechef.automation.configuration.tool.model.WorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowSummaryInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Read-only project workflow tools implementation that delegates to ProjectWorkflowTools.
 *
 * @author Ivica Cardic
 * @author Marko Kriskovic
 */
@Component
public class ReadProjectWorkflowTools {

    private final ProjectWorkflowTools delegate;

    @SuppressFBWarnings("EI")
    public ReadProjectWorkflowTools(ProjectWorkflowTools projectWorkflowTools) {
        this.delegate = projectWorkflowTools;
    }

    @Tool(description = ProjectWorkflowTools.GET_WORKFLOW_DESCRIPTION)
    public WorkflowInfo getWorkflow(
        @ToolParam(description = "The ID of the workflow to retrieve") String workflowId,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.GET_WORKFLOW_VIEW_DESCRIPTION) @Nullable WorkflowView view,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.GET_WORKFLOW_NODE_NAMES_DESCRIPTION) @Nullable List<String> nodeNames,
        ToolContext toolContext) {

        return delegate.getWorkflow(workflowId, view, nodeNames, toolContext);
    }

    @Tool(
        description = "Check a saved workflow the way the workflow editor does and return every error it would flag: " +
            "missing connections, data pills that reference nothing, unknown resources such as data tables, invalid " +
            "parameters. An empty issues list means the editor shows no errors. Issues with userAction true need " +
            "the user, such as a connection to create. Warnings are the editor's warnings: name each one to the user, "
            +
            "and for a reference into a task whose output is only known after it runs, such as a script task, say a " +
            "test run will confirm it. Call it before describing an existing workflow as working, complete or ready.")
    public WorkflowCheck checkWorkflow(
        @ToolParam(description = "The id of the workflow to check") String workflowId, ToolContext toolContext) {

        return delegate.checkWorkflow(workflowId, toolContext);
    }

    @Tool(
        description = "List all workflows in a project. Returns a list of workflows with their basic information including id, name and description. Pass a query to return only the workflows whose name or description contains it. Definitions are not included: call getWorkflow with a workflow id to read one.")
    public List<WorkflowSummaryInfo> listWorkflows(
        @ToolParam(description = "The ID of the project") long projectId,
        @ToolParam(
            required = false,
            description = "Optional text to match against workflow names and descriptions, case-insensitively. Omit it to list every workflow of the project.") @Nullable String query,
        ToolContext toolContext) {

        return delegate.listWorkflows(projectId, query, toolContext);
    }

    @Tool(
        description = "Full-text search across the workflows of a project, or of every project in a workspace. Returns a list of workflows matching the search query in name or description. In an embedded chat confined to one project, only that project is searched, workspaceId is ignored, and any other projectId is an error. Definitions are not included: call getWorkflow with a workflow id to read one.")
    public List<WorkflowSummaryInfo> searchWorkflows(
        @ToolParam(description = "The search query to match against workflow names and descriptions") String query,
        @ToolParam(required = false, description = "The ID of the project") Long projectId,
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        ToolContext toolContext) {

        return delegate.searchWorkflows(query, projectId, workspaceId, toolContext);
    }
}
