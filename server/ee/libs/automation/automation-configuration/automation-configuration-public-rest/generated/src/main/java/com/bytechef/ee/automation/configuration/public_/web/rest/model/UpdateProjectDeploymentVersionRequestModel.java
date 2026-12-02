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
 * A request to move a deployment to a project version.
 */

@Schema(name = "UpdateProjectDeploymentVersionRequest", description = "A request to move a deployment to a project version.")
@JsonTypeName("UpdateProjectDeploymentVersionRequest")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class UpdateProjectDeploymentVersionRequestModel {

  private Integer projectVersion;

  private List<@Valid WorkflowConfigurationModel> workflows = new ArrayList<>();

  public UpdateProjectDeploymentVersionRequestModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public UpdateProjectDeploymentVersionRequestModel(Integer projectVersion) {
    this.projectVersion = projectVersion;
  }

  public UpdateProjectDeploymentVersionRequestModel projectVersion(Integer projectVersion) {
    this.projectVersion = projectVersion;
    return this;
  }

  /**
   * The published project version to move to.
   * @return projectVersion
   */
  @NotNull 
  @Schema(name = "projectVersion", description = "The published project version to move to.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("projectVersion")
  public Integer getProjectVersion() {
    return projectVersion;
  }

  @JsonProperty("projectVersion")
  public void setProjectVersion(Integer projectVersion) {
    this.projectVersion = projectVersion;
  }

  public UpdateProjectDeploymentVersionRequestModel workflows(List<@Valid WorkflowConfigurationModel> workflows) {
    this.workflows = workflows;
    return this;
  }

  public UpdateProjectDeploymentVersionRequestModel addWorkflowsItem(WorkflowConfigurationModel workflowsItem) {
    if (this.workflows == null) {
      this.workflows = new ArrayList<>();
    }
    this.workflows.add(workflowsItem);
    return this;
  }

  /**
   * The inputs and connections of workflows. A workflow left out keeps its current configuration.
   * @return workflows
   */
  
  @Schema(name = "workflows", description = "The inputs and connections of workflows. A workflow left out keeps its current configuration.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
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
    UpdateProjectDeploymentVersionRequestModel updateProjectDeploymentVersionRequest = (UpdateProjectDeploymentVersionRequestModel) o;
    return Objects.equals(this.projectVersion, updateProjectDeploymentVersionRequest.projectVersion) &&
        Objects.equals(this.workflows, updateProjectDeploymentVersionRequest.workflows);
  }

  @Override
  public int hashCode() {
    return Objects.hash(projectVersion, workflows);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class UpdateProjectDeploymentVersionRequestModel {\n");
    sb.append("    projectVersion: ").append(toIndentedString(projectVersion)).append("\n");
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

