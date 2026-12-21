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

import static com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType.GET_WORKFLOW;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.ai.tool.WorkspaceNotAccessibleException;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.tool.model.ProjectWorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowCheck;
import com.bytechef.automation.configuration.tool.model.WorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowSaveInfo;
import com.bytechef.automation.configuration.tool.util.WorkflowPersistCaptureUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * The ProjectWorkflowTools class provides utility methods and components to facilitate the management and execution of
 * project workflows.
 *
 * @author Ivica Cardic
 * @author Marko Kriskovic
 */
@Component
public class ProjectWorkflowTools {

    private static final Logger log = LoggerFactory.getLogger(ProjectWorkflowTools.class);

    static final String DEFAULT_DEFINITION = """
        {
            "label": "workflowName",
            "description": "workflowDescription",
            "inputs": [],
            "triggers": [
                {
                    "label": "Manual",
                    "name": "trigger_1",
                    "type": "manual/v1/manual"
                }
            ],
            "tasks": []
        }
        """;

    static final String INPUTS_FORMAT =
        " Each entry of 'inputs' has name, label, type (boolean, date, date_time, time, integer, number or string) " +
            "and required. A Component property input, whose value the user picks from a component's own input " +
            "such as a Slack channel, has no type and sets componentName, componentVersion and groupName (one of " +
            "that component's input groups) instead.";

    static final String SAVE_WORKFLOW_NODE_SAMPLE_OUTPUT_DESCRIPTION =
        "Save a sample output for a workflow trigger or task, so the editor knows its fields and example values " +
            "before the first test run. Call it after createProjectWorkflow or updateWorkflow for each node whose " +
            "output is only known after it runs, such as a webhook trigger, a script task or an HTTP client " +
            "request, when later steps reference it. For a node whose definition has an output schema the sample " +
            "only adds example values: it must match that schema, which stays as it is. The sample must contain " +
            "every field your references use, with the value types and realistic values the user's request " +
            "implies. It replaces any output the node already has, including one from a test run, so call it only " +
            "for a node with no output yet or whose fields must change. The sample is saved in the environment of " +
            "this call. Returns what was done and the workflow's remaining validation issues.";

    private static final String AGENT_TOOL_ENVIRONMENT_ID_KEY = "bytechef.agentTool.environmentId";
    private static final String PERSISTED_WORKFLOW_CAPTURE_KEY = "bytechef.workflowEditor.persistedWorkflows";
    private static final String DEFAULT_WORKFLOW_NAME = "Workflow";

    private final ComponentDefinitionFacade componentDefinitionFacade;
    private final ProjectFacade projectFacade;
    private final ProjectWorkflowFacade projectWorkflowFacade;
    private final ScopedProjectGuard scopedProjectGuard;
    private final ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider;
    private final ToolArtifactRecorder toolArtifactRecorder;
    private final ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider;
    private final WorkspaceConnectionFacade workspaceConnectionFacade;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowTools(
        ComponentDefinitionFacade componentDefinitionFacade, ProjectFacade projectFacade,
        ProjectWorkflowFacade projectWorkflowFacade, ScopedProjectGuard scopedProjectGuard,
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider,
        ToolArtifactRecorder toolArtifactRecorder,
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider,
        WorkspaceConnectionFacade workspaceConnectionFacade, WorkspaceFacade workspaceFacade) {

        this.componentDefinitionFacade = componentDefinitionFacade;
        this.projectFacade = projectFacade;
        this.projectWorkflowFacade = projectWorkflowFacade;
        this.scopedProjectGuard = scopedProjectGuard;
        this.persistedWorkflowCheckerProvider = persistedWorkflowCheckerProvider;
        this.toolArtifactRecorder = toolArtifactRecorder;
        this.workflowValidatorFacadeProvider = workflowValidatorFacadeProvider;
        this.workspaceConnectionFacade = workspaceConnectionFacade;
        this.workspaceFacade = workspaceFacade;
    }

