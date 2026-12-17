package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowConfigurationModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * A request to deploy a published project version.
 */

@Schema(name = "CreateProjectDeploymentRequest", description = "A request to deploy a published project version.")
@JsonTypeName("CreateProjectDeploymentRequest")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class CreateProjectDeploymentRequestModel {

  private Long workspaceId;

  private Long projectId;

  private @Nullable Integer projectVersion;

  private @Nullable String name;

  private @Nullable String description;

  private Boolean enabled = false;

  private List<@Valid WorkflowConfigurationModel> workflows = new ArrayList<>();

  public CreateProjectDeploymentRequestModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public CreateProjectDeploymentRequestModel(Long workspaceId, Long projectId) {
    this.workspaceId = workspaceId;
    this.projectId = projectId;
  }

  public CreateProjectDeploymentRequestModel workspaceId(Long workspaceId) {
    this.workspaceId = workspaceId;
    return this;
  }

  /**
   * The id of a workspace. Must be the workspace the API key belongs to.
   * @return workspaceId
   */
  @NotNull 
  @Schema(name = "workspaceId", description = "The id of a workspace. Must be the workspace the API key belongs to.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workspaceId")
  public Long getWorkspaceId() {
    return workspaceId;
  }

  @JsonProperty("workspaceId")
  public void setWorkspaceId(Long workspaceId) {
    this.workspaceId = workspaceId;
  }

  public CreateProjectDeploymentRequestModel projectId(Long projectId) {
    this.projectId = projectId;
    return this;
  }

  /**
   * The id of a project.
   * @return projectId
   */
  @NotNull 
  @Schema(name = "projectId", description = "The id of a project.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("projectId")
  public Long getProjectId() {
    return projectId;
  }

  @JsonProperty("projectId")
  public void setProjectId(Long projectId) {
    this.projectId = projectId;
  }

  public CreateProjectDeploymentRequestModel projectVersion(@Nullable Integer projectVersion) {
    this.projectVersion = projectVersion;
    return this;
  }

  /**
   * The published project version to deploy. Defaults to the last published one.
   * @return projectVersion
   */
  
  @Schema(name = "projectVersion", description = "The published project version to deploy. Defaults to the last published one.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectVersion")
  public @Nullable Integer getProjectVersion() {
    return projectVersion;
  }

  @JsonProperty("projectVersion")
  public void setProjectVersion(@Nullable Integer projectVersion) {
    this.projectVersion = projectVersion;
  }

  public CreateProjectDeploymentRequestModel name(@Nullable String name) {
    this.name = name;
    return this;
  }

  /**
   * The name of the deployment. Defaults to the name of the project.
   * @return name
   */
  
  @Schema(name = "name", description = "The name of the deployment. Defaults to the name of the project.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("name")
  public @Nullable String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(@Nullable String name) {
    this.name = name;
  }

  public CreateProjectDeploymentRequestModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * The description of the deployment.
   * @return description
   */
  
  @Schema(name = "description", description = "The description of the deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public CreateProjectDeploymentRequestModel enabled(Boolean enabled) {
    this.enabled = enabled;
    return this;
  }

  /**
   * Whether to enable the deployment.
   * @return enabled
   */
  
  @Schema(name = "enabled", description = "Whether to enable the deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("enabled")
  public Boolean getEnabled() {
    return enabled;
  }

  @JsonProperty("enabled")
  public void setEnabled(Boolean enabled) {
    this.enabled = enabled;
  }

  public CreateProjectDeploymentRequestModel workflows(List<@Valid WorkflowConfigurationModel> workflows) {
    this.workflows = workflows;
    return this;
  }

  public CreateProjectDeploymentRequestModel addWorkflowsItem(WorkflowConfigurationModel workflowsItem) {
    if (this.workflows == null) {
      this.workflows = new ArrayList<>();
    }
    this.workflows.add(workflowsItem);
    return this;
  }

  /**
   * The inputs and connections of workflows that need them.
   * @return workflows
   */
  
  @Schema(name = "workflows", description = "The inputs and connections of workflows that need them.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflows")
  public List<@Valid WorkflowConfigurationModel> getWorkflows() {
    return workflows;
  }

  @JsonProperty("workflows")
  public void setWorkflows(List<@Valid WorkflowConfigurationModel> workflows) {
    this.workflows = workflows;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    CreateProjectDeploymentRequestModel createProjectDeploymentRequest = (CreateProjectDeploymentRequestModel) o;
    return Objects.equals(this.workspaceId, createProjectDeploymentRequest.workspaceId) &&
        Objects.equals(this.projectId, createProjectDeploymentRequest.projectId) &&
        Objects.equals(this.projectVersion, createProjectDeploymentRequest.projectVersion) &&
        Objects.equals(this.name, createProjectDeploymentRequest.name) &&
        Objects.equals(this.description, createProjectDeploymentRequest.description) &&
        Objects.equals(this.enabled, createProjectDeploymentRequest.enabled) &&
        Objects.equals(this.workflows, createProjectDeploymentRequest.workflows);
  }

  @Override
  public int hashCode() {
    return Objects.hash(workspaceId, projectId, projectVersion, name, description, enabled, workflows);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class CreateProjectDeploymentRequestModel {\n");
    sb.append("    workspaceId: ").append(toIndentedString(workspaceId)).append("\n");
    sb.append("    projectId: ").append(toIndentedString(projectId)).append("\n");
    sb.append("    projectVersion: ").append(toIndentedString(projectVersion)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    enabled: ").append(toIndentedString(enabled)).append("\n");
    sb.append("    workflows: ").append(toIndentedString(workflows)).append("\n");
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

