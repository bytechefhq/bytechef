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
 * CreateProjectResponseModel
 */

@JsonTypeName("CreateProjectResponse")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T15:53:29.877638+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class CreateProjectResponseModel {

  private Long projectId;

  public CreateProjectResponseModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public CreateProjectResponseModel(Long projectId) {
    this.projectId = projectId;
  }

  public CreateProjectResponseModel projectId(Long projectId) {
    this.projectId = projectId;
    return this;
  }

  /**
   * The id of the created project.
   * @return projectId
   */
  @NotNull 
  @Schema(name = "projectId", description = "The id of the created project.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("projectId")
  public Long getProjectId() {
    return projectId;
  }

  @JsonProperty("projectId")
  public void setProjectId(Long projectId) {
    this.projectId = projectId;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    CreateProjectResponseModel createProjectResponse = (CreateProjectResponseModel) o;
    return Objects.equals(this.projectId, createProjectResponse.projectId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(projectId);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class CreateProjectResponseModel {\n");
    sb.append("    projectId: ").append(toIndentedString(projectId)).append("\n");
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

