package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectDeploymentWorkflowModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
 * A deployment of a project version.
 */

@Schema(name = "ProjectDeployment", description = "A deployment of a project version.")
@JsonTypeName("ProjectDeployment")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectDeploymentModel {

  private Long id;

  private @Nullable String name;

  private @Nullable String description;

  private @Nullable Long projectId;

  private @Nullable String projectName;

  private @Nullable Integer projectVersion;

  private @Nullable EnvironmentModel environment;

  private @Nullable Boolean enabled;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastExecutionDate;

  private List<@Valid ProjectDeploymentWorkflowModel> workflows = new ArrayList<>();

  public ProjectDeploymentModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ProjectDeploymentModel(Long id) {
    this.id = id;
  }

  public ProjectDeploymentModel id(Long id) {
    this.id = id;
    return this;
  }

  /**
   * The id of a project deployment.
   * @return id
   */
  @NotNull 
  @Schema(name = "id", description = "The id of a project deployment.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("id")
  public Long getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(Long id) {
    this.id = id;
  }

  public ProjectDeploymentModel name(@Nullable String name) {
    this.name = name;
    return this;
  }

  /**
   * The name of a project deployment.
   * @return name
   */
  
  @Schema(name = "name", description = "The name of a project deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("name")
  public @Nullable String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(@Nullable String name) {
    this.name = name;
  }

  public ProjectDeploymentModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * The description of a project deployment.
   * @return description
   */
  
  @Schema(name = "description", description = "The description of a project deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public ProjectDeploymentModel projectId(@Nullable Long projectId) {
    this.projectId = projectId;
    return this;
  }

  /**
   * The id of the deployed project.
   * @return projectId
   */
  
  @Schema(name = "projectId", description = "The id of the deployed project.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectId")
  public @Nullable Long getProjectId() {
    return projectId;
  }

  @JsonProperty("projectId")
  public void setProjectId(@Nullable Long projectId) {
    this.projectId = projectId;
  }

  public ProjectDeploymentModel projectName(@Nullable String projectName) {
    this.projectName = projectName;
    return this;
  }

  /**
   * The name of the deployed project.
   * @return projectName
   */
  
  @Schema(name = "projectName", description = "The name of the deployed project.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectName")
  public @Nullable String getProjectName() {
    return projectName;
  }

  @JsonProperty("projectName")
  public void setProjectName(@Nullable String projectName) {
    this.projectName = projectName;
  }

  public ProjectDeploymentModel projectVersion(@Nullable Integer projectVersion) {
    this.projectVersion = projectVersion;
    return this;
  }

  /**
   * The deployed project version.
   * @return projectVersion
   */
  
  @Schema(name = "projectVersion", description = "The deployed project version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectVersion")
  public @Nullable Integer getProjectVersion() {
    return projectVersion;
  }

  @JsonProperty("projectVersion")
  public void setProjectVersion(@Nullable Integer projectVersion) {
    this.projectVersion = projectVersion;
  }

  public ProjectDeploymentModel environment(@Nullable EnvironmentModel environment) {
    this.environment = environment;
    return this;
  }

  /**
   * Get environment
   * @return environment
   */
  @Valid 
  @Schema(name = "environment", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("environment")
  public @Nullable EnvironmentModel getEnvironment() {
    return environment;
  }

  @JsonProperty("environment")
  public void setEnvironment(@Nullable EnvironmentModel environment) {
    this.environment = environment;
  }

  public ProjectDeploymentModel enabled(@Nullable Boolean enabled) {
    this.enabled = enabled;
    return this;
  }

  /**
   * Whether the deployment is enabled.
   * @return enabled
   */
  
  @Schema(name = "enabled", description = "Whether the deployment is enabled.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("enabled")
  public @Nullable Boolean getEnabled() {
    return enabled;
  }

  @JsonProperty("enabled")
  public void setEnabled(@Nullable Boolean enabled) {
    this.enabled = enabled;
  }

  public ProjectDeploymentModel lastExecutionDate(@Nullable OffsetDateTime lastExecutionDate) {
    this.lastExecutionDate = lastExecutionDate;
    return this;
  }

  /**
   * The instant the last workflow execution ended.
   * @return lastExecutionDate
   */
  @Valid 
  @Schema(name = "lastExecutionDate", description = "The instant the last workflow execution ended.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastExecutionDate")
  public @Nullable OffsetDateTime getLastExecutionDate() {
    return lastExecutionDate;
  }

  @JsonProperty("lastExecutionDate")
  public void setLastExecutionDate(@Nullable OffsetDateTime lastExecutionDate) {
    this.lastExecutionDate = lastExecutionDate;
  }

  public ProjectDeploymentModel workflows(List<@Valid ProjectDeploymentWorkflowModel> workflows) {
    this.workflows = workflows;
    return this;
  }

  public ProjectDeploymentModel addWorkflowsItem(ProjectDeploymentWorkflowModel workflowsItem) {
    if (this.workflows == null) {
      this.workflows = new ArrayList<>();
    }
    this.workflows.add(workflowsItem);
    return this;
  }

  /**
   * The deployed workflows.
   * @return workflows
   */
  
  @Schema(name = "workflows", description = "The deployed workflows.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflows")
  public List<@Valid ProjectDeploymentWorkflowModel> getWorkflows() {
    return workflows;
  }

  @JsonProperty("workflows")
  public void setWorkflows(List<@Valid ProjectDeploymentWorkflowModel> workflows) {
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
    ProjectDeploymentModel projectDeployment = (ProjectDeploymentModel) o;
    return Objects.equals(this.id, projectDeployment.id) &&
        Objects.equals(this.name, projectDeployment.name) &&
        Objects.equals(this.description, projectDeployment.description) &&
        Objects.equals(this.projectId, projectDeployment.projectId) &&
        Objects.equals(this.projectName, projectDeployment.projectName) &&
        Objects.equals(this.projectVersion, projectDeployment.projectVersion) &&
        Objects.equals(this.environment, projectDeployment.environment) &&
        Objects.equals(this.enabled, projectDeployment.enabled) &&
        Objects.equals(this.lastExecutionDate, projectDeployment.lastExecutionDate) &&
        Objects.equals(this.workflows, projectDeployment.workflows);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, name, description, projectId, projectName, projectVersion, environment, enabled, lastExecutionDate, workflows);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectDeploymentModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    projectId: ").append(toIndentedString(projectId)).append("\n");
    sb.append("    projectName: ").append(toIndentedString(projectName)).append("\n");
    sb.append("    projectVersion: ").append(toIndentedString(projectVersion)).append("\n");
    sb.append("    environment: ").append(toIndentedString(environment)).append("\n");
    sb.append("    enabled: ").append(toIndentedString(enabled)).append("\n");
    sb.append("    lastExecutionDate: ").append(toIndentedString(lastExecutionDate)).append("\n");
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

