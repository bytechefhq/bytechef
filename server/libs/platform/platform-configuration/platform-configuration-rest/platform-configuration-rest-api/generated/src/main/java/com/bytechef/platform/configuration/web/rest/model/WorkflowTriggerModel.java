package com.bytechef.platform.configuration.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.platform.configuration.web.rest.model.ComponentConnectionModel;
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
 * Represents a definition of a workflow trigger.
 */

@Schema(name = "WorkflowTrigger", description = "Represents a definition of a workflow trigger.")
@JsonTypeName("WorkflowTrigger")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-29T08:34:17.823082+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class WorkflowTriggerModel {

  private Boolean clusterRoot = false;

  private Map<String, Object> clusterElements = new HashMap<>();

  private List<@Valid ComponentConnectionModel> connections = new ArrayList<>();

  private @Nullable String description;

  private @Nullable Boolean disabled;

  private @Nullable String label;

  private Map<String, Object> metadata = new HashMap<>();

  private String name;

  private Map<String, Object> parameters = new HashMap<>();

  private @Nullable String timeout;

  private String type;

  public WorkflowTriggerModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public WorkflowTriggerModel(String name, String type) {
    this.name = name;
    this.type = type;
  }

  public WorkflowTriggerModel clusterRoot(Boolean clusterRoot) {
    this.clusterRoot = clusterRoot;
    return this;
  }

  /**
   * Get clusterRoot
   * @return clusterRoot
   */
  
  @Schema(name = "clusterRoot", accessMode = Schema.AccessMode.READ_ONLY, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("clusterRoot")
  public Boolean getClusterRoot() {
    return clusterRoot;
  }

  @JsonProperty("clusterRoot")
  public void setClusterRoot(Boolean clusterRoot) {
    this.clusterRoot = clusterRoot;
  }

  public WorkflowTriggerModel clusterElements(Map<String, Object> clusterElements) {
    this.clusterElements = clusterElements;
    return this;
  }

  public WorkflowTriggerModel putClusterElementsItem(String key, Object clusterElementsItem) {
    if (this.clusterElements == null) {
      this.clusterElements = new HashMap<>();
    }
    this.clusterElements.put(key, clusterElementsItem);
    return this;
  }

  /**
   * Get clusterElements
   * @return clusterElements
   */
  
  @Schema(name = "clusterElements", accessMode = Schema.AccessMode.READ_ONLY, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("clusterElements")
  public Map<String, Object> getClusterElements() {
    return clusterElements;
  }

  @JsonProperty("clusterElements")
  public void setClusterElements(Map<String, Object> clusterElements) {
    this.clusterElements = clusterElements;
  }

  public WorkflowTriggerModel connections(List<@Valid ComponentConnectionModel> connections) {
    this.connections = connections;
    return this;
  }

  public WorkflowTriggerModel addConnectionsItem(ComponentConnectionModel connectionsItem) {
    if (this.connections == null) {
      this.connections = new ArrayList<>();
    }
    this.connections.add(connectionsItem);
    return this;
  }

  /**
   * Get connections
   * @return connections
   */
  
  @Schema(name = "connections", accessMode = Schema.AccessMode.READ_ONLY, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("connections")
  public List<@Valid ComponentConnectionModel> getConnections() {
    return connections;
  }

  @JsonProperty("connections")
  public void setConnections(List<@Valid ComponentConnectionModel> connections) {
    this.connections = connections;
  }

  public WorkflowTriggerModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * The description of the task.
   * @return description
   */
  
  @Schema(name = "description", description = "The description of the task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public WorkflowTriggerModel disabled(@Nullable Boolean disabled) {
    this.disabled = disabled;
    return this;
  }

  /**
   * When true, the trigger is not activated and does not start workflow executions.
   * @return disabled
   */
  
  @Schema(name = "disabled", description = "When true, the trigger is not activated and does not start workflow executions.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("disabled")
  public @Nullable Boolean getDisabled() {
    return disabled;
  }

  @JsonProperty("disabled")
  public void setDisabled(@Nullable Boolean disabled) {
    this.disabled = disabled;
  }

  public WorkflowTriggerModel label(@Nullable String label) {
    this.label = label;
    return this;
  }

  /**
   * The human-readable description of the task.
   * @return label
   */
  
  @Schema(name = "label", description = "The human-readable description of the task.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("label")
  public @Nullable String getLabel() {
    return label;
  }

  @JsonProperty("label")
  public void setLabel(@Nullable String label) {
    this.label = label;
  }

  public WorkflowTriggerModel metadata(Map<String, Object> metadata) {
    this.metadata = metadata;
    return this;
  }

  public WorkflowTriggerModel putMetadataItem(String key, Object metadataItem) {
    if (this.metadata == null) {
      this.metadata = new HashMap<>();
    }
    this.metadata.put(key, metadataItem);
    return this;
  }

  /**
   * Key-value map of metadata.
   * @return metadata
   */
  
  @Schema(name = "metadata", description = "Key-value map of metadata.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("metadata")
  public Map<String, Object> getMetadata() {
    return metadata;
  }

  @JsonProperty("metadata")
  public void setMetadata(Map<String, Object> metadata) {
    this.metadata = metadata;
  }

  public WorkflowTriggerModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * The identifier name of the task. Task names are used for assigning the output of one task so it can be later used by subsequent tasks.
   * @return name
   */
  @NotNull 
  @Schema(name = "name", description = "The identifier name of the task. Task names are used for assigning the output of one task so it can be later used by subsequent tasks.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public WorkflowTriggerModel parameters(Map<String, Object> parameters) {
    this.parameters = parameters;
    return this;
  }

  public WorkflowTriggerModel putParametersItem(String key, Object parametersItem) {
    if (this.parameters == null) {
      this.parameters = new HashMap<>();
    }
    this.parameters.put(key, parametersItem);
    return this;
  }

  /**
   * Key-value map of task parameters.
   * @return parameters
   */
  
  @Schema(name = "parameters", description = "Key-value map of task parameters.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("parameters")
  public Map<String, Object> getParameters() {
    return parameters;
  }

  @JsonProperty("parameters")
  public void setParameters(Map<String, Object> parameters) {
    this.parameters = parameters;
  }

  public WorkflowTriggerModel timeout(@Nullable String timeout) {
    this.timeout = timeout;
    return this;
  }

  /**
   * The timeout expression which describes when a trigger should be deemed as timed-out.
   * @return timeout
   */
  
  @Schema(name = "timeout", description = "The timeout expression which describes when a trigger should be deemed as timed-out.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("timeout")
  public @Nullable String getTimeout() {
    return timeout;
  }

  @JsonProperty("timeout")
  public void setTimeout(@Nullable String timeout) {
    this.timeout = timeout;
  }

  public WorkflowTriggerModel type(String type) {
    this.type = type;
    return this;
  }

  /**
   * The type of the trigger.
   * @return type
   */
  @NotNull 
  @Schema(name = "type", description = "The type of the trigger.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("type")
  public String getType() {
    return type;
  }

  @JsonProperty("type")
  public void setType(String type) {
    this.type = type;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    WorkflowTriggerModel workflowTrigger = (WorkflowTriggerModel) o;
    return Objects.equals(this.clusterRoot, workflowTrigger.clusterRoot) &&
        Objects.equals(this.clusterElements, workflowTrigger.clusterElements) &&
        Objects.equals(this.connections, workflowTrigger.connections) &&
        Objects.equals(this.description, workflowTrigger.description) &&
        Objects.equals(this.disabled, workflowTrigger.disabled) &&
        Objects.equals(this.label, workflowTrigger.label) &&
        Objects.equals(this.metadata, workflowTrigger.metadata) &&
        Objects.equals(this.name, workflowTrigger.name) &&
        Objects.equals(this.parameters, workflowTrigger.parameters) &&
        Objects.equals(this.timeout, workflowTrigger.timeout) &&
        Objects.equals(this.type, workflowTrigger.type);
  }

  @Override
  public int hashCode() {
    return Objects.hash(clusterRoot, clusterElements, connections, description, disabled, label, metadata, name, parameters, timeout, type);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class WorkflowTriggerModel {\n");
    sb.append("    clusterRoot: ").append(toIndentedString(clusterRoot)).append("\n");
    sb.append("    clusterElements: ").append(toIndentedString(clusterElements)).append("\n");
    sb.append("    connections: ").append(toIndentedString(connections)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    disabled: ").append(toIndentedString(disabled)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    metadata: ").append(toIndentedString(metadata)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    parameters: ").append(toIndentedString(parameters)).append("\n");
    sb.append("    timeout: ").append(toIndentedString(timeout)).append("\n");
    sb.append("    type: ").append(toIndentedString(type)).append("\n");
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

