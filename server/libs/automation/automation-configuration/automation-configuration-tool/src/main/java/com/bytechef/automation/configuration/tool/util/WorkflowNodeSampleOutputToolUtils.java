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

package com.bytechef.automation.configuration.tool.util;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class WorkflowNodeSampleOutputToolUtils {

    private static final Logger log = LoggerFactory.getLogger(WorkflowNodeSampleOutputToolUtils.class);

    public static final String DESCRIPTION_PREFIX =
        "Save a sample output for a workflow trigger or task, so the editor knows its fields and example values " +
            "before the first test run. Call it after ";

    public static final String DESCRIPTION_SUFFIX =
        " for each node whose output is only known after it runs, such as a webhook trigger, a script task or an " +
            "HTTP client request, when later steps reference it. For a node whose definition has an output schema " +
            "the sample only adds example values: it must match that schema, which stays as it is. The sample must " +
            "contain every field your references use, with the value types and realistic values the user's " +
            "request implies. It replaces any output the node already has, including one from a test run, so call " +
            "it only for a node with no output yet or whose fields must change. The sample is saved in the " +
            "environment of this call. Returns what was done and the workflow's remaining validation issues.";

    public static final String SAMPLE_OUTPUT_PARAMETER_DESCRIPTION =
        "The sample output as JSON, e.g. {\"body\": {\"name\": \"Ann\", \"email\": \"ann@example.com\"}} for a " +
            "webhook trigger";

    public static final String WORKFLOW_NODE_NAME_PARAMETER_DESCRIPTION =
        "The name of the trigger or task, e.g. 'trigger_1' or 'script_1'. Not a cluster element inside an AI Agent";

    private WorkflowNodeSampleOutputToolUtils() {
    }

    public static Object parseSampleOutput(String workflowNodeName, String sampleOutput, ErrorType errorType) {
        Object parsedSampleOutput;

        try {
            parsedSampleOutput = JsonUtils.read(sampleOutput);
        } catch (RuntimeException exception) {
            throw new ExecutionException(
                ("The sample output of node '%s' is not valid JSON, so nothing was written. Send it as JSON, e.g. " +
                    "{\"body\": {\"name\": \"Ann\"}}.").formatted(workflowNodeName),
                exception, errorType);
        }

        if (isEmptySampleOutput(parsedSampleOutput)) {
            throw new ExecutionException(
                ("The sample output of node '%s' is empty, so nothing was written. Include every field later steps " +
                    "reference.").formatted(workflowNodeName),
                errorType);
        }

        return parsedSampleOutput;
    }

    public static String toResultMessage(
        SampleOutputSaveResult sampleOutputSaveResult, String workflowId, String workflowNodeName,
        @Nullable String checkWorkflowToolName, @Nullable String saveWorkflowTestConnectionToolName,
        @Nullable WorkflowValidatorFacade workflowValidatorFacade, long environmentId, ErrorType errorType) {

        return switch (sampleOutputSaveResult.status()) {
            case SAVED -> ("Saved a sample output for node '%s'. It is a guess: tell the user so, and that the first " +
                "test run of the node replaces it.").formatted(workflowNodeName) +
                getRemainingValidationIssues(
                    workflowValidatorFacade, workflowId, environmentId, checkWorkflowToolName);
            case REPLACED_EXISTING_OUTPUT -> ("Saved a sample output for node '%s' in place of the output it " +
                "already had, which may have come from a test run or an uploaded sample. Tell the user it was " +
                "replaced and that the new sample is a guess the first test run replaces.")
                    .formatted(workflowNodeName)
                +
                getRemainingValidationIssues(
                    workflowValidatorFacade, workflowId, environmentId, checkWorkflowToolName);
            case NODE_NOT_FOUND -> throw new ExecutionException(
                ("Workflow %s has no trigger or task named '%s', so nothing was written. Use the name of a trigger " +
                    "or task, not of a cluster element inside an AI Agent.").formatted(workflowId, workflowNodeName),
                errorType);
            case OUTPUT_NOT_DEFINED -> throw new ExecutionException(
                ("Node '%s' returns no output, so nothing was written. A reference into its output is wrong: " +
                    "remove it or point it at another node.").formatted(workflowNodeName),
                errorType);
            case SAMPLE_DOES_NOT_MATCH_OUTPUT_SCHEMA -> throw new ExecutionException(
                ("The sample output of node '%s' does not match the output schema in its definition, so nothing " +
                    "was written. Read that schema with getOutputProperty, fix the sample and call this again:")
                        .formatted(workflowNodeName)
                    +
                    toMismatchList(sampleOutputSaveResult.mismatches()),
                errorType);
            case OUTPUT_FUNCTION_DEFINED -> throw new ExecutionException(
                ("Node '%s' computes its output from its settings and connection, so nothing was written. Do not " +
                    "guess a sample: the editor resolves this output once a connection is bound%s.")
                        .formatted(
                            workflowNodeName,
                            saveWorkflowTestConnectionToolName == null
                                ? ", so tell the user a test run will confirm it"
                                : ", so bind one with " + saveWorkflowTestConnectionToolName +
                                    ", or tell the user a test run will confirm it"),
                errorType);
            case UNSUPPORTED_NODE -> throw new ExecutionException(
                ("Node '%s' is a flow control task such as a loop or condition, whose output the editor works out " +
                    "itself, so nothing was written.").formatted(workflowNodeName),
                errorType);
        };
    }

    private static String getRemainingValidationIssues(
        @Nullable WorkflowValidatorFacade workflowValidatorFacade, String workflowId, long environmentId,
        @Nullable String checkWorkflowToolName) {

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

            String nextStep = checkWorkflowToolName == null
                ? "" : " Call " + checkWorkflowToolName + " to see its remaining issues.";

            return "\nThe sample output was saved, but the workflow could not be validated afterwards; do not save " +
                "the sample again." + nextStep;
        }

        List<String> issues = new ArrayList<>(workflowValidationResult.errors());

        issues.addAll(workflowValidationResult.warnings());

        if (issues.isEmpty()) {
            return "\nThe workflow has no remaining validation issues.";
        }

        return "\nRemaining validation issues of the workflow:" + toMismatchList(issues);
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

    private static String toMismatchList(List<String> lines) {
        StringBuilder sb = new StringBuilder();

        for (String line : lines) {
            sb.append("\n- ")
                .append(line);
        }

        return sb.toString();
    }
}
