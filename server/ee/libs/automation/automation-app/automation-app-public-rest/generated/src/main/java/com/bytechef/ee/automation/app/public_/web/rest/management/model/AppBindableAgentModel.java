package com.bytechef.ee.automation.app.public_.web.rest.management.model;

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
 * A deployed agent that can fill a need of an app instance.
 */

@Schema(name = "AppBindableAgent", description = "A deployed agent that can fill a need of an app instance.")
@JsonTypeName("AppBindableAgent")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppBindableAgentModel {

  private @Nullable Long projectDeploymentId;

  private @Nullable String projectDeploymentName;

  private @Nullable Long projectId;

  private @Nullable String projectUuid;

  private @Nullable String projectName;

  private @Nullable String workflowUuid;

  private @Nullable String label;

  public AppBindableAgentModel projectDeploymentId(@Nullable Long projectDeploymentId) {
    this.projectDeploymentId = projectDeploymentId;
    return this;
  }

  /**
   * Get projectDeploymentId
   * @return projectDeploymentId
   */
  
  @Schema(name = "projectDeploymentId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectDeploymentId")
  public @Nullable Long getProjectDeploymentId() {
    return projectDeploymentId;
  }

  @JsonProperty("projectDeploymentId")
  public void setProjectDeploymentId(@Nullable Long projectDeploymentId) {
    this.projectDeploymentId = projectDeploymentId;
  }

  public AppBindableAgentModel projectDeploymentName(@Nullable String projectDeploymentName) {
    this.projectDeploymentName = projectDeploymentName;
    return this;
  }

  /**
   * Get projectDeploymentName
   * @return projectDeploymentName
   */
  
  @Schema(name = "projectDeploymentName", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectDeploymentName")
  public @Nullable String getProjectDeploymentName() {
    return projectDeploymentName;
  }

  @JsonProperty("projectDeploymentName")
  public void setProjectDeploymentName(@Nullable String projectDeploymentName) {
    this.projectDeploymentName = projectDeploymentName;
  }

  public AppBindableAgentModel projectId(@Nullable Long projectId) {
    this.projectId = projectId;
    return this;
  }

  /**
   * Get projectId
   * @return projectId
   */
  
  @Schema(name = "projectId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectId")
  public @Nullable Long getProjectId() {
    return projectId;
  }

  @JsonProperty("projectId")
  public void setProjectId(@Nullable Long projectId) {
    this.projectId = projectId;
  }

  public AppBindableAgentModel projectUuid(@Nullable String projectUuid) {
    this.projectUuid = projectUuid;
    return this;
  }

  /**
   * Get projectUuid
   * @return projectUuid
   */
  
  @Schema(name = "projectUuid", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectUuid")
  public @Nullable String getProjectUuid() {
    return projectUuid;
  }

  @JsonProperty("projectUuid")
  public void setProjectUuid(@Nullable String projectUuid) {
    this.projectUuid = projectUuid;
  }

  public AppBindableAgentModel projectName(@Nullable String projectName) {
    this.projectName = projectName;
    return this;
  }

  /**
   * Get projectName
   * @return projectName
   */
  
  @Schema(name = "projectName", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectName")
  public @Nullable String getProjectName() {
    return projectName;
  }

  @JsonProperty("projectName")
  public void setProjectName(@Nullable String projectName) {
    this.projectName = projectName;
  }

  public AppBindableAgentModel workflowUuid(@Nullable String workflowUuid) {
    this.workflowUuid = workflowUuid;
    return this;
  }

  /**
   * Get workflowUuid
   * @return workflowUuid
   */
  
  @Schema(name = "workflowUuid", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowUuid")
  public @Nullable String getWorkflowUuid() {
    return workflowUuid;
  }

  @JsonProperty("workflowUuid")
  public void setWorkflowUuid(@Nullable String workflowUuid) {
    this.workflowUuid = workflowUuid;
  }

  public AppBindableAgentModel label(@Nullable String label) {
    this.label = label;
    return this;
  }

  /**
   * Get label
   * @return label
   */
  
  @Schema(name = "label", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("label")
  public @Nullable String getLabel() {
    return label;
  }

  @JsonProperty("label")
  public void setLabel(@Nullable String label) {
    this.label = label;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppBindableAgentModel appBindableAgent = (AppBindableAgentModel) o;
    return Objects.equals(this.projectDeploymentId, appBindableAgent.projectDeploymentId) &&
        Objects.equals(this.projectDeploymentName, appBindableAgent.projectDeploymentName) &&
        Objects.equals(this.projectId, appBindableAgent.projectId) &&
        Objects.equals(this.projectUuid, appBindableAgent.projectUuid) &&
        Objects.equals(this.projectName, appBindableAgent.projectName) &&
        Objects.equals(this.workflowUuid, appBindableAgent.workflowUuid) &&
        Objects.equals(this.label, appBindableAgent.label);
  }

  @Override
  public int hashCode() {
    return Objects.hash(projectDeploymentId, projectDeploymentName, projectId, projectUuid, projectName, workflowUuid, label);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppBindableAgentModel {\n");
    sb.append("    projectDeploymentId: ").append(toIndentedString(projectDeploymentId)).append("\n");
    sb.append("    projectDeploymentName: ").append(toIndentedString(projectDeploymentName)).append("\n");
    sb.append("    projectId: ").append(toIndentedString(projectId)).append("\n");
    sb.append("    projectUuid: ").append(toIndentedString(projectUuid)).append("\n");
    sb.append("    projectName: ").append(toIndentedString(projectName)).append("\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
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

