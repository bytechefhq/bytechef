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

package com.bytechef.platform.workflow.validator;

import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.workflow.validator.exception.WorkflowValidatorErrorType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Facade for workflow validation operations.
 *
 * @author Marko Kriskovic
 */
public interface WorkflowValidatorFacade {
    /**
     * Validates a complete workflow JSON string.
     *
     * @param workflow the workflow JSON string to validate
     * @return a {@link WorkflowValidationResult} containing lists of errors and warnings
     */
    WorkflowValidationResult validateWorkflow(String workflow);

    /**
     * Validates a workflow identified by its ID.
     *
     * @param workflowId the ID of the workflow to validate
     * @return a {@link WorkflowValidationResult} containing lists of errors and warnings
     */
    WorkflowValidationResult validateWorkflowById(String workflowId);

    WorkflowValidationResult validateWorkflow(String workflow, long environmentId);

    /**
     * Validates a workflow JSON string that may differ from the stored one, consulting the test outputs recorded for
     * the workflow's nodes when a workflow id is given.
     *
     * @param workflow      the workflow JSON string to validate
     * @param workflowId    the id of the stored workflow the JSON belongs to, or null when it is not stored yet
     * @param environmentId the environment the workflow is validated against
     * @return a {@link WorkflowValidationResult} containing lists of errors and warnings
     */
    default WorkflowValidationResult validateWorkflow(
        String workflow, @Nullable String workflowId, long environmentId) {
        return validateWorkflow(workflow, environmentId);
    }

    WorkflowValidationResult validateWorkflowById(String workflowId, long environmentId);

    /**
     * Returns the node names (the trigger plus all tasks, including tasks nested inside condition, loop, branch,
     * parallel, each, fork-join and on-error dispatchers) that occur more than once. Node names are global ids, so a
     * duplicate produces two nodes with the same id and a broken graph. Intended as a lightweight save-time guard that
     * does not resolve component/trigger definitions.
     *
     * <p>
     * Malformed workflow JSON that cannot be parsed also yields an empty list: this guard fails open on purpose because
     * structurally invalid JSON is reported by the separate structure validation, not here.
     *
     * @param workflow the workflow JSON string to inspect
     * @return the duplicated node names, or an empty list when all node names are unique (or the JSON cannot be parsed)
     */
    List<String> getDuplicateNodeNames(String workflow);

    /**
     * Returns the workflow input names that the expression evaluator cannot resolve. An input is referenced from other
     * nodes as <code>${inputName}</code>, and the evaluator only accepts an accessor whose root matches
     * <code>[a-zA-Z_][a-zA-Z0-9_]*</code>. A name outside that set leaves the literal <code>${...}</code> text in place
     * instead of the input's value, so the workflow runs and silently feeds the wrong data downstream.
     *
     * <p>
     * Blank names are left to the required-field validation, and workflow JSON that cannot be parsed yields an empty
     * list: like {@link #getDuplicateNodeNames(String)}, this guard fails open so it only ever rejects genuinely
     * unresolvable input names.
     *
     * @param workflow the workflow JSON string to inspect
     * @return the invalid input names, or an empty list when all input names are resolvable (or the JSON cannot be
     *         parsed)
     */
    List<String> getInvalidInputNames(String workflow);

    List<String> getReservedNodeNames(String workflow);

    /**
     * Returns whether the workflow declares triggers but none of them is enabled.
     *
     * @param workflow the workflow JSON string to inspect
     * @return true when every declared trigger is disabled
     */
    boolean hasNoEnabledTrigger(String workflow);

    /**
     * Save-time guard that rejects a workflow whose input names the expression evaluator cannot resolve. Delegates to
     * {@link #getInvalidInputNames(String)} so the guard and the editor's inline validation agree on what counts as a
     * valid name.
     *
     * @param workflow the workflow JSON string to inspect
     * @throws ConfigurationException if any input name is not resolvable as an expression accessor
     */
    default void validateInputNames(String workflow) {
        List<String> invalidInputNames = getInvalidInputNames(workflow);

        if (!invalidInputNames.isEmpty()) {
            throw new ConfigurationException(
                "Workflow input names must start with a letter or underscore and contain only letters, digits and " +
                    "underscores. Invalid input names: " + String.join(", ", invalidInputNames),
                WorkflowValidatorErrorType.INVALID_INPUT_NAME);
        }
    }

    /**
     * Save-time guard that rejects a workflow whose node names are not unique. Delegates to
     * {@link #getDuplicateNodeNames(String)} so the guard and the editor's inline validation agree on what counts as a
     * duplicate. Consistent with that method, it fails open on workflow JSON that cannot be parsed (left to structure
     * validation), so it only ever rejects genuine duplicate node names.
     *
     * @param workflow the workflow JSON string to inspect
     * @throws ConfigurationException if any node name occurs more than once
     */
    default void validateNoDuplicateNodeNames(String workflow) {
        List<String> duplicateNodeNames = getDuplicateNodeNames(workflow);

        if (!duplicateNodeNames.isEmpty()) {
            throw new ConfigurationException(
                "Workflow node names must be unique. Duplicate node names: " + String.join(", ", duplicateNodeNames),
                WorkflowValidatorErrorType.DUPLICATE_NODE_NAMES);
        }
    }

