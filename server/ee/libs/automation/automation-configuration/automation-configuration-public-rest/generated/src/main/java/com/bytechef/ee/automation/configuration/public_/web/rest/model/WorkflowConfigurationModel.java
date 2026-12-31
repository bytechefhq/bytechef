package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowConnectionModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * The inputs and connections of a deployed workflow.
 */

@Schema(name = "WorkflowConfiguration", description = "The inputs and connections of a deployed workflow.")
@JsonTypeName("WorkflowConfiguration")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class WorkflowConfigurationModel {

  private String workflowUuid;

  private Map<String, Object> inputs = new HashMap<>();

  private List<@Valid WorkflowConnectionModel> connections = new ArrayList<>();

  public WorkflowConfigurationModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public WorkflowConfigurationModel(String workflowUuid) {
    this.workflowUuid = workflowUuid;
  }

  public WorkflowConfigurationModel workflowUuid(String workflowUuid) {
    this.workflowUuid = workflowUuid;
    return this;
  }

  /**
   * The uuid of a workflow, which stays the same in every project version.
   * @return workflowUuid
   */
  @NotNull 
  @Schema(name = "workflowUuid", description = "The uuid of a workflow, which stays the same in every project version.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflowUuid")
  public String getWorkflowUuid() {
    return workflowUuid;
  }

  @JsonProperty("workflowUuid")
  public void setWorkflowUuid(String workflowUuid) {
    this.workflowUuid = workflowUuid;
  }

  public WorkflowConfigurationModel inputs(Map<String, Object> inputs) {
    this.inputs = inputs;
    return this;
  }

  public WorkflowConfigurationModel putInputsItem(String key, Object inputsItem) {
    if (this.inputs == null) {
      this.inputs = new HashMap<>();
    }
    this.inputs.put(key, inputsItem);
    return this;
  }

  /**
   * The workflow inputs.
   * @return inputs
   */
  
  @Schema(name = "inputs", description = "The workflow inputs.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("inputs")
  public Map<String, Object> getInputs() {
    return inputs;
  }

  @JsonProperty("inputs")
  public void setInputs(Map<String, Object> inputs) {
    this.inputs = inputs;
  }

  public WorkflowConfigurationModel connections(List<@Valid WorkflowConnectionModel> connections) {
    this.connections = connections;
    return this;
  }

  public WorkflowConfigurationModel addConnectionsItem(WorkflowConnectionModel connectionsItem) {
    if (this.connections == null) {
      this.connections = new ArrayList<>();
    }
    this.connections.add(connectionsItem);
    return this;
  }

  /**
   * The connections of the workflow nodes.
   * @return connections
   */
  
  @Schema(name = "connections", description = "The connections of the workflow nodes.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("connections")
  public List<@Valid WorkflowConnectionModel> getConnections() {
    return connections;
  }

  @JsonProperty("connections")
  public void setConnections(List<@Valid WorkflowConnectionModel> connections) {
    this.connections = connections;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    WorkflowConfigurationModel workflowConfiguration = (WorkflowConfigurationModel) o;
    return Objects.equals(this.workflowUuid, workflowConfiguration.workflowUuid) &&
        Objects.equals(this.inputs, workflowConfiguration.inputs) &&
        Objects.equals(this.connections, workflowConfiguration.connections);
  }

  @Override
  public int hashCode() {
    return Objects.hash(workflowUuid, inputs, connections);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class WorkflowConfigurationModel {\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
    sb.append("    inputs: ").append(toIndentedString(inputs)).append("\n");
    sb.append("    connections: ").append(toIndentedString(connections)).append("\n");
    sb.append("}");
    return sb.toString();
  }

  /**
   * Convert the given object to string with each line indented by 4 spaces
   * (except the first line).
   */
  private String toIndentedString(@Nullable Object o) {
    return o == null ? "null" : o.toString().replace("\n", "\n    ");
  }
}

