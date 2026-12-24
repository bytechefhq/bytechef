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
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record WorkflowSaveInfo(
    @JsonProperty("id") @JsonPropertyDescription("The unique identifier of the workflow") String id,
    @JsonProperty("project_workflow_id") @JsonPropertyDescription("The unique identifier of the project workflow") Long projectWorkflowId,
    @JsonProperty("name") @JsonPropertyDescription("The name of the workflow") String name,
    @JsonProperty("version") @JsonPropertyDescription("The version of the saved workflow, to pass to the next updateWorkflow") int version,
    @JsonProperty("warnings") @JsonPropertyDescription(WARNINGS_DESCRIPTION) List<String> warnings,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("created") @JsonPropertyDescription("The names of the nodes the operations added, nested ones included") @Nullable List<String> created,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("changed") @JsonPropertyDescription("The names of the nodes the operations changed. When neither this nor created nor removed names a node and the version is the same, nothing changed and nothing was saved") @Nullable List<String> changed,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("removed") @JsonPropertyDescription("The names of the nodes that are gone, nested ones included") @Nullable List<String> removed,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("other_warnings") @JsonPropertyDescription("The number of warnings about other nodes that were there before the operations") @Nullable Integer otherWarnings) {

    public static final String WARNINGS_DESCRIPTION =
        "Problems in the saved definition that did not block the save. Fix every one with updateWorkflow before " +
            "you tell the user the workflow is ready; a property that might not exist in a trigger's or task's " +
            "output usually means a wrong reference, so check that output with getTaskOutputProperty first. Keep a " +
            "reference into a node whose output is only known after it runs, such as a webhook trigger or a script " +
            "task: save a sample output with saveWorkflowNodeSampleOutput if you have that tool, otherwise tell the " +
            "user a test run will confirm it.";

    public WorkflowSaveInfo(String id, Long projectWorkflowId, String name, int version, List<String> warnings) {
        this(id, projectWorkflowId, name, version, warnings, null, null, null, null);
    }
}
