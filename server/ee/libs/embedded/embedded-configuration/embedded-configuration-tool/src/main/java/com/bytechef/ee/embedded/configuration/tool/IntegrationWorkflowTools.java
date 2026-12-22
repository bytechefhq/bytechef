/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ai.tool.context.ToolEnvironmentContext;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.WorkflowDefinitionEditor;
import com.bytechef.automation.configuration.tool.WorkflowDefinitionEditor.EditedDefinition;
import com.bytechef.automation.configuration.tool.WorkflowOutlineRenderer;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.automation.configuration.tool.util.WorkflowNodeSampleOutputToolUtils;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.exception.IntegrationWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.model.CreatedIntegrationWorkflowInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowSaveInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationWorkflowSummaryInfo;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class IntegrationWorkflowTools {

    private static final Logger log = LoggerFactory.getLogger(IntegrationWorkflowTools.class);

    private static final String DEFAULT_DEFINITION = """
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

    private static final String RETRY_DEFINITION =
        "Call getWorkflow to re-read it, re-apply your changes to the current definition and retry updateWorkflow " +
            "with the current version.";
    private static final String RETRY_OPERATIONS =
        "Call getWorkflow with view OUTLINE for the current version, read again the nodes your operations depend " +
            "on, and send the operations again with that version.";

    static final String GET_WORKFLOW_DESCRIPTION =
        "Get a workflow: workflow_id, integration_workflow_id, name, description, version (pass it to " +
            "updateWorkflow), dates and, by default, its whole definition. Pass view OUTLINE for a short outline " +
            "instead of the definition, or nodeNames to read only the nodes you need.";

    static final String LIST_WORKFLOWS_DESCRIPTION =
        "List all workflows in an integration. Returns a list of workflows with their basic information including " +
            "workflow_id, integration_workflow_id, name and description. Definitions are not included: call " +
            "getWorkflow with a workflow id to read one.";

    static final String SEARCH_WORKFLOWS_DESCRIPTION =
        "Full-text search across integration workflows. Returns a list of workflows matching the search query in " +
            "name or description. Definitions are not included: call getWorkflow with a workflow id to read one.";

    static final String SAVE_WORKFLOW_NODE_SAMPLE_OUTPUT_DESCRIPTION =
        WorkflowNodeSampleOutputToolUtils.DESCRIPTION_PREFIX + "createIntegrationWorkflow or updateWorkflow" +
            WorkflowNodeSampleOutputToolUtils.DESCRIPTION_SUFFIX;

    private final IntegrationWorkflowFacade integrationWorkflowFacade;
    private final WorkflowDefinitionEditor workflowDefinitionEditor;
    private final WorkflowOutlineRenderer workflowOutlineRenderer;
    private final ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider;

    @SuppressFBWarnings("EI")
    public IntegrationWorkflowTools(
        IntegrationWorkflowFacade integrationWorkflowFacade,
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider,
        ObjectProvider<WorkflowEditFacade> workflowEditFacadeProvider,
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider) {

        this.integrationWorkflowFacade = integrationWorkflowFacade;
        this.workflowDefinitionEditor = new WorkflowDefinitionEditor(
            workflowEditFacadeProvider, workflowValidatorFacadeProvider);
        this.workflowOutlineRenderer = new WorkflowOutlineRenderer(persistedWorkflowCheckerProvider, false);
        this.workflowValidatorFacadeProvider = workflowValidatorFacadeProvider;
    }

    @Tool(description = GET_WORKFLOW_DESCRIPTION)
    public IntegrationWorkflowInfo getWorkflow(
        @ToolParam(description = "The ID of the workflow to retrieve") String workflowId,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.GET_WORKFLOW_VIEW_DESCRIPTION) @Nullable WorkflowView view,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.GET_WORKFLOW_NODE_NAMES_DESCRIPTION) @Nullable List<String> nodeNames) {

        try {
            IntegrationWorkflowDTO integrationWorkflowDTO =
                integrationWorkflowFacade.getIntegrationWorkflow(workflowId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getWorkflow({}): Retrieved workflow {}", workflowId,
                    integrationWorkflowDTO.getIntegrationWorkflowId());
            }

            boolean readsNodes = nodeNames != null && !nodeNames.isEmpty();

            if (!readsNodes && view != WorkflowView.OUTLINE) {
                return toIntegrationWorkflowInfo(integrationWorkflowDTO);
            }

            String definition = integrationWorkflowDTO.getDefinition();

            Map<String, Object> nodes = readsNodes
                ? WorkflowDefinitionEditor.readNodes(definition, nodeNames) : null;

            return new IntegrationWorkflowInfo(
                integrationWorkflowDTO.getId(), integrationWorkflowDTO.getIntegrationWorkflowId(),
                integrationWorkflowDTO.getWorkflowUuid(), integrationWorkflowDTO.getLabel(),
                integrationWorkflowDTO.getDescription(), null, integrationWorkflowDTO.getVersion(),
                integrationWorkflowDTO.getCreatedDate(), integrationWorkflowDTO.getLastModifiedDate(),
                workflowOutlineRenderer.render(workflowId, definition, integrationWorkflowDTO.getVersion()), nodes);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "getWorkflow(" + workflowId + ")", "Failed to get workflow", exception,
                IntegrationWorkflowErrorType.GET_WORKFLOW);
        }
    }

    @Tool(description = LIST_WORKFLOWS_DESCRIPTION)
    public List<IntegrationWorkflowSummaryInfo> listWorkflows(
        @ToolParam(description = "The ID of the integration") long integrationId) {

        try {
            List<IntegrationWorkflowDTO> workflows = integrationWorkflowFacade.getIntegrationWorkflows(integrationId);

            List<IntegrationWorkflowSummaryInfo> workflowInfos = workflows.stream()
                .map(IntegrationWorkflowTools::toIntegrationWorkflowSummaryInfo)
                .toList();

            if (log.isDebugEnabled()) {
                log.debug("listWorkflows({}): Found {} workflows", integrationId, workflowInfos.size());
            }

            return workflowInfos;
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "listWorkflows(" + integrationId + ")", "Failed to list integration workflows", exception,
                IntegrationWorkflowErrorType.LIST_WORKFLOWS);
        }
    }

    @Tool(description = SEARCH_WORKFLOWS_DESCRIPTION)
    public List<IntegrationWorkflowSummaryInfo> searchWorkflows(
        @ToolParam(description = "The search query to match against workflow names and descriptions") String query,
        @ToolParam(required = false, description = "The ID of the integration") Long integrationId) {

        try {
            List<IntegrationWorkflowDTO> allWorkflows = integrationId != null
                ? integrationWorkflowFacade.getIntegrationWorkflows(integrationId)
                : integrationWorkflowFacade.getIntegrationWorkflows();

            String lowerQuery = StringUtils.trim(query.toLowerCase());

            List<IntegrationWorkflowSummaryInfo> matchingWorkflows = allWorkflows.stream()
                .filter(workflow -> {
                    String name = workflow.getLabel();

                    name = name != null ? name.toLowerCase() : "";

                    String description = workflow.getDescription();

                    description = description != null ? description.toLowerCase() : "";

                    return name.contains(lowerQuery) || description.contains(lowerQuery);
                })
                .map(IntegrationWorkflowTools::toIntegrationWorkflowSummaryInfo)
                .toList();

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchWorkflows({}, {}): Found {} workflows matching query '{}'", query, integrationId,
                    matchingWorkflows.size(), query);
            }

            return matchingWorkflows;
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "searchWorkflows(" + query + ", " + integrationId + ")", "Failed to search workflows", exception,
                IntegrationWorkflowErrorType.SEARCH_WORKFLOWS);
        }
    }

    @Tool(
        description = "Create a new workflow in a ByteChef integration. The definition is validated first: if it has errors, nothing is saved and the errors are returned, so fix them and call this again with the complete definition. Returns the created workflow information including workflow_id (the workflowId used by the other workflow tools), integration_workflow_id, integration_id and integration_version.")
    public CreatedIntegrationWorkflowInfo createIntegrationWorkflow(
        @ToolParam(description = "The ID of the integration to add the workflow to") long integrationId,
        @ToolParam(
            description = "The definition for the workflow. Needs to be in JSON format similar to " +
                DEFAULT_DEFINITION) String definition) {

        try {
            List<String> warnings = validateBeforeSave(
                definition, null, IntegrationWorkflowErrorType.CREATE_WORKFLOW);

            long integrationWorkflowId = integrationWorkflowFacade.addWorkflow(integrationId, definition);

            IntegrationWorkflowDTO integrationWorkflowDTO =
                integrationWorkflowFacade.getIntegrationWorkflow(integrationWorkflowId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "createIntegrationWorkflow({}): Created workflow {} for integration {}", integrationId,
                    integrationWorkflowId, integrationId);
            }

            return new CreatedIntegrationWorkflowInfo(
                integrationWorkflowDTO.getId(), integrationWorkflowDTO.getIntegrationWorkflowId(), integrationId,
                integrationWorkflowDTO.getIntegrationVersion(), integrationWorkflowDTO.getWorkflowUuid(),
                integrationWorkflowDTO.getCreatedDate(),
                integrationWorkflowDTO.getLastModifiedDate(), warnings);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "createIntegrationWorkflow(" + integrationId + ")", "Failed to create integration workflow",
                exception, IntegrationWorkflowErrorType.CREATE_WORKFLOW);
        }
    }

    @Tool(description = "Delete a workflow. Returns a confirmation message.")
    public String deleteWorkflow(
        @ToolParam(description = "The ID of the workflow to delete") String workflowId) {

        try {
            IntegrationWorkflowDTO integrationWorkflowDTO =
                integrationWorkflowFacade.getIntegrationWorkflow(workflowId);

            String workflowName = integrationWorkflowDTO.getLabel();

            integrationWorkflowFacade.deleteWorkflow(workflowId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "deleteWorkflow({}): Deleted workflow {} with name '{}'", workflowId, workflowId, workflowName);
            }

            return "Workflow '" + workflowName + "' (ID: " + workflowId + ") has been successfully deleted.";
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "deleteWorkflow(" + workflowId + ")", "Failed to delete workflow", exception,
                IntegrationWorkflowErrorType.DELETE_WORKFLOW);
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
        @Nullable ToolContext toolContext) {

        long environmentId;

        try {
            environmentId = ToolEnvironmentContext.resolveEnvironmentId(null, toolContext);
        } catch (RuntimeException exception) {
            throw new ExecutionException(
                ("Could not determine which environment to save the sample output of node '%s' in, so nothing was " +
                    "written. Tell the user a test run of the node will fill in its output.")
                        .formatted(workflowNodeName),
                exception, IntegrationWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
        }

        Object parsedSampleOutput = WorkflowNodeSampleOutputToolUtils.parseSampleOutput(
            workflowNodeName, sampleOutput, IntegrationWorkflowErrorType.SAVE_SAMPLE_OUTPUT);

        SampleOutputSaveResult sampleOutputSaveResult;

        try {
            sampleOutputSaveResult = integrationWorkflowFacade.saveWorkflowNodeSampleOutput(
                workflowId, workflowNodeName, parsedSampleOutput, environmentId);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "saveWorkflowNodeSampleOutput(" + workflowId + ", " + workflowNodeName + ")",
                "Failed to save the sample output", exception, IntegrationWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
        }

        if (log.isDebugEnabled()) {
            log.debug(
                "saveWorkflowNodeSampleOutput({}, {}): {} in environment {}", workflowId, workflowNodeName,
                sampleOutputSaveResult.status(), environmentId);
        }

        return WorkflowNodeSampleOutputToolUtils.toResultMessage(
            sampleOutputSaveResult, workflowId, workflowNodeName, null, null,
            workflowValidatorFacadeProvider.getIfAvailable(), environmentId,
            IntegrationWorkflowErrorType.SAVE_SAMPLE_OUTPUT);
    }

    @Tool(
        description = "Update the workflow definition. Pass the version returned by the getWorkflow or updateWorkflow call the new definition is based on; if the workflow changed since then the update is rejected and the workflow must be re-read with getWorkflow. The definition is validated first: if it has errors, nothing is saved and the errors are returned, so fix them and call this again with the same version. Returns the updated workflow id, name, new version and any validation warnings; the saved definition is the one you sent."
            +
            ProjectWorkflowTools.UPDATE_WORKFLOW_OPERATIONS_DESCRIPTION)
    public IntegrationWorkflowSaveInfo updateWorkflow(
        @ToolParam(description = "The ID of the workflow to update") String workflowId,
        @ToolParam(
            required = false,
            description = "The new definition of the workflow. Needs to be in JSON format similar to " +
                DEFAULT_DEFINITION) @Nullable String definition,
        @ToolParam(
            description = "The version of the workflow, as returned by the getWorkflow call this change is " +
                "based on") int version,
        @ToolParam(
            required = false,
            description = ProjectWorkflowTools.OPERATIONS_DESCRIPTION) @Nullable List<WorkflowOperationInput> operations) {

        boolean hasDefinition = definition != null && !definition.isBlank();
        boolean hasOperations = operations != null && !operations.isEmpty();

        if (hasDefinition == hasOperations) {
            throw new ExecutionException(
                hasDefinition
                    ? "Pass either definition or operations, not both" : "Pass definition or operations",
                IntegrationWorkflowErrorType.UPDATE_WORKFLOW);
        }

        try {
            return hasOperations
                ? applyOperations(workflowId, version, operations) : replaceDefinition(workflowId, definition, version);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "updateWorkflow(" + workflowId + ", " + version + ")", "Failed to update workflow", exception,
                IntegrationWorkflowErrorType.UPDATE_WORKFLOW);
        }
    }

    private IntegrationWorkflowSaveInfo applyOperations(
        String workflowId, int version, List<WorkflowOperationInput> operations) {

        IntegrationWorkflowDTO integrationWorkflowDTO = integrationWorkflowFacade.getIntegrationWorkflow(workflowId);

        EditedDefinition editedDefinition = workflowDefinitionEditor.applyOperations(
            workflowId, integrationWorkflowDTO.getDefinition(), integrationWorkflowDTO.getVersion(), version,
            operations, definition -> {}, IntegrationWorkflowTools::resolveValidationEnvironmentId,
            IntegrationWorkflowErrorType.UPDATE_WORKFLOW);

        IntegrationWorkflowDTO updatedIntegrationWorkflowDTO = editedDefinition.modified()
            ? saveDefinition(workflowId, editedDefinition.definition(), version, RETRY_OPERATIONS)
            : integrationWorkflowDTO;

        return new IntegrationWorkflowSaveInfo(
            updatedIntegrationWorkflowDTO.getId(), updatedIntegrationWorkflowDTO.getIntegrationWorkflowId(),
            updatedIntegrationWorkflowDTO.getLabel(), updatedIntegrationWorkflowDTO.getVersion(),
            editedDefinition.warnings(), editedDefinition.created(), editedDefinition.changed(),
            editedDefinition.removed(), editedDefinition.otherWarnings());
    }

    private IntegrationWorkflowSaveInfo replaceDefinition(String workflowId, String definition, int version) {
        IntegrationWorkflowDTO integrationWorkflowDTO = integrationWorkflowFacade.getIntegrationWorkflow(workflowId);

        if (integrationWorkflowDTO.getVersion() != version) {
            throw staleWorkflowVersionException(workflowId, version, RETRY_DEFINITION, null);
        }

        List<String> warnings = validateBeforeSave(
            definition, workflowId, IntegrationWorkflowErrorType.UPDATE_WORKFLOW);

        IntegrationWorkflowDTO updatedIntegrationWorkflowDTO = saveDefinition(
            workflowId, definition, version, RETRY_DEFINITION);

        return new IntegrationWorkflowSaveInfo(
            updatedIntegrationWorkflowDTO.getId(), updatedIntegrationWorkflowDTO.getIntegrationWorkflowId(),
            updatedIntegrationWorkflowDTO.getLabel(), updatedIntegrationWorkflowDTO.getVersion(), warnings);
    }

    private IntegrationWorkflowDTO saveDefinition(
        String workflowId, String definition, int version, String retryInstruction) {

        IntegrationWorkflowDTO updatedIntegrationWorkflowDTO;

        try {
            updatedIntegrationWorkflowDTO = integrationWorkflowFacade.updateWorkflow(workflowId, definition, version);
        } catch (OptimisticLockingFailureException exception) {
            throw staleWorkflowVersionException(workflowId, version, retryInstruction, exception);
        }

        if (log.isDebugEnabled()) {
            log.debug(
                "updateWorkflow({}): Updated workflow {} with name '{}'", workflowId, workflowId,
                updatedIntegrationWorkflowDTO.getLabel());
        }

        return updatedIntegrationWorkflowDTO;
    }

    private List<String> validateBeforeSave(
        String definition, @Nullable String workflowId, IntegrationWorkflowErrorType integrationWorkflowErrorType) {

        return workflowDefinitionEditor.validateBeforeSave(
            definition, workflowId, IntegrationWorkflowTools::resolveValidationEnvironmentId,
            integrationWorkflowErrorType);
    }

    private static long resolveValidationEnvironmentId() {
        return ToolEnvironmentContext.resolveEnvironmentId(null, null);
    }

    private static ExecutionException staleWorkflowVersionException(
        String workflowId, int version, String retryInstruction, @Nullable Exception cause) {

        String message = "Workflow %s was modified after version %d was read, so nothing was written. %s".formatted(
            workflowId, version, retryInstruction);

        if (cause == null) {
            return new ExecutionException(message, IntegrationWorkflowErrorType.UPDATE_WORKFLOW);
        }

        return new ExecutionException(message, cause, IntegrationWorkflowErrorType.UPDATE_WORKFLOW);
    }

    private static IntegrationWorkflowInfo toIntegrationWorkflowInfo(IntegrationWorkflowDTO integrationWorkflowDTO) {
        return new IntegrationWorkflowInfo(
            integrationWorkflowDTO.getId(), integrationWorkflowDTO.getIntegrationWorkflowId(),
            integrationWorkflowDTO.getWorkflowUuid(), integrationWorkflowDTO.getLabel(),
            integrationWorkflowDTO.getDescription(), integrationWorkflowDTO.getDefinition(),
            integrationWorkflowDTO.getVersion(), integrationWorkflowDTO.getCreatedDate(),
            integrationWorkflowDTO.getLastModifiedDate());
    }

    private static IntegrationWorkflowSummaryInfo toIntegrationWorkflowSummaryInfo(
        IntegrationWorkflowDTO integrationWorkflowDTO) {

        return new IntegrationWorkflowSummaryInfo(
            integrationWorkflowDTO.getId(), integrationWorkflowDTO.getIntegrationWorkflowId(),
            integrationWorkflowDTO.getWorkflowUuid(), integrationWorkflowDTO.getLabel(),
            integrationWorkflowDTO.getDescription(), integrationWorkflowDTO.getVersion(),
            integrationWorkflowDTO.getCreatedDate(), integrationWorkflowDTO.getLastModifiedDate());
    }
}
