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
import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowSaveInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowSummaryInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.automation.configuration.tool.util.WorkflowNodeSampleOutputToolUtils;
import com.bytechef.automation.configuration.tool.util.WorkflowPersistCaptureUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.WorkflowEditResult;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade.WorkflowValidationResult;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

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
        WorkflowNodeSampleOutputToolUtils.DESCRIPTION_PREFIX + "createProjectWorkflow or updateWorkflow" +
            WorkflowNodeSampleOutputToolUtils.DESCRIPTION_SUFFIX;

    private static final String AGENT_TOOL_ENVIRONMENT_ID_KEY = "bytechef.agentTool.environmentId";
    private static final String PERSISTED_WORKFLOW_CAPTURE_KEY = "bytechef.workflowEditor.persistedWorkflows";
    private static final String DEFAULT_WORKFLOW_NAME = "Workflow";

    static final String GET_WORKFLOW_DESCRIPTION =
        "Get a workflow: id, name, description, version, project workflow id, dates and, by default, its whole " +
            "definition. Pass view OUTLINE for a short outline instead of the definition, or nodeNames to read only " +
            "the nodes you need.";
    static final String GET_WORKFLOW_NODE_NAMES_DESCRIPTION =
        "Names of the nodes to return in full, with the outline. Use this to read the nodes you are about to change.";
    static final String GET_WORKFLOW_VIEW_DESCRIPTION =
        "FULL (default) returns the whole definition. OUTLINE returns a short outline instead: one line per node " +
            "with its name, type, label in quotes and validation errors, nested by slot.";

    static final String UPDATE_WORKFLOW_OPERATIONS_DESCRIPTION =
        " To change parameters, or add, replace or remove a task or cluster element, pass operations instead of " +
            "definition. Each sets " +
            "parameters of a node (SET_PARAMETERS with values, keyed by path such as \"text\", \"body.id\" or " +
            "\"items[0].name\"), deletes them (DELETE_PARAMETERS with paths), removes a task or cluster element with " +
            "everything nested in it (REMOVE_NODE), adds or replaces a task (PUT_TASK with task), or adds or " +
            "replaces a cluster element, such as the model or a tool of an AI agent (PUT_CLUSTER_ELEMENT with node, " +
            "clusterElementType and element). A new task goes to the end or to position. A new node gets a name when " +
            "it has none; created returns the names. A replaced node keeps its place and the nested tasks and " +
            "cluster elements you leave out. To move a node, remove it and put it again. Change or remove the references to a removed node in the same call. You do not need "
            +
            "the definition for that, only the node names and the version, which getWorkflow returns with view " +
            "OUTLINE. Pass definition for every other change. If one operation fails, nothing is saved.";
    static final String OPERATIONS_DESCRIPTION =
        "The changes to apply, in order, instead of definition";

    private static final String FIX_DEFINITION = "Fix every one of them and save the complete definition again.";
    private static final String FIX_OPERATIONS =
        "Fix every one of them and send the operations again, together with operations that fix the other nodes. " +
            "If operations cannot fix an error, send the complete definition instead.";

    private final ComponentDefinitionFacade componentDefinitionFacade;
    private final ProjectFacade projectFacade;
    private final ProjectWorkflowFacade projectWorkflowFacade;
    private final ScopedProjectGuard scopedProjectGuard;
    private final ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider;
    private final ToolArtifactRecorder toolArtifactRecorder;
    private final ObjectProvider<WorkflowEditFacade> workflowEditFacadeProvider;
    private final WorkflowOutlineRenderer workflowOutlineRenderer;
    private final ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider;
    private final WorkspaceConnectionFacade workspaceConnectionFacade;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowTools(
        ComponentDefinitionFacade componentDefinitionFacade, ProjectFacade projectFacade,
        ProjectWorkflowFacade projectWorkflowFacade, ScopedProjectGuard scopedProjectGuard,
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider,
        ToolArtifactRecorder toolArtifactRecorder,
        ObjectProvider<WorkflowEditFacade> workflowEditFacadeProvider,
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider,
        WorkspaceConnectionFacade workspaceConnectionFacade, WorkspaceFacade workspaceFacade) {

        this.componentDefinitionFacade = componentDefinitionFacade;
        this.projectFacade = projectFacade;
        this.projectWorkflowFacade = projectWorkflowFacade;
        this.scopedProjectGuard = scopedProjectGuard;
        this.persistedWorkflowCheckerProvider = persistedWorkflowCheckerProvider;
        this.toolArtifactRecorder = toolArtifactRecorder;
        this.workflowEditFacadeProvider = workflowEditFacadeProvider;
        this.workflowOutlineRenderer = new WorkflowOutlineRenderer(persistedWorkflowCheckerProvider);
        this.workflowValidatorFacadeProvider = workflowValidatorFacadeProvider;
        this.workspaceConnectionFacade = workspaceConnectionFacade;
        this.workspaceFacade = workspaceFacade;
    }

    public WorkflowInfo getWorkflow(String workflowId, ToolContext toolContext) {
        return getWorkflow(workflowId, null, null, toolContext);
    }

    @Tool(description = GET_WORKFLOW_DESCRIPTION)
    public WorkflowInfo getWorkflow(
        @ToolParam(description = "The ID of the workflow to retrieve") String workflowId,
        @ToolParam(required = false, description = GET_WORKFLOW_VIEW_DESCRIPTION) @Nullable WorkflowView view,
        @ToolParam(
            required = false, description = GET_WORKFLOW_NODE_NAMES_DESCRIPTION) @Nullable List<String> nodeNames,
        ToolContext toolContext) {

        scopedProjectGuard.checkWorkflow(workflowId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext, GET_WORKFLOW);

        try {
            ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getWorkflow({}): Retrieved workflow {}", workflowId, projectWorkflowDTO.getProjectWorkflowId());
            }

            boolean readsNodes = nodeNames != null && !nodeNames.isEmpty();

            if (!readsNodes && view != WorkflowView.OUTLINE) {
                return new WorkflowInfo(
                    projectWorkflowDTO.getId(), projectWorkflowDTO.getProjectWorkflowId(),
                    projectWorkflowDTO.getWorkflowUuid(), projectWorkflowDTO.getLabel(),
                    projectWorkflowDTO.getDescription(), projectWorkflowDTO.getDefinition(),
                    projectWorkflowDTO.getVersion(), projectWorkflowDTO.getCreatedDate(),
                    projectWorkflowDTO.getLastModifiedDate());
            }

            String definition = projectWorkflowDTO.getDefinition();

            Map<String, Object> nodes = readsNodes ? readNodes(definition, nodeNames) : null;

            return new WorkflowInfo(
                projectWorkflowDTO.getId(), projectWorkflowDTO.getProjectWorkflowId(),
                projectWorkflowDTO.getWorkflowUuid(), projectWorkflowDTO.getLabel(),
                projectWorkflowDTO.getDescription(), null, projectWorkflowDTO.getVersion(),
                projectWorkflowDTO.getCreatedDate(), projectWorkflowDTO.getLastModifiedDate(),
                workflowOutlineRenderer.render(workflowId, definition, projectWorkflowDTO.getVersion()), nodes);
        } catch (Exception e) {
            log.error("getWorkflow({}): Failed to get workflow {}", workflowId, workflowId, e);

            throw ToolUtils.toToolExecutionException("get workflow", e, GET_WORKFLOW);
        }
    }

    private static Map<String, Object> readNodes(String definition, List<String> nodeNames) {
        Map<String, Object> nodes = new LinkedHashMap<>();

        for (Map.Entry<String, JsonNode> entry : WorkflowNodes.find(definition, nodeNames)
            .entrySet()) {

            nodes.put(entry.getKey(), JsonUtils.readMap(String.valueOf(entry.getValue())));
        }

        return nodes;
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
        description = "List all workflows in a project. Returns a list of workflows with their basic information including id, name and description. Pass a query to return only the workflows whose name or description contains it. Definitions are not included: call getWorkflow with a workflow id to read one.")
    public List<WorkflowSummaryInfo> listWorkflows(
        @ToolParam(description = "The ID of the project") long projectId,
        @ToolParam(
            required = false,
            description = "Optional text to match against workflow names and descriptions, case-insensitively. Omit it to list every workflow of the project.") @Nullable String query,
        ToolContext toolContext) {

        scopedProjectGuard.checkProject(projectId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext,
            ProjectWorkflowErrorType.LIST_WORKFLOWS);

        try {
            List<WorkflowSummaryInfo> workflowSummaryInfos = getMatchingWorkflows(
                projectWorkflowFacade.getProjectWorkflows(projectId), query);

            if (log.isDebugEnabled()) {
                log.debug("listWorkflows({}, {}): Found {} workflows", projectId, query, workflowSummaryInfos.size());
            }

            return workflowSummaryInfos;
        } catch (Exception e) {
            log.error("listWorkflows({}, {}): Failed to list project workflows", projectId, query, e);

            throw ToolUtils.toToolExecutionException("list project workflows", e,
                ProjectWorkflowErrorType.LIST_WORKFLOWS);
        }
    }

    @Tool(
        description = "Full-text search across the workflows of a workspace's projects. Returns a list of workflows matching the search query in name or description. An empty list means nothing matched; a project outside the workspace, or an invocation whose workspace cannot be resolved, is reported as an error instead. In an embedded chat confined to one project, only that project is searched, workspaceId is ignored, and any other projectId is an error. Definitions are not included: call getWorkflow with a workflow id to read one.")
    public List<WorkflowSummaryInfo> searchWorkflows(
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

            List<WorkflowSummaryInfo> matchingWorkflow = getMatchingWorkflows(allWorkflows, query);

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

        WorkflowValidationResult workflowValidationResult = validateBeforeSave(
            definition, workflowId, FIX_DEFINITION, projectWorkflowErrorType, toolContext);

        return toWarnings(workflowValidationResult);
    }

    private WorkflowValidationResult validateBeforeSave(
        String definition, @Nullable String workflowId, String fixInstruction,
        ProjectWorkflowErrorType projectWorkflowErrorType, @Nullable ToolContext toolContext) {

        WorkflowValidatorFacade workflowValidatorFacade = workflowValidatorFacadeProvider.getIfAvailable();

        if (workflowValidatorFacade == null) {
            return new WorkflowValidationResult(List.of(), List.of());
        }

        int environmentId = resolveValidationEnvironmentId(toolContext);

        WorkflowValidationResult workflowValidationResult = workflowValidatorFacade.validateWorkflow(
            definition, workflowId, environmentId);

        List<String> errors = workflowValidationResult.savingErrors();

        if (!errors.isEmpty()) {
            throw new ExecutionException(
                "Nothing was saved: the workflow definition has " + errors.size() + " validation error(s). " +
                    fixInstruction + "\n- " + String.join("\n- ", errors),
                projectWorkflowErrorType);
        }

        return workflowValidationResult;
    }

    private static List<String> toWarnings(WorkflowValidationResult workflowValidationResult) {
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
        description = "Update the workflow definition. Pass the version returned by the getWorkflow or updateWorkflow call the new definition is based on; if the workflow changed since then the update is rejected and the error says what to read again. The definition is validated first: if it has errors, nothing is saved and the errors are returned, so fix them and call this again with the same version. Returns the updated workflow id, name, new version and any validation warnings; the saved definition is the one you sent. Fix every warning with another updateWorkflow call before you tell the user the workflow is ready. A property that might not exist in the output of a node whose output is only known after it runs, such as a webhook trigger, a script task or an HTTP client request, means that node has no sample output yet: keep the reference and save one with saveWorkflowNodeSampleOutput if you have that tool, otherwise tell the user a test run will confirm it."
            +
            UPDATE_WORKFLOW_OPERATIONS_DESCRIPTION)
    public WorkflowSaveInfo updateWorkflow(
        @ToolParam(description = "The ID of the workflow to update") String workflowId,
        @ToolParam(
            required = false,
            description = "The new definition of the workflow. Needs to be in JSON format similar to " +
                DEFAULT_DEFINITION + INPUTS_FORMAT) @Nullable String definition,
        @ToolParam(
            description = "The version of the workflow, as returned by the getWorkflow call this change is " +
                "based on") int version,
        @ToolParam(
            required = false,
            description = OPERATIONS_DESCRIPTION) @Nullable List<WorkflowOperationInput> operations,
        ToolContext toolContext) {

        scopedProjectGuard.checkWorkflow(workflowId, ScopedProjectGuard.WORKFLOW_EDIT, toolContext,
            ProjectWorkflowErrorType.UPDATE_WORKFLOW);

        boolean hasDefinition = definition != null && !definition.isBlank();
        boolean hasOperations = operations != null && !operations.isEmpty();

        if (hasDefinition == hasOperations) {
            throw new ExecutionException(
                hasDefinition
                    ? "Pass either definition or operations, not both" : "Pass definition or operations",
                ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        }

        if (hasDefinition) {
            checkAllowedComponents(definition, toolContext, ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        }

        try {
            return hasOperations
                ? applyOperations(workflowId, version, operations, toolContext)
                : replaceDefinition(workflowId, definition, version, toolContext);
        } catch (ExecutionException executionException) {
            throw executionException;
        } catch (Exception e) {
            log.error("updateWorkflow({}): Failed to update workflow {}", workflowId, workflowId, e);

            throw ToolUtils.toToolExecutionException("update workflow", e, ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        }
    }

    private WorkflowSaveInfo replaceDefinition(
        String workflowId, String definition, int version, ToolContext toolContext) {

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

        ProjectWorkflowDTO updatedProjectWorkflowDTO = saveDefinition(
            workflowId, projectWorkflowDTO, definition, version, toolContext);

        return new WorkflowSaveInfo(
            updatedProjectWorkflowDTO.getId(), updatedProjectWorkflowDTO.getProjectWorkflowId(),
            updatedProjectWorkflowDTO.getLabel(), updatedProjectWorkflowDTO.getVersion(), warnings);
    }

    private WorkflowSaveInfo applyOperations(
        String workflowId, int version, List<WorkflowOperationInput> operations, ToolContext toolContext) {

        WorkflowEditFacade workflowEditFacade = workflowEditFacadeProvider.getIfAvailable();

        if (workflowEditFacade == null) {
            throw new ExecutionException(
                "Operations are not available here; send the whole definition",
                ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        }

        ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

        if (projectWorkflowDTO.getVersion() != version) {
            throw new ExecutionException(
                getStaleVersionMessage(workflowId, version, projectWorkflowDTO.getVersion(), operations),
                ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        }

        WorkflowEditResult workflowEditResult;

        try {
            workflowEditResult = workflowEditFacade.applyOperations(
                projectWorkflowDTO.getDefinition(), WorkflowOperationInputs.toOperations(operations));
        } catch (IllegalArgumentException exception) {
            throw new ExecutionException(
                "Nothing was saved: " + exception.getMessage(), exception, ProjectWorkflowErrorType.UPDATE_WORKFLOW);
        }

        String definition = workflowEditResult.definition();

        checkAllowedComponents(definition, toolContext, ProjectWorkflowErrorType.UPDATE_WORKFLOW);

        WorkflowValidationResult workflowValidationResult = validateBeforeSave(
            definition, workflowId, FIX_OPERATIONS, ProjectWorkflowErrorType.UPDATE_WORKFLOW, toolContext);

        List<String> created = workflowEditResult.created();
        List<String> editedNames = new ArrayList<>(workflowEditResult.changed());

        editedNames.addAll(created);

        Set<String> otherNodeWarnings = getOtherNodeWarnings(
            workflowValidationResult, getNamesWithTasks(definition, editedNames));

        if (workflowEditResult.modified() && !otherNodeWarnings.isEmpty()) {
            otherNodeWarnings.retainAll(
                getWarningsBefore(projectWorkflowDTO.getDefinition(), workflowId, toolContext));
        }

        ProjectWorkflowDTO updatedProjectWorkflowDTO = workflowEditResult.modified()
            ? saveDefinition(workflowId, projectWorkflowDTO, definition, version, toolContext) : projectWorkflowDTO;

        List<String> removed = workflowEditResult.removed();
        List<String> warnings = new ArrayList<>(workflowEditResult.warnings());
        int otherWarnings = 0;

        for (String warning : toWarnings(workflowValidationResult)) {
            if (otherNodeWarnings.contains(warning)) {
                otherWarnings++;
            } else {
                warnings.add(warning);
            }
        }

        return new WorkflowSaveInfo(
            updatedProjectWorkflowDTO.getId(), updatedProjectWorkflowDTO.getProjectWorkflowId(),
            updatedProjectWorkflowDTO.getLabel(), updatedProjectWorkflowDTO.getVersion(), warnings,
            created.isEmpty() ? null : created, workflowEditResult.changed(), removed.isEmpty() ? null : removed,
            otherWarnings);
    }

    private static String getStaleVersionMessage(
        String workflowId, int version, int currentVersion, List<WorkflowOperationInput> operations) {

        List<String> nodeNames = WorkflowOperationInputs.getNodesWithArrayIndex(operations);

        String nextStep = nodeNames.isEmpty()
            ? ("Send the same operations again with version %d. If they depend on what changed, read those nodes " +
                "first with getWorkflow and nodeNames.").formatted(currentVersion)
            : ("Read %s again with getWorkflow and nodeNames before you send the operations with version %d: an " +
                "index may now mean another item.").formatted(
                    String.join(", ", nodeNames), currentVersion);

        return "Workflow %s was modified after version %d was read (current version %d), so nothing was written. %s"
            .formatted(workflowId, version, currentVersion, nextStep);
    }

    private List<String> getWarningsBefore(String definition, String workflowId, ToolContext toolContext) {
        WorkflowValidatorFacade workflowValidatorFacade = workflowValidatorFacadeProvider.getIfAvailable();

        if (workflowValidatorFacade == null) {
            return List.of();
        }

        return toWarnings(
            workflowValidatorFacade.validateWorkflow(
                definition, workflowId, resolveValidationEnvironmentId(toolContext)));
    }

    private static Set<String> getNamesWithTasks(String definition, List<String> nodeNames) {
        JsonNode definitionJsonNode = JsonUtils.readTree(definition);

        return nodeNames.stream()
            .map(nodeName -> WorkflowNodes.locate(definitionJsonNode, nodeName))
            .flatMap(workflowNode -> Stream.of(workflowNode.name(), workflowNode.taskName()))
            .collect(Collectors.toSet());
    }

    private static Set<String> getOtherNodeWarnings(
        WorkflowValidationResult workflowValidationResult, Set<String> changedNames) {

        return workflowValidationResult.nodeIssues()
            .stream()
            .filter(nodeValidationIssue -> !changedNames.contains(nodeValidationIssue.nodeName()))
            .map(nodeValidationIssue -> "[" + nodeValidationIssue.nodeName() + "] " + nodeValidationIssue.message())
            .collect(Collectors.toCollection(HashSet::new));
    }

    private ProjectWorkflowDTO saveDefinition(
        String workflowId, ProjectWorkflowDTO projectWorkflowDTO, String definition, int version,
        ToolContext toolContext) {

        ProjectWorkflowDTO updatedProjectWorkflowDTO = projectWorkflowFacade.updateWorkflow(
            projectWorkflowDTO.getId(), definition, version);

        if (log.isDebugEnabled()) {
            log.debug(
                "updateWorkflow({}): Updated workflow {} with name '{}'", workflowId,
                updatedProjectWorkflowDTO.getId(), updatedProjectWorkflowDTO.getLabel());
        }

        captureUpdatedWorkflow(toolContext, workflowId, updatedProjectWorkflowDTO, definition);

        return updatedProjectWorkflowDTO;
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
            description = WorkflowNodeSampleOutputToolUtils.WORKFLOW_NODE_NAME_PARAMETER_DESCRIPTION) String workflowNodeName,
        @ToolParam(
            description = WorkflowNodeSampleOutputToolUtils.SAMPLE_OUTPUT_PARAMETER_DESCRIPTION) String sampleOutput,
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

        Object parsedSampleOutput = WorkflowNodeSampleOutputToolUtils.parseSampleOutput(
            workflowNodeName, sampleOutput, ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);

        SampleOutputSaveResult sampleOutputSaveResult = saveSampleOutput(
            workflowId, workflowNodeName, parsedSampleOutput, environmentId, toolContext);

        if (log.isDebugEnabled()) {
            log.debug(
                "saveWorkflowNodeSampleOutput({}, {}): {} in environment {}", workflowId, workflowNodeName,
                sampleOutputSaveResult.status(), environmentId);
        }

        return WorkflowNodeSampleOutputToolUtils.toResultMessage(
            sampleOutputSaveResult, workflowId, workflowNodeName, "checkWorkflow", "saveWorkflowTestConnection",
            workflowValidatorFacadeProvider.getIfAvailable(), environmentId,
            ProjectWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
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

    private static List<WorkflowSummaryInfo> getMatchingWorkflows(
        List<ProjectWorkflowDTO> projectWorkflowDTOs, @Nullable String query) {

        String lowerQuery = query == null ? "" : StringUtils.trim(query.toLowerCase());

        return projectWorkflowDTOs.stream()
            .filter(workflow -> lowerQuery.isEmpty() || containsIgnoringCase(workflow.getLabel(), lowerQuery) ||
                containsIgnoringCase(workflow.getDescription(), lowerQuery))
            .map(workflow -> new WorkflowSummaryInfo(
                workflow.getId(), workflow.getProjectWorkflowId(), workflow.getWorkflowUuid(), workflow.getLabel(),
                workflow.getDescription(), workflow.getVersion(), workflow.getCreatedDate(),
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
