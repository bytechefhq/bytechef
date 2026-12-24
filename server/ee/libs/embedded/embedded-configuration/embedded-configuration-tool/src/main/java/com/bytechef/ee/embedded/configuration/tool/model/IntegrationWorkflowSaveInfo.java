/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record IntegrationWorkflowSaveInfo(
    @JsonProperty("workflow_id") @JsonPropertyDescription("The unique identifier of the workflow, used as workflowId by the workflow tools") String workflowId,
    @JsonProperty("integration_workflow_id") @JsonPropertyDescription("The numeric identifier of the integration workflow") Long integrationWorkflowId,
    @JsonProperty("name") @JsonPropertyDescription("The name of the workflow") String name,
    @JsonProperty("version") @JsonPropertyDescription("The version of the saved workflow, to pass to the next updateWorkflow") int version,
    @JsonProperty("warnings") @JsonPropertyDescription("Validation warnings of the saved definition; they did not block the save") List<String> warnings,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("created") @JsonPropertyDescription("The names of the nodes the operations added, nested ones included") @Nullable List<String> created,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("changed") @JsonPropertyDescription("The names of the nodes the operations changed. When neither this nor created nor removed names a node and the version is the same, nothing changed and nothing was saved") @Nullable List<String> changed,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("removed") @JsonPropertyDescription("The names of the nodes that are gone, nested ones included") @Nullable List<String> removed,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("other_warnings") @JsonPropertyDescription("The number of warnings about other nodes that were there before the operations") @Nullable Integer otherWarnings) {

    public IntegrationWorkflowSaveInfo(
        String workflowId, Long integrationWorkflowId, String name, int version, List<String> warnings) {

        this(workflowId, integrationWorkflowId, name, version, warnings, null, null, null, null);
    }
}