    @Tool(
        description = "Get comprehensive information about a specific workflow. Returns detailed workflow information including id, name, description, version, definition, project workflow id, created date, last modified date.")
    public WorkflowInfo getWorkflow(
        @ToolParam(description = "The ID of the workflow to retrieve") String workflowId, ToolContext toolContext) {

        scopedProjectGuard.checkWorkflow(workflowId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext, GET_WORKFLOW);

        try {
            ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getWorkflow({}): Retrieved workflow {}", workflowId, projectWorkflowDTO.getProjectWorkflowId());
            }

            return new WorkflowInfo(
                projectWorkflowDTO.getId(), projectWorkflowDTO.getProjectWorkflowId(),
                projectWorkflowDTO.getWorkflowUuid(), projectWorkflowDTO.getLabel(),
                projectWorkflowDTO.getDescription(), projectWorkflowDTO.getDefinition(),
                projectWorkflowDTO.getVersion(), projectWorkflowDTO.getCreatedDate(),
                projectWorkflowDTO.getLastModifiedDate());
        } catch (Exception e) {
            log.error("getWorkflow({}): Failed to get workflow {}", workflowId, workflowId, e);

            throw ToolUtils.toToolExecutionException("get workflow", e, GET_WORKFLOW);
        }
    }

    public WorkflowCheck checkWorkflow(String workflowId, ToolContext toolContext) {
        scopedProjectGuard.checkWorkflow(workflowId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext, GET_WORKFLOW);

        PersistedWorkflowChecker persistedWorkflowChecker = persistedWorkflowCheckerProvider.getIfAvailable();

        if (persistedWorkflowChecker == null) {
            throw new IllegalStateException("Workflow checking is unavailable on this server.");
        }

        return new WorkflowCheck(
            workflowId, persistedWorkflowChecker.check(workflowId), persistedWorkflowChecker.checkWarnings(workflowId));
    }

    @Tool(
        description = "List all workflows in a project. Returns a list of workflows with their basic information including id, name and description. Pass a query to return only the workflows whose name or description contains it.")
    public List<WorkflowInfo> listWorkflows(
        @ToolParam(description = "The ID of the project") long projectId,
        @ToolParam(
            required = false,
            description = "Optional text to match against workflow names and descriptions, case-insensitively. Omit it to list every workflow of the project.") @Nullable String query,
        ToolContext toolContext) {

        scopedProjectGuard.checkProject(projectId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext,
            ProjectWorkflowErrorType.LIST_WORKFLOWS);

        try {
            List<WorkflowInfo> workflowInfos = getMatchingWorkflows(
                projectWorkflowFacade.getProjectWorkflows(projectId), query);

            if (log.isDebugEnabled()) {
                log.debug("listWorkflows({}, {}): Found {} workflows", projectId, query, workflowInfos.size());
            }

            return workflowInfos;
        } catch (Exception e) {
            log.error("listWorkflows({}, {}): Failed to list project workflows", projectId, query, e);

            throw ToolUtils.toToolExecutionException("list project workflows", e,
                ProjectWorkflowErrorType.LIST_WORKFLOWS);
        }
    }

    @Tool(
        description = "Full-text search across the workflows of a workspace's projects. Returns a list of workflows matching the search query in name or description. An empty list means nothing matched; a project outside the workspace, or an invocation whose workspace cannot be resolved, is reported as an error instead. In an embedded chat confined to one project, only that project is searched, workspaceId is ignored, and any other projectId is an error.")
    public List<WorkflowInfo> searchWorkflows(
        @ToolParam(description = "The search query to match against workflow names and descriptions") String query,
        @ToolParam(required = false, description = "The ID of the project") Long projectId,
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        ToolContext toolContext) {

        if (projectId != null) {
            scopedProjectGuard.checkProject(projectId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext,
                ProjectWorkflowErrorType.SEARCH_WORKFLOWS);
        }

        Long scopedProjectId = scopedProjectGuard.fetchScopedProjectId(toolContext);

        if (scopedProjectId != null) {
            projectId = scopedProjectId;
            workspaceId = null;
        }

        Long resolvedWorkspaceId = null;

        if (scopedProjectId == null) {
            try {
                resolvedWorkspaceId = AutomationToolInvocationContext.resolveWorkspaceId(
                    workspaceId, toolContext, workspaceFacade);
            } catch (WorkspaceNotAccessibleException exception) {
                throw new ExecutionException(
                    exception.getMessage(), exception, ProjectWorkflowErrorType.SEARCH_WORKFLOWS);
            }
        }

        if (projectId == null && resolvedWorkspaceId == null) {
            throw new ExecutionException(
                "Either projectId or workspaceId is required - call listWorkspaces to find the workspace id.",
                ProjectWorkflowErrorType.SEARCH_WORKFLOWS);
        }

        try {
            List<ProjectWorkflowDTO> allWorkflows = projectId == null
                ? projectFacade.getWorkspaceProjectWorkflows(resolvedWorkspaceId)
                : projectWorkflowFacade.getProjectWorkflows(projectId);

            List<WorkflowInfo> matchingWorkflow = getMatchingWorkflows(allWorkflows, query);

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchWorkflows({}, {}): Found {} workflows matching query '{}'", query, projectId,
                    matchingWorkflow.size(), query);
            }

            return matchingWorkflow;
        } catch (ExecutionException executionException) {
            throw executionException;
        } catch (Exception e) {
            log.error("searchWorkflows({}, {}): Failed to search workflows with query '{}'", query, projectId, query,
                e);
            throw ToolUtils.toToolExecutionException("search workflows", e, ProjectWorkflowErrorType.SEARCH_WORKFLOWS);
        }
    }

    @Tool(
        description = "Create a new workflow in a ByteChef project. The definition is validated first: if it has errors, nothing is saved and the errors are returned, so fix them and call this again with the complete definition. Returns the created workflow information including id, project id, workflow id, reference code and the validation warnings of the saved definition; fix every warning with updateWorkflow before you tell the user the workflow is ready. A property that might not exist in the output of a node whose output is only known after it runs, such as a webhook trigger, a script task or an HTTP client request, means that node has no sample output yet: keep the reference and save one with saveWorkflowNodeSampleOutput if you have that tool, otherwise tell the user a test run will confirm it.")
    public ProjectWorkflowInfo createProjectWorkflow(
        @ToolParam(description = "The ID of the project to add the workflow to") long projectId,
        @ToolParam(
            description = "The definition for the workflow. Needs to be in JSON format similar to " +
                DEFAULT_DEFINITION + INPUTS_FORMAT) String definition,
        ToolContext toolContext) {

        scopedProjectGuard.checkProject(projectId, ScopedProjectGuard.WORKFLOW_CREATE, toolContext,
            ProjectWorkflowErrorType.CREATE_WORKFLOW);
        checkAllowedComponents(definition, toolContext, ProjectWorkflowErrorType.CREATE_WORKFLOW);
        List<String> warnings = validateBeforeSave(
            definition, null, ProjectWorkflowErrorType.CREATE_WORKFLOW, toolContext);

        ProjectWorkflowInfo filledProjectWorkflowInfo = fillEmptyTargetWorkflow(
            projectId, definition, warnings, toolContext);

        if (filledProjectWorkflowInfo != null) {
            return filledProjectWorkflowInfo;
        }

        try {
            ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(projectId, definition);

            if (log.isDebugEnabled()) {
                log.debug("createProjectWorkflow({}): Created workflow for project {}", projectId, projectId);
            }

            capturePersistedWorkflow(
                toolContext, true, projectWorkflow.getWorkflowId(), projectWorkflow.getProjectId(),
                projectWorkflow.getId(), extractWorkflowName(definition));

            recordWorkflowArtifact(
                toolContext, true, projectWorkflow.getWorkflowId(), projectWorkflow.getProjectId(),
                projectWorkflow.getId(), extractWorkflowName(definition));

            return new ProjectWorkflowInfo(
                projectWorkflow.getId(), projectWorkflow.getProjectId(), projectWorkflow.getProjectVersion(),
                projectWorkflow.getWorkflowId(), projectWorkflow.getUuidAsString(),
                projectWorkflow.getCreatedDate() != null ? projectWorkflow.getCreatedDate() : null,
                projectWorkflow.getLastModifiedDate() != null ? projectWorkflow.getLastModifiedDate() : null,
                warnings);
        } catch (Exception e) {
            log.error(
                "createProjectWorkflow({}): Failed to create workflow for project {}", projectId, projectId, e);

            throw ToolUtils.toToolExecutionException("create project workflow", e,
                ProjectWorkflowErrorType.CREATE_WORKFLOW);
        }
    }

    private @Nullable ProjectWorkflowInfo fillEmptyTargetWorkflow(
        long projectId, String definition, List<String> warnings, @Nullable ToolContext toolContext) {

        String targetWorkflowId = toolContext == null
            ? null : WorkflowPersistCaptureUtils.fetchTargetWorkflowId(toolContext.getContext());

        if (targetWorkflowId == null) {
            return null;
        }

        ProjectWorkflowDTO targetProjectWorkflowDTO;

        try {
            if (projectWorkflowFacade.getWorkflowProjectId(targetWorkflowId) != projectId) {
                return null;
            }

            targetProjectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(targetWorkflowId);
        } catch (RuntimeException exception) {
            log.debug("fillEmptyTargetWorkflow({}): the target workflow could not be read", targetWorkflowId,
                exception);

            return null;
        }

        if (hasTasks(targetProjectWorkflowDTO.getDefinition())) {
            return null;
        }

        ProjectWorkflowDTO updatedProjectWorkflowDTO = projectWorkflowFacade.updateWorkflow(
            targetProjectWorkflowDTO.getId(), definition, targetProjectWorkflowDTO.getVersion());

        captureUpdatedWorkflow(toolContext, targetWorkflowId, updatedProjectWorkflowDTO, definition);

        return new ProjectWorkflowInfo(
            updatedProjectWorkflowDTO.getProjectWorkflowId(), projectId, updatedProjectWorkflowDTO.getProjectVersion(),
            targetWorkflowId, updatedProjectWorkflowDTO.getWorkflowUuid(), updatedProjectWorkflowDTO.getCreatedDate(),
            updatedProjectWorkflowDTO.getLastModifiedDate(), warnings);
    }

    private List<String> validateBeforeSave(
        String definition, @Nullable String workflowId, ProjectWorkflowErrorType projectWorkflowErrorType,
        @Nullable ToolContext toolContext) {

        WorkflowValidatorFacade workflowValidatorFacade = workflowValidatorFacadeProvider.getIfAvailable();

        if (workflowValidatorFacade == null) {
            return List.of();
        }

        int environmentId = resolveValidationEnvironmentId(toolContext);

        WorkflowValidatorFacade.WorkflowValidationResult workflowValidationResult =
            workflowValidatorFacade.validateWorkflow(definition, workflowId, environmentId);

        List<String> errors = workflowValidationResult.savingErrors();

        if (!errors.isEmpty()) {
            throw new ExecutionException(
                "Nothing was saved: the workflow definition has " + errors.size() + " validation error(s). Fix " +
                    "every one of them and save the complete definition again.\n- " + String.join("\n- ", errors),
                projectWorkflowErrorType);
        }

        List<String> warnings = new ArrayList<>(workflowValidationResult.warnings());

        warnings.addAll(workflowValidationResult.errors());

        return warnings;
    }

    private static int resolveValidationEnvironmentId(@Nullable ToolContext toolContext) {
        return Math.toIntExact(AutomationToolInvocationContext.resolveEnvironmentId(null, toolContext));
    }

    private static boolean hasTasks(@Nullable String definition) {
        if (definition == null || definition.isBlank()) {
            return false;
        }

        return JsonUtils.readMap(definition)
            .get("tasks") instanceof List<?> tasks && !tasks.isEmpty();
    }

    @Tool(description = "Delete a workflow. Returns a confirmation message.")
    public String deleteWorkflow(
        @ToolParam(description = "The ID of the workflow to delete") String workflowId, ToolContext toolContext) {

        scopedProjectGuard.checkWorkflow(workflowId, ScopedProjectGuard.WORKFLOW_DELETE, toolContext,
            ProjectWorkflowErrorType.DELETE_WORKFLOW);

        try {
            ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

            String workflowName = projectWorkflowDTO.getLabel();

            projectWorkflowFacade.deleteWorkflow(projectWorkflowDTO.getId());

            if (log.isDebugEnabled()) {
                log.debug(
                    "deleteWorkflow({}): Deleted workflow {} with name '{}'", workflowId, workflowId, workflowName);
            }

            return "Workflow '" + workflowName + "' (ID: " + workflowId + ") has been successfully deleted.";
        } catch (Exception e) {
            log.error("deleteWorkflow({}): Failed to delete workflow {}", workflowId, workflowId, e);

            throw ToolUtils.toToolExecutionException("delete workflow", e, ProjectWorkflowErrorType.DELETE_WORKFLOW);
        }
    }

    @Tool(
        description = "Update the workflow definition. Pass the version returned by the getWorkflow or updateWorkflow call the new definition is based on; if the workflow changed since then the update is rejected and the workflow must be re-read with getWorkflow. The definition is validated first: if it has errors, nothing is saved and the errors are returned, so fix them and call this again with the same version. Returns the updated workflow id, name, new version and any validation warnings; the saved definition is the one you sent. Fix every warning with another updateWorkflow call before you tell the user the workflow is ready. A property that might not exist in the output of a node whose output is only known after it runs, such as a webhook trigger, a script task or an HTTP client request, means that node has no sample output yet: keep the reference and save one with saveWorkflowNodeSampleOutput if you have that tool, otherwise tell the user a test run will confirm it.")
    public WorkflowSaveInfo updateWorkflow(
        @ToolParam(description = "The ID of the workflow to update") String workflowId,
        @ToolParam(
            description = "The new definition of the workflow. Needs to be in JSON format similar to " +
                DEFAULT_DEFINITION + INPUTS_FORMAT) String definition,
        @ToolParam(
            description = "The version of the workflow, as returned by the getWorkflow call this definition is " +
                "based on") int version,
        ToolContext toolContext) {

        scopedProjectGuard.checkWorkflow(workflowId, ScopedProjectGuard.WORKFLOW_EDIT, toolContext,
            ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        checkAllowedComponents(definition, toolContext, ProjectWorkflowErrorType.UPDATE_WORKFLOW);

        try {
            ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

            if (projectWorkflowDTO.getVersion() != version) {
                throw new ExecutionException(
                    ("Workflow %s was modified after version %d was read (current version %d), so nothing was " +
                        "written. Call getWorkflow to re-read it, re-apply your changes to the current definition " +
                        "and retry updateWorkflow with the current version.")
                            .formatted(workflowId, version, projectWorkflowDTO.getVersion()),
                    ProjectWorkflowErrorType.UPDATE_WORKFLOW);
            }

            List<String> warnings = validateBeforeSave(
                definition, workflowId, ProjectWorkflowErrorType.UPDATE_WORKFLOW, toolContext);

            ProjectWorkflowDTO updatedProjectWorkflowDTO = projectWorkflowFacade.updateWorkflow(
                projectWorkflowDTO.getId(), definition, version);

            if (log.isDebugEnabled()) {
                log.debug(
                    "updateWorkflow({}): Updated workflow {} with name '{}'", workflowId,
                    updatedProjectWorkflowDTO.getId(), updatedProjectWorkflowDTO.getLabel());
            }

            captureUpdatedWorkflow(toolContext, workflowId, updatedProjectWorkflowDTO, definition);

            return new WorkflowSaveInfo(
                updatedProjectWorkflowDTO.getId(), updatedProjectWorkflowDTO.getProjectWorkflowId(),
                updatedProjectWorkflowDTO.getLabel(), updatedProjectWorkflowDTO.getVersion(), warnings);
        } catch (ExecutionException executionException) {
            throw executionException;
        } catch (Exception e) {
            log.error("updateWorkflow({}): Failed to update workflow {}", workflowId, workflowId, e);

            throw ToolUtils.toToolExecutionException("update workflow", e, ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        }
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

        scopedProjectGuard.checkWorkflow(workflowId, ScopedProjectGuard.WORKFLOW_EDIT, toolContext,
            ProjectWorkflowErrorType.SAVE_TEST_CONNECTION);

        try {
            Long environmentId = resolveEnvironmentId(toolContext);

            if (environmentId == null) {
                log.warn(
                    "saveWorkflowTestConnection({}, {}): no environment in the tool context", workflowId,
                    workflowNodeName);

                throw new ExecutionException(
                    ("Could not determine which environment to bind connection %d to for node '%s', so nothing was "
                        + "written. Tell the user the node was NOT connected and have them bind it from the workflow "
                        + "editor of the environment they are working in.")
                            .formatted(connectionId, workflowNodeName),
                    ProjectWorkflowErrorType.SAVE_TEST_CONNECTION);
            }

            if (scopedProjectGuard.fetchScopedProjectId(toolContext) == null) {
                checkConnectionAccessible(connectionId, getWorkflowWorkspaceId(workflowId), environmentId);

                projectWorkflowFacade.saveWorkflowTestConnection(
                    workflowId, workflowNodeName, connectionKey, connectionId, environmentId);
            } else {
                scopedProjectGuard.checkConnection(
                    connectionId, toolContext, ProjectWorkflowErrorType.SAVE_TEST_CONNECTION);

                saveWorkflowTestConnectionSkippingAutomationChecks(
                    workflowId, workflowNodeName, connectionKey, connectionId, environmentId);
            }

            if (log.isDebugEnabled()) {
                log.debug(
                    "saveWorkflowTestConnection({}, {}, {}, {}): Bound connection in environment {}", workflowId,
                    workflowNodeName, connectionKey, connectionId, environmentId);
            }

            return "Connection " + connectionId + " has been bound to node '" + workflowNodeName + "' for testing.";
        } catch (ExecutionException executionException) {
            throw executionException;
        } catch (Exception e) {
            log.error(
                "saveWorkflowTestConnection({}, {}, {}, {}): Failed to bind connection", workflowId, workflowNodeName,
                connectionKey, connectionId, e);

            throw new ExecutionException(
                ("Could not bind connection %d to node '%s' (key '%s'): %s. This node was NOT connected; tell the "
                    + "user and do not report it as done. Verify the node name, that the connection exists in the "
                    + "current environment, and that the connection key matches the node.")
                        .formatted(connectionId, workflowNodeName, connectionKey, ToolErrors.toUserFacingDetail(e)),
                e, ProjectWorkflowErrorType.SAVE_TEST_CONNECTION);
        }
    }

    @Tool(
        description = SAVE_WORKFLOW_NODE_SAMPLE_OUTPUT_DESCRIPTION)
    public String saveWorkflowNodeSampleOutput(
        @ToolParam(description = "The id of the workflow the node belongs to") String workflowId,
        @ToolParam(
            description = "The name of the trigger or task, e.g. 'trigger_1' or 'script_1'. Not a cluster element " +
                "inside an AI Agent") String workflowNodeName,
        @ToolParam(
            description = "The sample output as JSON, e.g. {\"body\": {\"name\": \"Ann\", \"email\": " +
                "\"ann@example.com\"}} for a webhook trigger") String sampleOutput,
        ToolContext toolContext) {

        scopedProjectGuard.checkWorkflow(
            workflowId, ScopedProjectGuard.WORKFLOW_EDIT, toolContext, ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);

        Long environmentId = resolveEnvironmentId(toolContext);

        if (environmentId == null) {
            log.warn(
                "saveWorkflowNodeSampleOutput({}, {}): no environment in the tool context", workflowId,
                workflowNodeName);

            throw new ExecutionException(
                ("Could not determine which environment to save the sample output of node '%s' in, so nothing was " +
                    "written. Tell the user a test run of the node will fill in its output.")
                        .formatted(workflowNodeName),
                ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
        }

        Object parsedSampleOutput = parseSampleOutput(workflowNodeName, sampleOutput);

        SampleOutputSaveResult sampleOutputSaveResult = saveSampleOutput(
            workflowId, workflowNodeName, parsedSampleOutput, environmentId, toolContext);

        if (log.isDebugEnabled()) {
            log.debug(
                "saveWorkflowNodeSampleOutput({}, {}): {} in environment {}", workflowId, workflowNodeName,
                sampleOutputSaveResult.status(), environmentId);
        }

        return switch (sampleOutputSaveResult.status()) {
            case SAVED -> ("Saved a sample output for node '%s'. It is a guess: tell the user so, and that the first " +
                "test run of the node replaces it.").formatted(workflowNodeName) +
                getRemainingValidationIssues(workflowId, environmentId);
            case REPLACED_EXISTING_OUTPUT -> ("Saved a sample output for node '%s' in place of the output it " +
                "already had, which may have come from a test run or an uploaded sample. Tell the user it was " +
                "replaced and that the new sample is a guess the first test run replaces.")
                    .formatted(workflowNodeName)
                +
                getRemainingValidationIssues(workflowId, environmentId);
            case NODE_NOT_FOUND -> throw new ExecutionException(
                ("Workflow %s has no trigger or task named '%s', so nothing was written. Use the name of a trigger " +
                    "or task, not of a cluster element inside an AI Agent.").formatted(workflowId, workflowNodeName),
                ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
            case OUTPUT_NOT_DEFINED -> throw new ExecutionException(
                ("Node '%s' returns no output, so nothing was written. A reference into its output is wrong: " +
                    "remove it or point it at another node.").formatted(workflowNodeName),
                ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
            case SAMPLE_DOES_NOT_MATCH_OUTPUT_SCHEMA -> throw new ExecutionException(
                ("The sample output of node '%s' does not match the output schema in its definition, so nothing " +
                    "was written. Read that schema with getOutputProperty, fix the sample and call this again:")
                        .formatted(workflowNodeName)
                    + toMismatchList(sampleOutputSaveResult.mismatches()),
                ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
            case OUTPUT_FUNCTION_DEFINED -> throw new ExecutionException(
                ("Node '%s' computes its output from its settings and connection, so nothing was written. Do not " +
                    "guess a sample: the editor resolves this output once a connection is bound, so bind one with " +
                    "saveWorkflowTestConnection, or tell the user a test run will confirm it.")
                        .formatted(workflowNodeName),
                ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
            case UNSUPPORTED_NODE -> throw new ExecutionException(
                ("Node '%s' is a flow control task such as a loop or condition, whose output the editor works out " +
                    "itself, so nothing was written.").formatted(workflowNodeName),
                ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
        };
    }

    private void checkAllowedComponents(
        String definition, @Nullable ToolContext toolContext,
        ProjectWorkflowErrorType projectWorkflowErrorType) {

        List<String> disallowedComponentNames = AllowedComponentNamesUtils.getDisallowedComponentNames(
            definition, toolContext, componentDefinitionFacade);

        if (!disallowedComponentNames.isEmpty()) {
            throw new ExecutionException(
                AllowedComponentNamesUtils.getNotAllowedMessage(disallowedComponentNames),
                projectWorkflowErrorType);
        }
    }

    private long getWorkflowWorkspaceId(String workflowId) {
        ProjectDTO projectDTO = projectFacade.getProject(projectWorkflowFacade.getWorkflowProjectId(workflowId));

        return Objects.requireNonNull(projectDTO.workspaceId());
    }

    private void checkConnectionAccessible(long connectionId, long workspaceId, long environmentId) {
        List<ConnectionDTO> connections = workspaceConnectionFacade.getConnections(
            workspaceId, null, null, environmentId, null);

        boolean found = connections.stream()
            .anyMatch(connection -> Objects.equals(connection.id(), connectionId));

        if (!found) {
            throw new IllegalArgumentException(
                "Connection " + connectionId + " not found in the workflow's workspace and current environment");
        }
    }

    private static List<WorkflowInfo> getMatchingWorkflows(
        List<ProjectWorkflowDTO> projectWorkflowDTOs, @Nullable String query) {

        String lowerQuery = query == null ? "" : StringUtils.trim(query.toLowerCase());

        return projectWorkflowDTOs.stream()
            .filter(workflow -> lowerQuery.isEmpty() || containsIgnoringCase(workflow.getLabel(), lowerQuery) ||
                containsIgnoringCase(workflow.getDescription(), lowerQuery))
            .map(workflow -> new WorkflowInfo(
                workflow.getId(), workflow.getProjectWorkflowId(), workflow.getWorkflowUuid(), workflow.getLabel(),
                workflow.getDescription(), workflow.getDefinition(), workflow.getVersion(), workflow.getCreatedDate(),
                workflow.getLastModifiedDate()))
            .toList();
    }

    private static boolean containsIgnoringCase(@Nullable String value, String lowerQuery) {
        return value != null && value.toLowerCase()
            .contains(lowerQuery);
    }

    private static @Nullable Long resolveEnvironmentId(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> context = toolContext.getContext();

        Long environmentId = asLong(context.get(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY));

        if (environmentId == null) {
            environmentId = asLong(context.get(AGENT_TOOL_ENVIRONMENT_ID_KEY));
        }

        return environmentId;
    }

    private static @Nullable Long asLong(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }

        if (value instanceof String string && !string.isBlank()) {
            try {
                return Long.parseLong(string);
            } catch (NumberFormatException numberFormatException) {
                log.warn("Ignoring malformed environment id '{}' in the tool context", string);

                return null;
            }
        }

        return null;
    }

    private void captureUpdatedWorkflow(
        @Nullable ToolContext toolContext, String workflowId, ProjectWorkflowDTO projectWorkflowDTO,
        String definition) {

        try {
            long projectId = projectWorkflowFacade.getWorkflowProjectId(workflowId);
            String workflowName = extractWorkflowName(definition);

            capturePersistedWorkflow(
                toolContext, false, workflowId, projectId, projectWorkflowDTO.getProjectWorkflowId(), workflowName);
            recordWorkflowArtifact(
                toolContext, false, workflowId, projectId, projectWorkflowDTO.getProjectWorkflowId(), workflowName);
        } catch (RuntimeException exception) {
            log.warn("Failed to capture updated workflow (workflowId={})", workflowId, exception);
        }
    }

    private void recordWorkflowArtifact(
        @Nullable ToolContext toolContext, boolean created, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        try {
            toolArtifactRecorder.recordWorkflowArtifact(
                toolContext, created, workflowId, projectId, projectWorkflowId, workflowName);
        } catch (RuntimeException exception) {
            log.warn("Failed to record workflow artifact (workflowId={})", workflowId, exception);
        }
    }

    private static void capturePersistedWorkflow(
        @Nullable ToolContext toolContext, boolean created, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        if (toolContext == null) {
            return;
        }

        Map<String, Object> context = toolContext.getContext();

        if (context == null) {
            return;
        }

        Object holder = context.get(PERSISTED_WORKFLOW_CAPTURE_KEY);

        if (!(holder instanceof List<?>)) {
            return;
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> captures = (List<Map<String, Object>>) holder;

        Map<String, Object> entry = new HashMap<>();

        entry.put("created", created);
        entry.put("workflowId", workflowId);
        entry.put("projectId", projectId);
        entry.put("projectWorkflowId", projectWorkflowId);
        entry.put("name", workflowName);

        captures.add(entry);
    }

    private static String extractWorkflowName(String definition) {
        try {
            String label = JsonUtils.read(definition, "label", String.class);

            return label != null && !label.isBlank() ? label : DEFAULT_WORKFLOW_NAME;
        } catch (RuntimeException exception) {
            log.warn(
                "Could not read the label out of a workflow definition; it is named '{}'",
                DEFAULT_WORKFLOW_NAME, exception);

            return DEFAULT_WORKFLOW_NAME;
        }
    }

    private static Object parseSampleOutput(String workflowNodeName, String sampleOutput) {
        Object parsedSampleOutput;

        try {
            parsedSampleOutput = JsonUtils.read(sampleOutput);
        } catch (RuntimeException exception) {
            throw new ExecutionException(
                "The sample output of node '%s' is not valid JSON, so nothing was written. Send it as JSON, e.g. {\"body\": {\"name\": \"Ann\"}}."
                    .formatted(workflowNodeName),
                exception, ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
        }

        if (isEmptySampleOutput(parsedSampleOutput)) {
            throw new ExecutionException(
                ("The sample output of node '%s' is empty, so nothing was written. Include every field later steps " +
                    "reference.").formatted(workflowNodeName),
                ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
        }

        return parsedSampleOutput;
    }

    private static boolean isEmptySampleOutput(@Nullable Object sampleOutput) {
        return switch (sampleOutput) {
            case null -> true;
            case Map<?, ?> map -> map.isEmpty();
            case List<?> list -> list.isEmpty();
            case String string -> string.isBlank();
            default -> false;
        };
    }

    private static String toMismatchList(List<String> mismatches) {
        StringBuilder sb = new StringBuilder();

        for (String mismatch : mismatches) {
            sb.append("\n- ")
                .append(mismatch);
        }

        return sb.toString();
    }

    private SampleOutputSaveResult saveSampleOutput(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId,
        ToolContext toolContext) {

        try {
            if (scopedProjectGuard.fetchScopedProjectId(toolContext) == null) {
                return projectWorkflowFacade.saveWorkflowNodeSampleOutput(
                    workflowId, workflowNodeName, sampleOutput, environmentId);
            }

            return AutomationAuthorizationContext.callSkippingChecks(
                () -> projectWorkflowFacade.saveWorkflowNodeSampleOutput(
                    workflowId, workflowNodeName, sampleOutput, environmentId));
        } catch (Exception exception) {
            log.error(
                "saveWorkflowNodeSampleOutput({}, {}): Failed to save the sample output", workflowId, workflowNodeName,
                exception);

            throw ToolUtils.toToolExecutionException(
                "save the sample output", exception, ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
        } catch (Error error) {
            throw error;
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }

    private String getRemainingValidationIssues(String workflowId, long environmentId) {
        WorkflowValidatorFacade workflowValidatorFacade = workflowValidatorFacadeProvider.getIfAvailable();

        if (workflowValidatorFacade == null) {
            return "";
        }

        WorkflowValidatorFacade.WorkflowValidationResult workflowValidationResult;

        try {
            workflowValidationResult = workflowValidatorFacade.validateWorkflowById(workflowId, environmentId);
        } catch (RuntimeException runtimeException) {
            log.warn(
                "saveWorkflowNodeSampleOutput({}): The sample output was saved, but validating the workflow failed",
                workflowId, runtimeException);

            return "\nThe sample output was saved, but the workflow could not be validated afterwards. Call " +
                "checkWorkflow to see its remaining issues; do not save the sample again.";
        }

        List<String> issues = new ArrayList<>(workflowValidationResult.errors());

        issues.addAll(workflowValidationResult.warnings());

        if (issues.isEmpty()) {
            return "\nThe workflow has no remaining validation issues.";
        }

        return "\nRemaining validation issues of the workflow:\n- " + String.join("\n- ", issues);
    }

    private void saveWorkflowTestConnectionSkippingAutomationChecks(
        String workflowId, String workflowNodeName, String connectionKey, long connectionId, long environmentId) {

        try {
            AutomationAuthorizationContext.callSkippingChecks(() -> {
                projectWorkflowFacade.saveWorkflowTestConnection(
                    workflowId, workflowNodeName, connectionKey, connectionId, environmentId);

                return null;
            });
        } catch (RuntimeException | Error exception) {
            throw exception;
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }
}
