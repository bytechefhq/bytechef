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

package com.bytechef.automation.configuration.tool.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Workflow information record for API responses.
 *
 * @author Marko Kriskovic
 */
@SuppressFBWarnings("EI")
public record WorkflowInfo(
    @JsonProperty("id") @JsonPropertyDescription("The unique identifier of the workflow") String id,
    @JsonProperty("project_workflow_id") @JsonPropertyDescription("The unique identifier of the project workflow") Long projectWorkflowId,
    @JsonProperty("workflow_uuid") @JsonPropertyDescription("The uuid of the workflow") String workflowUuid,
    @JsonProperty("name") @JsonPropertyDescription("The name of the workflow") String name,
    @JsonProperty("description") @JsonPropertyDescription("The description of the workflow") String description,
    @JsonProperty("definition") @JsonPropertyDescription("The definition of the workflow") @Nullable String definition,
    @JsonProperty("version") @JsonPropertyDescription("The version of the workflow") int version,
    @JsonProperty("created_date") @JsonPropertyDescription("When the workflow was created") Instant createdDate,
    @JsonProperty("last_modified_date") @JsonPropertyDescription("When the workflow was last modified") Instant lastModifiedDate,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("outline") @JsonPropertyDescription("One line per node: its name, type, label in quotes and validation errors, nested by slot") @Nullable String outline,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("nodes") @JsonPropertyDescription("The requested nodes, by name") @Nullable Map<String, Object> nodes) {

    public WorkflowInfo(
        String id, Long projectWorkflowId, String workflowUuid, String name, String description,
        @Nullable String definition, int version, Instant createdDate, Instant lastModifiedDate) {

        this(
            id, projectWorkflowId, workflowUuid, name, description, definition, version, createdDate,
            lastModifiedDate, null, null);
    }
}
