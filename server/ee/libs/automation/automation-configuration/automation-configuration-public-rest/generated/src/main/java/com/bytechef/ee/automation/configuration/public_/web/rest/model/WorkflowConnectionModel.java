package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * The connection of a workflow node.
 */

@Schema(name = "WorkflowConnection", description = "The connection of a workflow node.")
@JsonTypeName("WorkflowConnection")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-13T15:50:20.404326+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class WorkflowConnectionModel {

  private Long connectionId;

  private String workflowNodeName;

  private String workflowConnectionKey;

  public WorkflowConnectionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public WorkflowConnectionModel(Long connectionId, String workflowNodeName, String workflowConnectionKey) {
    this.connectionId = connectionId;
    this.workflowNodeName = workflowNodeName;
    this.workflowConnectionKey = workflowConnectionKey;
  }

  public WorkflowConnectionModel connectionId(Long connectionId) {
    this.connectionId = connectionId;
    return this;
  }

  /**
   * The id of a connection.
   * @return connectionId
   */
  @NotNull 
  @Schema(name = "connectionId", description = "The id of a connection.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("connectionId")
  public Long getConnectionId() {
    return connectionId;
  }

  @JsonProperty("connectionId")
  public void setConnectionId(Long connectionId) {
    this.connectionId = connectionId;
  }

  public WorkflowConnectionModel workflowNodeName(String workflowNodeName) {
    this.workflowNodeName = workflowNodeName;
    return this;
  }

  /**
   * The name of the workflow node.
   * @return workflowNodeName
   */
  @NotNull 
  @Schema(name = "workflowNodeName", description = "The name of the workflow node.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflowNodeName")
  public String getWorkflowNodeName() {
    return workflowNodeName;
  }

  @JsonProperty("workflowNodeName")
  public void setWorkflowNodeName(String workflowNodeName) {
    this.workflowNodeName = workflowNodeName;
  }

  public WorkflowConnectionModel workflowConnectionKey(String workflowConnectionKey) {
    this.workflowConnectionKey = workflowConnectionKey;
    return this;
  }

  /**
   * The key of the connection in the workflow node.
   * @return workflowConnectionKey
   */
  @NotNull 
  @Schema(name = "workflowConnectionKey", description = "The key of the connection in the workflow node.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflowConnectionKey")
  public String getWorkflowConnectionKey() {
    return workflowConnectionKey;
  }

  @JsonProperty("workflowConnectionKey")
  public void setWorkflowConnectionKey(String workflowConnectionKey) {
    this.workflowConnectionKey = workflowConnectionKey;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    WorkflowConnectionModel workflowConnection = (WorkflowConnectionModel) o;
    return Objects.equals(this.connectionId, workflowConnection.connectionId) &&
        Objects.equals(this.workflowNodeName, workflowConnection.workflowNodeName) &&
        Objects.equals(this.workflowConnectionKey, workflowConnection.workflowConnectionKey);
  }

  @Override
  public int hashCode() {
    return Objects.hash(connectionId, workflowNodeName, workflowConnectionKey);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class WorkflowConnectionModel {\n");
    sb.append("    connectionId: ").append(toIndentedString(connectionId)).append("\n");
    sb.append("    workflowNodeName: ").append(toIndentedString(workflowNodeName)).append("\n");
    sb.append("    workflowConnectionKey: ").append(toIndentedString(workflowConnectionKey)).append("\n");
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

