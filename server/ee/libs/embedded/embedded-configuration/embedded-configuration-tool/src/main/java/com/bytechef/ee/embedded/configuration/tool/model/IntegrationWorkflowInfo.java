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
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record IntegrationWorkflowInfo(
    @JsonProperty("workflow_id") @JsonPropertyDescription("The unique identifier of the workflow, used as workflowId by the workflow tools") String workflowId,
    @JsonProperty("integration_workflow_id") @JsonPropertyDescription("The numeric identifier of the integration workflow, as listed in an integration's integration_workflow_ids") Long integrationWorkflowId,
    @JsonProperty("workflow_uuid") @JsonPropertyDescription("The uuid of the workflow") String workflowUuid,
    @JsonProperty("name") @JsonPropertyDescription("The name of the workflow") String name,
    @JsonProperty("description") @JsonPropertyDescription("The description of the workflow") @Nullable String description,
    @JsonProperty("definition") @JsonPropertyDescription("The definition of the workflow") @Nullable String definition,
    @JsonProperty("version") @JsonPropertyDescription("The version of the workflow, pass it to updateWorkflow") int version,
    @JsonProperty("created_date") @JsonPropertyDescription("When the workflow was created") Instant createdDate,
    @JsonProperty("last_modified_date") @JsonPropertyDescription("When the workflow was last modified") Instant lastModifiedDate,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("outline") @JsonPropertyDescription("One line per node: its name, type, label in quotes and validation errors, nested by slot") @Nullable String outline,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("nodes") @JsonPropertyDescription("The requested nodes, by name") @Nullable Map<String, Object> nodes) {

    public IntegrationWorkflowInfo(
        String workflowId, Long integrationWorkflowId, String workflowUuid, String name, @Nullable String description,
        @Nullable String definition, int version, Instant createdDate, Instant lastModifiedDate) {

        this(
            workflowId, integrationWorkflowId, workflowUuid, name, description, definition, version, createdDate,
            lastModifiedDate, null, null);
    }
}
