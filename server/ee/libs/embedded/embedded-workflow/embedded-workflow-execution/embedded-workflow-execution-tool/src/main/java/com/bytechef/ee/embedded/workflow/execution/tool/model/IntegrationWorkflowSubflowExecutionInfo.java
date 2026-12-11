/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.model;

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
public record IntegrationWorkflowSubflowExecutionInfo(
    @JsonProperty("id") @JsonPropertyDescription("The subflow job id") @Nullable Long id,
    @JsonProperty("workflowId") @JsonPropertyDescription("The subflow workflow id") @Nullable String workflowId,
    @JsonProperty("status") @JsonPropertyDescription("The subflow job status") @Nullable String status,
    @JsonProperty("error") @JsonPropertyDescription("The subflow job-level error message, if any") @Nullable String error,
    @JsonProperty("taskExecutions") @JsonPropertyDescription("The ordered task executions of the subflow") List<IntegrationWorkflowTaskExecutionInfo> taskExecutions) {
}
