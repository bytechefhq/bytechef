package com.bytechef.automation.configuration.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.automation.configuration.web.rest.model.ProjectDeploymentWorkflowConnectionModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Contains configuration and connections required for the execution of a particular project workflow.
 */

@Schema(name = "ProjectDeploymentWorkflow", description = "Contains configuration and connections required for the execution of a particular project workflow.")
@JsonTypeName("ProjectDeploymentWorkflow")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:36:32.674261+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectDeploymentWorkflowModel {

  private @Nullable String createdBy;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime createdDate;

  private Map<String, Object> inputs = new HashMap<>();

  private List<@Valid ProjectDeploymentWorkflowConnectionModel> connections = new ArrayList<>();

  private @Nullable Boolean enabled;

  private @Nullable Long id;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastExecutionDate;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastExecutionStartDate;

  /**
   * The last execution status of a project deployment.
   */
  public enum LastExecutionStatusEnum {
    CREATED("CREATED"),
    
    STARTED("STARTED"),
    
    COMPLETED("COMPLETED"),
    
    FAILED("FAILED"),
    
    STOPPED("STOPPED"),
    
    CANCELLED("CANCELLED"),
    
    PAYMENT_REQUIRED("PAYMENT_REQUIRED"),
    
    WAITING("WAITING");

    private final String value;

    LastExecutionStatusEnum(String value) {
      this.value = value;
    }

    @JsonValue
    public String getValue() {
      return value;
    }

    @Override
    public String toString() {
      return String.valueOf(value);
    }

    @JsonCreator
    public static LastExecutionStatusEnum fromValue(String value) {
      for (LastExecutionStatusEnum b : LastExecutionStatusEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private @Nullable LastExecutionStatusEnum lastExecutionStatus;

  private @Nullable String lastModifiedBy;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastModifiedDate;

  private @Nullable Long projectDeploymentId;

  private @Nullable String staticWebhookUrl;

  private @Nullable String workflowId;

  private @Nullable String workflowUuid;

  private @Nullable Integer version;

  public ProjectDeploymentWorkflowModel createdBy(@Nullable String createdBy) {
    this.createdBy = createdBy;
    return this;
  }

  /**
   * The created by.
   * @return createdBy
   */
  
  @Schema(name = "createdBy", accessMode = Schema.AccessMode.READ_ONLY, description = "The created by.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("createdBy")
  public @Nullable String getCreatedBy() {
    return createdBy;
  }

  @JsonProperty("createdBy")
  public void setCreatedBy(@Nullable String createdBy) {
    this.createdBy = createdBy;
  }

  public ProjectDeploymentWorkflowModel createdDate(@Nullable OffsetDateTime createdDate) {
    this.createdDate = createdDate;
    return this;
  }

  /**
   * The created date.
   * @return createdDate
   */
  @Valid 
  @Schema(name = "createdDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The created date.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("createdDate")
  public @Nullable OffsetDateTime getCreatedDate() {
    return createdDate;
  }

  @JsonProperty("createdDate")
  public void setCreatedDate(@Nullable OffsetDateTime createdDate) {
    this.createdDate = createdDate;
  }

  public ProjectDeploymentWorkflowModel inputs(Map<String, Object> inputs) {
    this.inputs = inputs;
    return this;
  }

  public ProjectDeploymentWorkflowModel putInputsItem(String key, Object inputsItem) {
    if (this.inputs == null) {
      this.inputs = new HashMap<>();
    }
    this.inputs.put(key, inputsItem);
    return this;
  }

  /**
   * The input parameters of an project deployment used as workflow input values.
   * @return inputs
   */
  
  @Schema(name = "inputs", description = "The input parameters of an project deployment used as workflow input values.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("inputs")
  public Map<String, Object> getInputs() {
    return inputs;
  }

  @JsonProperty("inputs")
  public void setInputs(Map<String, Object> inputs) {
    this.inputs = inputs;
  }

  public ProjectDeploymentWorkflowModel connections(List<@Valid ProjectDeploymentWorkflowConnectionModel> connections) {
    this.connections = connections;
    return this;
  }

  public ProjectDeploymentWorkflowModel addConnectionsItem(ProjectDeploymentWorkflowConnectionModel connectionsItem) {
    if (this.connections == null) {
      this.connections = new ArrayList<>();
    }
    this.connections.add(connectionsItem);
    return this;
  }

  /**
   * The connections used by a project deployment.
   * @return connections
   */
  
  @Schema(name = "connections", description = "The connections used by a project deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("connections")
  public List<@Valid ProjectDeploymentWorkflowConnectionModel> getConnections() {
    return connections;
  }

  @JsonProperty("connections")
  public void setConnections(List<@Valid ProjectDeploymentWorkflowConnectionModel> connections) {
    this.connections = connections;
  }

  public ProjectDeploymentWorkflowModel enabled(@Nullable Boolean enabled) {
    this.enabled = enabled;
    return this;
  }

  /**
   * If a workflow is enabled or not in the project deployment workflow.
   * @return enabled
   */
  
  @Schema(name = "enabled", description = "If a workflow is enabled or not in the project deployment workflow.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("enabled")
  public @Nullable Boolean getEnabled() {
    return enabled;
  }

  @JsonProperty("enabled")
  public void setEnabled(@Nullable Boolean enabled) {
    this.enabled = enabled;
  }

  public ProjectDeploymentWorkflowModel id(@Nullable Long id) {
    this.id = id;
    return this;
  }

  /**
   * The id of a project deployment workflow.
   * @return id
   */
  
  @Schema(name = "id", accessMode = Schema.AccessMode.READ_ONLY, description = "The id of a project deployment workflow.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("id")
  public @Nullable Long getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(@Nullable Long id) {
    this.id = id;
  }

  public ProjectDeploymentWorkflowModel lastExecutionDate(@Nullable OffsetDateTime lastExecutionDate) {
    this.lastExecutionDate = lastExecutionDate;
    return this;
  }

  /**
   * The last execution date of a project deployment.
   * @return lastExecutionDate
   */
  @Valid 
  @Schema(name = "lastExecutionDate", description = "The last execution date of a project deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastExecutionDate")
  public @Nullable OffsetDateTime getLastExecutionDate() {
    return lastExecutionDate;
  }

  @JsonProperty("lastExecutionDate")
  public void setLastExecutionDate(@Nullable OffsetDateTime lastExecutionDate) {
    this.lastExecutionDate = lastExecutionDate;
  }

  public ProjectDeploymentWorkflowModel lastExecutionStartDate(@Nullable OffsetDateTime lastExecutionStartDate) {
    this.lastExecutionStartDate = lastExecutionStartDate;
    return this;
  }

  /**
   * The start date of the last execution of a project deployment.
   * @return lastExecutionStartDate
   */
  @Valid 
  @Schema(name = "lastExecutionStartDate", description = "The start date of the last execution of a project deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastExecutionStartDate")
  public @Nullable OffsetDateTime getLastExecutionStartDate() {
    return lastExecutionStartDate;
  }

  @JsonProperty("lastExecutionStartDate")
  public void setLastExecutionStartDate(@Nullable OffsetDateTime lastExecutionStartDate) {
    this.lastExecutionStartDate = lastExecutionStartDate;
  }

  public ProjectDeploymentWorkflowModel lastExecutionStatus(@Nullable LastExecutionStatusEnum lastExecutionStatus) {
    this.lastExecutionStatus = lastExecutionStatus;
    return this;
  }

  /**
   * The last execution status of a project deployment.
   * @return lastExecutionStatus
   */
  
  @Schema(name = "lastExecutionStatus", description = "The last execution status of a project deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastExecutionStatus")
  public @Nullable LastExecutionStatusEnum getLastExecutionStatus() {
    return lastExecutionStatus;
  }

  @JsonProperty("lastExecutionStatus")
  public void setLastExecutionStatus(@Nullable LastExecutionStatusEnum lastExecutionStatus) {
    this.lastExecutionStatus = lastExecutionStatus;
  }

  public ProjectDeploymentWorkflowModel lastModifiedBy(@Nullable String lastModifiedBy) {
    this.lastModifiedBy = lastModifiedBy;
    return this;
  }

  /**
   * The last modified by.
   * @return lastModifiedBy
   */
  
  @Schema(name = "lastModifiedBy", accessMode = Schema.AccessMode.READ_ONLY, description = "The last modified by.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastModifiedBy")
  public @Nullable String getLastModifiedBy() {
    return lastModifiedBy;
  }

  @JsonProperty("lastModifiedBy")
  public void setLastModifiedBy(@Nullable String lastModifiedBy) {
    this.lastModifiedBy = lastModifiedBy;
  }

  public ProjectDeploymentWorkflowModel lastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
    return this;
  }

  /**
   * The last modified date.
   * @return lastModifiedDate
   */
  @Valid 
  @Schema(name = "lastModifiedDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The last modified date.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastModifiedDate")
  public @Nullable OffsetDateTime getLastModifiedDate() {
    return lastModifiedDate;
  }

  @JsonProperty("lastModifiedDate")
  public void setLastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
  }

  public ProjectDeploymentWorkflowModel projectDeploymentId(@Nullable Long projectDeploymentId) {
    this.projectDeploymentId = projectDeploymentId;
    return this;
  }

  /**
   * The id of a project deployment.
   * @return projectDeploymentId
   */
  
  @Schema(name = "projectDeploymentId", description = "The id of a project deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectDeploymentId")
  public @Nullable Long getProjectDeploymentId() {
    return projectDeploymentId;
  }

  @JsonProperty("projectDeploymentId")
  public void setProjectDeploymentId(@Nullable Long projectDeploymentId) {
    this.projectDeploymentId = projectDeploymentId;
  }

  public ProjectDeploymentWorkflowModel staticWebhookUrl(@Nullable String staticWebhookUrl) {
    this.staticWebhookUrl = staticWebhookUrl;
    return this;
  }

  /**
   * The url of a static url used to trigger a workflow.
   * @return staticWebhookUrl
   */
  
  @Schema(name = "staticWebhookUrl", description = "The url of a static url used to trigger a workflow.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("staticWebhookUrl")
  public @Nullable String getStaticWebhookUrl() {
    return staticWebhookUrl;
  }

  @JsonProperty("staticWebhookUrl")
  public void setStaticWebhookUrl(@Nullable String staticWebhookUrl) {
    this.staticWebhookUrl = staticWebhookUrl;
  }

  public ProjectDeploymentWorkflowModel workflowId(@Nullable String workflowId) {
    this.workflowId = workflowId;
    return this;
  }

  /**
   * The id of a workflow.
   * @return workflowId
   */
  
  @Schema(name = "workflowId", description = "The id of a workflow.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowId")
  public @Nullable String getWorkflowId() {
    return workflowId;
  }

  @JsonProperty("workflowId")
  public void setWorkflowId(@Nullable String workflowId) {
    this.workflowId = workflowId;
  }

  public ProjectDeploymentWorkflowModel workflowUuid(@Nullable String workflowUuid) {
    this.workflowUuid = workflowUuid;
    return this;
  }

  /**
   * The workflow uuid
   * @return workflowUuid
   */
  
  @Schema(name = "workflowUuid", accessMode = Schema.AccessMode.READ_ONLY, description = "The workflow uuid", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowUuid")
  public @Nullable String getWorkflowUuid() {
    return workflowUuid;
  }

  @JsonProperty("workflowUuid")
  public void setWorkflowUuid(@Nullable String workflowUuid) {
    this.workflowUuid = workflowUuid;
  }

  public ProjectDeploymentWorkflowModel version(@Nullable Integer version) {
    this.version = version;
    return this;
  }

  /**
   * Get version
   * @return version
   */
  
  @Schema(name = "__version", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("__version")
  public @Nullable Integer getVersion() {
    return version;
  }

  @JsonProperty("__version")
  public void setVersion(@Nullable Integer version) {
    this.version = version;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ProjectDeploymentWorkflowModel projectDeploymentWorkflow = (ProjectDeploymentWorkflowModel) o;
    return Objects.equals(this.createdBy, projectDeploymentWorkflow.createdBy) &&
        Objects.equals(this.createdDate, projectDeploymentWorkflow.createdDate) &&
        Objects.equals(this.inputs, projectDeploymentWorkflow.inputs) &&
        Objects.equals(this.connections, projectDeploymentWorkflow.connections) &&
        Objects.equals(this.enabled, projectDeploymentWorkflow.enabled) &&
        Objects.equals(this.id, projectDeploymentWorkflow.id) &&
        Objects.equals(this.lastExecutionDate, projectDeploymentWorkflow.lastExecutionDate) &&
        Objects.equals(this.lastExecutionStartDate, projectDeploymentWorkflow.lastExecutionStartDate) &&
        Objects.equals(this.lastExecutionStatus, projectDeploymentWorkflow.lastExecutionStatus) &&
        Objects.equals(this.lastModifiedBy, projectDeploymentWorkflow.lastModifiedBy) &&
        Objects.equals(this.lastModifiedDate, projectDeploymentWorkflow.lastModifiedDate) &&
        Objects.equals(this.projectDeploymentId, projectDeploymentWorkflow.projectDeploymentId) &&
        Objects.equals(this.staticWebhookUrl, projectDeploymentWorkflow.staticWebhookUrl) &&
        Objects.equals(this.workflowId, projectDeploymentWorkflow.workflowId) &&
        Objects.equals(this.workflowUuid, projectDeploymentWorkflow.workflowUuid) &&
        Objects.equals(this.version, projectDeploymentWorkflow.version);
  }

  @Override
  public int hashCode() {
    return Objects.hash(createdBy, createdDate, inputs, connections, enabled, id, lastExecutionDate, lastExecutionStartDate, lastExecutionStatus, lastModifiedBy, lastModifiedDate, projectDeploymentId, staticWebhookUrl, workflowId, workflowUuid, version);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectDeploymentWorkflowModel {\n");
    sb.append("    createdBy: ").append(toIndentedString(createdBy)).append("\n");
    sb.append("    createdDate: ").append(toIndentedString(createdDate)).append("\n");
    sb.append("    inputs: ").append(toIndentedString(inputs)).append("\n");
    sb.append("    connections: ").append(toIndentedString(connections)).append("\n");
    sb.append("    enabled: ").append(toIndentedString(enabled)).append("\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    lastExecutionDate: ").append(toIndentedString(lastExecutionDate)).append("\n");
    sb.append("    lastExecutionStartDate: ").append(toIndentedString(lastExecutionStartDate)).append("\n");
    sb.append("    lastExecutionStatus: ").append(toIndentedString(lastExecutionStatus)).append("\n");
    sb.append("    lastModifiedBy: ").append(toIndentedString(lastModifiedBy)).append("\n");
    sb.append("    lastModifiedDate: ").append(toIndentedString(lastModifiedDate)).append("\n");
    sb.append("    projectDeploymentId: ").append(toIndentedString(projectDeploymentId)).append("\n");
    sb.append("    staticWebhookUrl: ").append(toIndentedString(staticWebhookUrl)).append("\n");
    sb.append("    workflowId: ").append(toIndentedString(workflowId)).append("\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
    sb.append("    version: ").append(toIndentedString(version)).append("\n");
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

