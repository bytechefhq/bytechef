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
 * CreateProjectRequestModel
 */

@JsonTypeName("CreateProjectRequest")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T15:53:29.877638+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class CreateProjectRequestModel {

  private String name;

  private Long workspaceId;

  public CreateProjectRequestModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public CreateProjectRequestModel(String name, Long workspaceId) {
    this.name = name;
    this.workspaceId = workspaceId;
  }

  public CreateProjectRequestModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * The name of the project.
   * @return name
   */
  @NotNull 
  @Schema(name = "name", description = "The name of the project.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public CreateProjectRequestModel workspaceId(Long workspaceId) {
    this.workspaceId = workspaceId;
    return this;
  }

  /**
   * The id of the workspace the project belongs to.
   * @return workspaceId
   */
  @NotNull 
  @Schema(name = "workspaceId", description = "The id of the workspace the project belongs to.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workspaceId")
  public Long getWorkspaceId() {
    return workspaceId;
  }

  @JsonProperty("workspaceId")
  public void setWorkspaceId(Long workspaceId) {
    this.workspaceId = workspaceId;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    CreateProjectRequestModel createProjectRequest = (CreateProjectRequestModel) o;
    return Objects.equals(this.name, createProjectRequest.name) &&
        Objects.equals(this.workspaceId, createProjectRequest.workspaceId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, workspaceId);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class CreateProjectRequestModel {\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    workspaceId: ").append(toIndentedString(workspaceId)).append("\n");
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

