package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentAbilitiesModel;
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
 * An agent an app instance needs. key is the key of the need.
 */

@Schema(name = "AppAgent", description = "An agent an app instance needs. key is the key of the need.")
@JsonTypeName("AppAgent")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppAgentModel {

  private @Nullable String key;

  private @Nullable String projectUuid;

  private @Nullable String projectName;

  private @Nullable String workflowUuid;

  private @Nullable Long projectDeploymentId;

  private @Nullable Boolean usedAsWorkflow;

  private @Nullable AppAgentAbilitiesModel abilities;

  public AppAgentModel key(@Nullable String key) {
    this.key = key;
    return this;
  }

  /**
   * Get key
   * @return key
   */
  
  @Schema(name = "key", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("key")
  public @Nullable String getKey() {
    return key;
  }

  @JsonProperty("key")
  public void setKey(@Nullable String key) {
    this.key = key;
  }

  public AppAgentModel projectUuid(@Nullable String projectUuid) {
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

  public AppAgentModel projectName(@Nullable String projectName) {
    this.projectName = projectName;
    return this;
  }

  /**
   * Absent when the caller cannot see the project.
   * @return projectName
   */
  
  @Schema(name = "projectName", description = "Absent when the caller cannot see the project.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectName")
  public @Nullable String getProjectName() {
    return projectName;
  }

  @JsonProperty("projectName")
  public void setProjectName(@Nullable String projectName) {
    this.projectName = projectName;
  }

  public AppAgentModel workflowUuid(@Nullable String workflowUuid) {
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

  public AppAgentModel projectDeploymentId(@Nullable Long projectDeploymentId) {
    this.projectDeploymentId = projectDeploymentId;
    return this;
  }

  /**
   * The project deployment that runs the agent. Absent while the need is not confirmed.
   * @return projectDeploymentId
   */
  
  @Schema(name = "projectDeploymentId", description = "The project deployment that runs the agent. Absent while the need is not confirmed.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectDeploymentId")
  public @Nullable Long getProjectDeploymentId() {
    return projectDeploymentId;
  }

  @JsonProperty("projectDeploymentId")
  public void setProjectDeploymentId(@Nullable Long projectDeploymentId) {
    this.projectDeploymentId = projectDeploymentId;
  }

  public AppAgentModel usedAsWorkflow(@Nullable Boolean usedAsWorkflow) {
    this.usedAsWorkflow = usedAsWorkflow;
    return this;
  }

  /**
   * Whether the app needs the agent as a workflow. key is then the key of that workflow need.
   * @return usedAsWorkflow
   */
  
  @Schema(name = "usedAsWorkflow", description = "Whether the app needs the agent as a workflow. key is then the key of that workflow need.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("usedAsWorkflow")
  public @Nullable Boolean getUsedAsWorkflow() {
    return usedAsWorkflow;
  }

  @JsonProperty("usedAsWorkflow")
  public void setUsedAsWorkflow(@Nullable Boolean usedAsWorkflow) {
    this.usedAsWorkflow = usedAsWorkflow;
  }

  public AppAgentModel abilities(@Nullable AppAgentAbilitiesModel abilities) {
    this.abilities = abilities;
    return this;
  }

  /**
   * Get abilities
   * @return abilities
   */
  @Valid 
  @Schema(name = "abilities", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("abilities")
  public @Nullable AppAgentAbilitiesModel getAbilities() {
    return abilities;
  }

  @JsonProperty("abilities")
  public void setAbilities(@Nullable AppAgentAbilitiesModel abilities) {
    this.abilities = abilities;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppAgentModel appAgent = (AppAgentModel) o;
    return Objects.equals(this.key, appAgent.key) &&
        Objects.equals(this.projectUuid, appAgent.projectUuid) &&
        Objects.equals(this.projectName, appAgent.projectName) &&
        Objects.equals(this.workflowUuid, appAgent.workflowUuid) &&
        Objects.equals(this.projectDeploymentId, appAgent.projectDeploymentId) &&
        Objects.equals(this.usedAsWorkflow, appAgent.usedAsWorkflow) &&
        Objects.equals(this.abilities, appAgent.abilities);
  }

  @Override
  public int hashCode() {
    return Objects.hash(key, projectUuid, projectName, workflowUuid, projectDeploymentId, usedAsWorkflow, abilities);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppAgentModel {\n");
    sb.append("    key: ").append(toIndentedString(key)).append("\n");
    sb.append("    projectUuid: ").append(toIndentedString(projectUuid)).append("\n");
    sb.append("    projectName: ").append(toIndentedString(projectName)).append("\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
    sb.append("    projectDeploymentId: ").append(toIndentedString(projectDeploymentId)).append("\n");
    sb.append("    usedAsWorkflow: ").append(toIndentedString(usedAsWorkflow)).append("\n");
    sb.append("    abilities: ").append(toIndentedString(abilities)).append("\n");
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

