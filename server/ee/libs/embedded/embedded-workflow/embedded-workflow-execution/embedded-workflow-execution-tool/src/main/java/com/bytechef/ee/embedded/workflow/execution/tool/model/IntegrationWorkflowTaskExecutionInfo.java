/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record IntegrationWorkflowTaskExecutionInfo(
    @JsonProperty("name") @JsonPropertyDescription("The task name (workflow task label or type)") @Nullable String name,
    @JsonProperty("type") @JsonPropertyDescription("The component/action type, e.g. httpClient/v1/get") @Nullable String type,
    @JsonProperty("status") @JsonPropertyDescription("The task execution status") @Nullable String status,
    @JsonProperty("startDate") @JsonPropertyDescription("When the task started") @Nullable Instant startDate,
    @JsonProperty("endDate") @JsonPropertyDescription("When the task ended") @Nullable Instant endDate,
    @JsonProperty("executionTime") @JsonPropertyDescription("How long the task ran, in milliseconds") long executionTime,
    @JsonProperty("input") @JsonPropertyDescription("The resolved task input") @Nullable Map<String, ?> input,
    @JsonProperty("output") @JsonPropertyDescription("The task output value") @Nullable Object output,
    @JsonProperty("error") @JsonPropertyDescription("The error message if the task failed") @Nullable String error,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) @JsonProperty("children") @JsonPropertyDescription("The inner task executions of a branch, condition, fork or other flow task") List<IntegrationWorkflowTaskExecutionInfo> children,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) @JsonProperty("iterations") @JsonPropertyDescription("The inner task executions of a loop, one list per iteration, or the main and error branches of an on-error task") List<List<IntegrationWorkflowTaskExecutionInfo>> iterations,
    @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("subflow") @JsonPropertyDescription("The subflow run this task started, if any") @Nullable IntegrationWorkflowSubflowExecutionInfo subflow,
    @JsonInclude(JsonInclude.Include.NON_DEFAULT) @JsonProperty("dataUnavailable") @JsonPropertyDescription("True when the input and output of this task could not be loaded") boolean dataUnavailable) {
}
