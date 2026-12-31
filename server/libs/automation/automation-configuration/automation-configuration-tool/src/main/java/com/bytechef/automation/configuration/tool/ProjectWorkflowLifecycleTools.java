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
import com.bytechef.automation.configuration.tool.model.ProjectWorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowCheck;
import com.bytechef.automation.configuration.tool.model.WorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowSaveInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowSummaryInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ProjectWorkflowLifecycleTools {

    private final ProjectWorkflowTools delegate;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowLifecycleTools(ProjectWorkflowTools projectWorkflowTools) {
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
            "and for a reference into a node whose output is only known after it runs, such as a webhook trigger or " +
            "a script task, save a sample output with saveWorkflowNodeSampleOutput. Call it before describing an " +
            "existing workflow as working, complete or ready.")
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
        description = "Full-text search across workflows in projects. Returns a list of workflows matching the search query in name or description. Definitions are not included: call getWorkflow with a workflow id to read one.")
    public List<WorkflowSummaryInfo> searchWorkflows(
        @ToolParam(description = "The search query to match against workflow names and descriptions") String query,
        @ToolParam(required = false, description = "The ID of the project") Long projectId,
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        ToolContext toolContext) {

        return delegate.searchWorkflows(query, projectId, workspaceId, toolContext);
    }

    @Tool(
        description = "Create a new, empty workflow (a manual trigger and no tasks) in a ByteChef project. Its content is authored separately. Returns the created workflow information including id, project id, workflow id, and reference code.")
    public ProjectWorkflowInfo createProjectWorkflow(
        @ToolParam(description = "The ID of the project to add the workflow to") long projectId,
        @ToolParam(description = "The name of the workflow") String name,
        @ToolParam(required = false, description = "A short description of the workflow") @Nullable String description,
        ToolContext toolContext) {

        return delegate.createProjectWorkflow(projectId, emptyDefinition(name, description), toolContext);
    }

    public ProjectWorkflowInfo createProjectWorkflowFromDefinition(
        long projectId, String definition, ToolContext toolContext) {

        return delegate.createProjectWorkflow(projectId, definition, toolContext);
    }

    @Tool(
        description = "Update a workflow: replace its whole definition, or change parameters and add, replace or remove tasks and cluster elements with operations. Base it on the version returned by getWorkflow or the previous updateWorkflow call; if the workflow changed since then the update is rejected and the error says what to read again. Only the DRAFT workflow of a project can be updated: a workflow of a published version is refused and the refusal names the DRAFT workflow to update instead. The definition is validated first: if it has errors, nothing is saved and the errors are listed, so fix them and call this again with the same version. Warnings, such as a missing connection, are returned after a successful save along with the workflow id, name and new version."
            +
            ProjectWorkflowTools.UPDATE_WORKFLOW_OPERATIONS_DESCRIPTION)
    public WorkflowSaveInfo updateWorkflow(
        @ToolParam(description = "The ID of the workflow to update") String workflowId,
        @ToolParam(
            required = false,
            description = "The new definition of the workflow. Needs to be in JSON format similar to " +
                ProjectWorkflowTools.DEFAULT_DEFINITION) @Nullable String definition,
        @ToolParam(
            description = "The version of the workflow, as returned by the getWorkflow call this change is " +
                "based on") int version,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.OPERATIONS_DESCRIPTION) @Nullable List<WorkflowOperationInput> operations,
        @ToolParam(
            required = false, description = ProjectWorkflowTools.KIND_DESCRIPTION) @Nullable WorkflowKind kind,
        ToolContext toolContext) {

        return delegate.updateWorkflow(workflowId, definition, version, operations, kind, toolContext);
    }

    @Tool(description = "Delete a workflow. Returns a confirmation message.")
    public String deleteWorkflow(
        @ToolParam(description = "The ID of the workflow to delete") String workflowId,
        ToolContext toolContext) {

        return delegate.deleteWorkflow(workflowId, toolContext);
    }

    @Tool(
        description = ProjectWorkflowTools.SAVE_WORKFLOW_NODE_SAMPLE_OUTPUT_DESCRIPTION)
    public String saveWorkflowNodeSampleOutput(
        @ToolParam(description = "The id of the workflow the node belongs to") String workflowId,
        @ToolParam(
            description = "The name of the trigger or task, e.g. 'trigger_1' or 'script_1'. Not a cluster element " +
                "inside an AI Agent") String workflowNodeName,
        @ToolParam(
            description = "The sample output as JSON, e.g. {\"body\": {\"name\": \"Ann\", \"email\": " +
                "\"ann@example.com\"}} for a webhook trigger") String sampleOutput,
        ToolContext toolContext) {

        return delegate.saveWorkflowNodeSampleOutput(workflowId, workflowNodeName, sampleOutput, toolContext);
    }

    @Tool(
        description = "Bind a connection the user picked to a workflow node so the workflow can be test-run. Call this "
            +
            "AFTER the workflow exists (createProjectWorkflow or updateWorkflow) AND after choosing a connection: "
            +
            "listConnections lists the connections of the workflow's workspace and environment; the user creates new "
            +
            "ones in the ByteChef UI. NEVER put a connectionId or id inside " +
            "the workflow definition JSON: the definition's 'connections' block only declares the required component " +
            "(componentName/componentVersion). The chosen connection instance is stored separately, per environment, " +
            "by this tool. The connection is bound in the environment of this call. Returns a " +
            "confirmation message.")
    public String saveWorkflowTestConnection(
        @ToolParam(description = "The id of the workflow the node belongs to") String workflowId,
        @ToolParam(
            description = "The workflow node the connection is for: a task or trigger name, e.g. 'sendChannelMessage_1', or the name of a cluster element inside it, e.g. an AI Agent's model 'model_1'") String workflowNodeName,
        @ToolParam(
            description = "The connection key declared in the node's 'connections' block, usually the component name, e.g. 'slack'. Ignored for a cluster element, whose own name is its key") String connectionKey,
        @ToolParam(description = "The id of the connection the user picked") long connectionId,
        ToolContext toolContext) {

        return delegate.saveWorkflowTestConnection(
            workflowId, workflowNodeName, connectionKey, connectionId, toolContext);
    }

    static String emptyDefinition(String name, @Nullable String description) {
        Map<String, Object> definition = new LinkedHashMap<>();

        definition.put("label", name);
        definition.put("description", description == null ? "" : description);
        definition.put("inputs", List.of());
        definition.put("triggers", List.of(Map.of("label", "Manual", "name", "trigger_1", "type", "manual/v1/manual")));
        definition.put("tasks", List.of());

        return JsonUtils.write(definition);
    }
}
