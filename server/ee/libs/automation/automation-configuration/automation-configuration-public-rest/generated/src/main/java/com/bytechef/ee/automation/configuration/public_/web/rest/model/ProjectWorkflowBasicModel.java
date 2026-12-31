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
 * A workflow of a project.
 */

@Schema(name = "ProjectWorkflowBasic", description = "A workflow of a project.")
@JsonTypeName("ProjectWorkflowBasic")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectWorkflowBasicModel {

  private String id;

  private @Nullable String uuid;

  private @Nullable String label;

  public ProjectWorkflowBasicModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ProjectWorkflowBasicModel(String id) {
    this.id = id;
  }

  public ProjectWorkflowBasicModel id(String id) {
    this.id = id;
    return this;
  }

  /**
   * The id of a workflow in this project version.
   * @return id
   */
  @NotNull 
  @Schema(name = "id", description = "The id of a workflow in this project version.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(String id) {
    this.id = id;
  }

  public ProjectWorkflowBasicModel uuid(@Nullable String uuid) {
    this.uuid = uuid;
    return this;
  }

  /**
   * The uuid of a workflow, which stays the same in every project version.
   * @return uuid
   */
  
  @Schema(name = "uuid", description = "The uuid of a workflow, which stays the same in every project version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("uuid")
  public @Nullable String getUuid() {
    return uuid;
  }

  @JsonProperty("uuid")
  public void setUuid(@Nullable String uuid) {
    this.uuid = uuid;
  }

  public ProjectWorkflowBasicModel label(@Nullable String label) {
    this.label = label;
    return this;
  }

  /**
   * The label of a workflow.
   * @return label
   */
  
  @Schema(name = "label", description = "The label of a workflow.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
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
    ProjectWorkflowBasicModel projectWorkflowBasic = (ProjectWorkflowBasicModel) o;
    return Objects.equals(this.id, projectWorkflowBasic.id) &&
        Objects.equals(this.uuid, projectWorkflowBasic.uuid) &&
        Objects.equals(this.label, projectWorkflowBasic.label);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, uuid, label);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectWorkflowBasicModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    uuid: ").append(toIndentedString(uuid)).append("\n");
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

