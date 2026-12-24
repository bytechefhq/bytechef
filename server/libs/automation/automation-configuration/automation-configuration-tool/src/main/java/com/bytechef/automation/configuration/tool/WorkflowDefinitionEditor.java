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

import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.WorkflowEditResult;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade.WorkflowValidationResult;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.JsonNode;

/**
 * Edits and validates a workflow definition for the updateWorkflow tools, without saving it.
 *
 * @author Ivica Cardic
 */
public class WorkflowDefinitionEditor {

    private static final String FIX_DEFINITION = "Fix every one of them and save the complete definition again.";
    private static final String FIX_OPERATIONS =
        "Fix every one of them and send the operations again, together with operations that fix the other nodes. " +
            "If operations cannot fix an error, send the complete definition instead.";

    private final ObjectProvider<WorkflowEditFacade> workflowEditFacadeProvider;
    private final ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider;

    @SuppressFBWarnings("EI")
    public WorkflowDefinitionEditor(
        ObjectProvider<WorkflowEditFacade> workflowEditFacadeProvider,
        ObjectProvider<WorkflowValidatorFacade> workflowValidatorFacadeProvider) {

        this.workflowEditFacadeProvider = workflowEditFacadeProvider;
        this.workflowValidatorFacadeProvider = workflowValidatorFacadeProvider;
    }

    /**
     * Applies the operations to the definition and validates the result. Throws, so that nothing is saved, when the
     * version is stale, an operation fails or the result has errors.
     */
    public EditedDefinition applyOperations(
        String workflowId, String definition, int currentVersion, int version, List<WorkflowOperationInput> operations,
        Consumer<String> definitionChecker, LongSupplier environmentIdSupplier, ErrorType errorType) {

        WorkflowEditFacade workflowEditFacade = workflowEditFacadeProvider.getIfAvailable();

        if (workflowEditFacade == null) {
            throw new ExecutionException(
                "Operations are not available here; send the whole definition", errorType);
        }

        if (currentVersion != version) {
            throw new ExecutionException(
                getStaleVersionMessage(workflowId, version, currentVersion, operations), errorType);
        }

        WorkflowEditResult workflowEditResult;

        try {
            workflowEditResult = workflowEditFacade.applyOperations(
                definition, WorkflowOperationInputs.toOperations(operations));
        } catch (IllegalArgumentException exception) {
            throw new ExecutionException("Nothing was saved: " + exception.getMessage(), exception, errorType);
        }

        String editedDefinition = workflowEditResult.definition();

        definitionChecker.accept(editedDefinition);

        WorkflowValidationResult workflowValidationResult = validateBeforeSave(
            editedDefinition, workflowId, FIX_OPERATIONS, environmentIdSupplier, errorType);

        List<String> created = workflowEditResult.created();
        List<String> editedNames = new ArrayList<>(workflowEditResult.changed());

        editedNames.addAll(created);

        Set<String> otherNodeWarnings = getOtherNodeWarnings(
            workflowValidationResult, getNamesWithTasks(editedDefinition, editedNames));

        if (workflowEditResult.modified() && !otherNodeWarnings.isEmpty()) {
            otherNodeWarnings.retainAll(getWarningsBefore(definition, workflowId, environmentIdSupplier));
        }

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

        return new EditedDefinition(
            editedDefinition, workflowEditResult.modified(), created.isEmpty() ? null : created,
            workflowEditResult.changed(), removed.isEmpty() ? null : removed, warnings, otherWarnings);
    }

    /**
     * Returns the problems of the definition that do not block the save and throws when it has any that do.
     */
    public List<String> validateBeforeSave(
        String definition, @Nullable String workflowId, LongSupplier environmentIdSupplier, ErrorType errorType) {

        return toWarnings(
            validateBeforeSave(definition, workflowId, FIX_DEFINITION, environmentIdSupplier, errorType));
    }

    /**
     * Returns the named nodes of the definition by name.
     */
    public static Map<String, Object> readNodes(String definition, List<String> nodeNames) {
        Map<String, Object> nodes = new LinkedHashMap<>();

        for (Map.Entry<String, JsonNode> entry : WorkflowNodes.find(definition, nodeNames)
            .entrySet()) {

            nodes.put(entry.getKey(), JsonUtils.readMap(String.valueOf(entry.getValue())));
        }

        return nodes;
    }

    private WorkflowValidationResult validateBeforeSave(
        String definition, @Nullable String workflowId, String fixInstruction, LongSupplier environmentIdSupplier,
        ErrorType errorType) {

        WorkflowValidatorFacade workflowValidatorFacade = workflowValidatorFacadeProvider.getIfAvailable();

        if (workflowValidatorFacade == null) {
            return new WorkflowValidationResult(List.of(), List.of());
        }

        WorkflowValidationResult workflowValidationResult = workflowValidatorFacade.validateWorkflow(
            definition, workflowId, environmentIdSupplier.getAsLong());

        List<String> errors = workflowValidationResult.savingErrors();

        if (!errors.isEmpty()) {
            throw new ExecutionException(
                "Nothing was saved: the workflow definition has " + errors.size() + " validation error(s). " +
                    fixInstruction + "\n- " + String.join("\n- ", errors),
                errorType);
        }

        return workflowValidationResult;
    }

    private List<String> getWarningsBefore(
        String definition, String workflowId, LongSupplier environmentIdSupplier) {

        WorkflowValidatorFacade workflowValidatorFacade = workflowValidatorFacadeProvider.getIfAvailable();

        if (workflowValidatorFacade == null) {
            return List.of();
        }

        return toWarnings(
            workflowValidatorFacade.validateWorkflow(definition, workflowId, environmentIdSupplier.getAsLong()));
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

    private static String getStaleVersionMessage(
        String workflowId, int version, int currentVersion, List<WorkflowOperationInput> operations) {

        List<String> nodeNames = WorkflowOperationInputs.getNodesWithArrayIndex(operations);

        String nextStep = nodeNames.isEmpty()
            ? ("Send the same operations again with version %d. If they depend on what changed, read those nodes " +
                "first with getWorkflow and nodeNames.").formatted(currentVersion)
            : ("Read %s again with getWorkflow and nodeNames before you send the operations with version %d: an " +
                "index may now mean another item.").formatted(String.join(", ", nodeNames), currentVersion);

        return "Workflow %s was modified after version %d was read (current version %d), so nothing was written. %s"
            .formatted(workflowId, version, currentVersion, nextStep);
    }

    private static List<String> toWarnings(WorkflowValidationResult workflowValidationResult) {
        List<String> warnings = new ArrayList<>(workflowValidationResult.warnings());

        warnings.addAll(workflowValidationResult.errors());

        return warnings;
    }

    @SuppressFBWarnings("EI")
    public record EditedDefinition(
        String definition, boolean modified, @Nullable List<String> created, List<String> changed,
        @Nullable List<String> removed, List<String> warnings, int otherWarnings) {
    }
}
