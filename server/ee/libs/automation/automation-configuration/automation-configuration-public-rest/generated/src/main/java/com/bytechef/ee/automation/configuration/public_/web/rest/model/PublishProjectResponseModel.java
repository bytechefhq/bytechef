package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectWorkflowVersionModel;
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
 * PublishProjectResponseModel
 */

@JsonTypeName("PublishProjectResponse")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T15:53:29.877638+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class PublishProjectResponseModel {

  private Integer projectVersion;

  private List<@Valid ProjectWorkflowVersionModel> workflows = new ArrayList<>();

  public PublishProjectResponseModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PublishProjectResponseModel(Integer projectVersion, List<@Valid ProjectWorkflowVersionModel> workflows) {
    this.projectVersion = projectVersion;
    this.workflows = workflows;
  }

  public PublishProjectResponseModel projectVersion(Integer projectVersion) {
    this.projectVersion = projectVersion;
    return this;
  }

  /**
   * The project version that was published.
   * @return projectVersion
   */
  @NotNull 
  @Schema(name = "projectVersion", description = "The project version that was published.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("projectVersion")
  public Integer getProjectVersion() {
    return projectVersion;
  }

  @JsonProperty("projectVersion")
  public void setProjectVersion(Integer projectVersion) {
    this.projectVersion = projectVersion;
  }

  public PublishProjectResponseModel workflows(List<@Valid ProjectWorkflowVersionModel> workflows) {
    this.workflows = workflows;
    return this;
  }

  public PublishProjectResponseModel addWorkflowsItem(ProjectWorkflowVersionModel workflowsItem) {
    if (this.workflows == null) {
      this.workflows = new ArrayList<>();
    }
    this.workflows.add(workflowsItem);
    return this;
  }

  /**
   * The new DRAFT workflows.
   * @return workflows
   */
  @NotNull 
  @Schema(name = "workflows", description = "The new DRAFT workflows.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflows")
  public List<@Valid ProjectWorkflowVersionModel> getWorkflows() {
    return workflows;
  }

  @JsonProperty("workflows")
  public void setWorkflows(List<@Valid ProjectWorkflowVersionModel> workflows) {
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
    PublishProjectResponseModel publishProjectResponse = (PublishProjectResponseModel) o;
    return Objects.equals(this.projectVersion, publishProjectResponse.projectVersion) &&
        Objects.equals(this.workflows, publishProjectResponse.workflows);
  }

  @Override
  public int hashCode() {
    return Objects.hash(projectVersion, workflows);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PublishProjectResponseModel {\n");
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