    /**
     * Rejects a workflow whose triggers are all disabled.
     *
     * @param workflow the workflow JSON string to inspect
     * @throws ConfigurationException if the workflow has triggers and none of them is enabled
     */
    default void validateHasEnabledTrigger(String workflow) {
        if (hasNoEnabledTrigger(workflow)) {
            throw new ConfigurationException(
                "A workflow must have at least one enabled trigger.", WorkflowValidatorErrorType.NO_ENABLED_TRIGGER);
        }
    }

    enum WorkflowIssueKind {
        BROKEN_REFERENCE, DUPLICATE_NODE_NAME, INVALID_CONNECTION, MISSING_CLUSTER_ELEMENT, MISSING_CONNECTION,
        MISSING_REQUIRED, MISSING_RESOURCE, OTHER, TASK_ORDER, TYPE_MISMATCH
    }

    enum WorkflowIssueSeverity {
        ERROR, WARNING
    }

    record NodeValidationIssue(
        String nodeName, @Nullable String propertyPath, WorkflowIssueKind kind, WorkflowIssueSeverity severity,
        String message) {

        /**
         * Whether only the user can resolve the issue: bind a connection, reconnect an invalid one, or create a
         * resource the node refers to.
         */
        public boolean userAction() {
            return kind == WorkflowIssueKind.INVALID_CONNECTION || kind == WorkflowIssueKind.MISSING_CONNECTION ||
                kind == WorkflowIssueKind.MISSING_RESOURCE;
        }
    }

    default void validateNoReservedInputNames(String workflow) {
        List<String> reservedInputNames = getReservedInputNames(workflow);

        if (!reservedInputNames.isEmpty()) {
            throw new ConfigurationException(
                "Workflow input names must not start with the reserved '__' prefix or equal the reserved name '" +
                    JobInputConstants.VARIABLES_INPUT + "'. Reserved input names: " +
                    String.join(", ", reservedInputNames),
                WorkflowValidatorErrorType.RESERVED_INPUT_NAME);
        }
    }

    default void validateNoReservedNodeNames(String workflow) {
        List<String> reservedNodeNames = getReservedNodeNames(workflow);

        if (!reservedNodeNames.isEmpty()) {
            throw new ConfigurationException(
                "Workflow node names must not start with the reserved '__' prefix or equal the reserved name '" +
                    JobInputConstants.VARIABLES_INPUT + "'. Reserved node names: " +
                    String.join(", ", reservedNodeNames),
                WorkflowValidatorErrorType.RESERVED_NODE_NAME);
        }
    }

    private List<String> getReservedInputNames(String workflow) {
        List<String> reservedInputNames = new ArrayList<>();

        try {
            JsonNode workflowJsonNode = readWorkflowTree(workflow);
            JsonNode inputsJsonNode = workflowJsonNode.get("inputs");

            if (inputsJsonNode != null && inputsJsonNode.isArray()) {
                for (JsonNode inputJsonNode : inputsJsonNode) {
                    if (!inputJsonNode.isObject()) {
                        continue;
                    }

                    JsonNode nameJsonNode = inputJsonNode.get("name");

                    if (nameJsonNode != null && nameJsonNode.isString() && isReservedName(nameJsonNode.asString())) {
                        reservedInputNames.add(nameJsonNode.asString());
                    }
                }
            }
        } catch (Exception e) {
            return List.of();
        }

        return reservedInputNames;
    }

    static boolean isReservedName(String name) {
        return name.startsWith("__") || name.equals(JobInputConstants.VARIABLES_INPUT);
    }

    private static JsonNode readWorkflowTree(String workflow) {
        JsonMapper jsonMapper = JsonMapper.builder()
            .build();

        return jsonMapper.readTree(workflow);
    }

    @SuppressFBWarnings("EI")
    record WorkflowValidationResult(
        List<String> errors, List<String> warnings, List<NodeValidationIssue> nodeIssues) {

        public WorkflowValidationResult(List<String> errors, List<String> warnings) {
            this(errors, warnings, List.of());
        }

        public WorkflowValidationResult(
            List<String> errors, List<String> warnings, List<NodeValidationIssue> nodeIssues) {
            this.errors = List.copyOf(errors);
            this.warnings = List.copyOf(warnings);
            this.nodeIssues = List.copyOf(nodeIssues);
        }

        /**
         * The errors that block saving a workflow: every error except those only the user can resolve after the save, a
         * missing or invalid connection, or a missing resource such as a knowledge base the user has yet to create.
         */
        public List<String> savingErrors() {
            List<String> userActionMessages = nodeIssues.stream()
                .filter(NodeValidationIssue::userAction)
                .map(NodeValidationIssue::message)
                .toList();

            return errors.stream()
                .filter(error -> userActionMessages.stream()
                    .noneMatch(error::contains))
                .toList();
        }
    }
}
