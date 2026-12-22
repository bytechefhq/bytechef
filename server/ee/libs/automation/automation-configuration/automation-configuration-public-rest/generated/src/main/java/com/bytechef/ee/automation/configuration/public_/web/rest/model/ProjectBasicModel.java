package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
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
 * A project list row.
 */

@Schema(name = "ProjectBasic", description = "A project list row.")
@JsonTypeName("ProjectBasic")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T00:11:06.494410+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectBasicModel {

  private Long id;

  private @Nullable String name;

  private @Nullable String description;

  private @Nullable Boolean codeWorkflow;

  private @Nullable Integer lastVersion;

  private @Nullable Integer lastPublishedVersion;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastPublishedDate;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastModifiedDate;

  public ProjectBasicModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ProjectBasicModel(Long id) {
    this.id = id;
  }

  public ProjectBasicModel id(Long id) {
    this.id = id;
    return this;
  }

  /**
   * The id of a project.
   * @return id
   */
  @NotNull 
  @Schema(name = "id", description = "The id of a project.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("id")
  public Long getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(Long id) {
    this.id = id;
  }

  public ProjectBasicModel name(@Nullable String name) {
    this.name = name;
    return this;
  }

  /**
   * The name of a project.
   * @return name
   */
  
  @Schema(name = "name", description = "The name of a project.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("name")
  public @Nullable String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(@Nullable String name) {
    this.name = name;
  }

  public ProjectBasicModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * The description of a project.
   * @return description
   */
  
  @Schema(name = "description", description = "The description of a project.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public ProjectBasicModel codeWorkflow(@Nullable Boolean codeWorkflow) {
    this.codeWorkflow = codeWorkflow;
    return this;
  }

  /**
   * Whether the project is deployed from a file of code workflows.
   * @return codeWorkflow
   */
  
  @Schema(name = "codeWorkflow", description = "Whether the project is deployed from a file of code workflows.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("codeWorkflow")
  public @Nullable Boolean getCodeWorkflow() {
    return codeWorkflow;
  }

  @JsonProperty("codeWorkflow")
  public void setCodeWorkflow(@Nullable Boolean codeWorkflow) {
    this.codeWorkflow = codeWorkflow;
  }

  public ProjectBasicModel lastVersion(@Nullable Integer lastVersion) {
    this.lastVersion = lastVersion;
    return this;
  }

  /**
   * The last project version, which is the draft.
   * @return lastVersion
   */
  
  @Schema(name = "lastVersion", description = "The last project version, which is the draft.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastVersion")
  public @Nullable Integer getLastVersion() {
    return lastVersion;
  }

  @JsonProperty("lastVersion")
  public void setLastVersion(@Nullable Integer lastVersion) {
    this.lastVersion = lastVersion;
  }

  public ProjectBasicModel lastPublishedVersion(@Nullable Integer lastPublishedVersion) {
    this.lastPublishedVersion = lastPublishedVersion;
    return this;
  }

  /**
   * The last published project version.
   * @return lastPublishedVersion
   */
  
  @Schema(name = "lastPublishedVersion", description = "The last published project version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastPublishedVersion")
  public @Nullable Integer getLastPublishedVersion() {
    return lastPublishedVersion;
  }

  @JsonProperty("lastPublishedVersion")
  public void setLastPublishedVersion(@Nullable Integer lastPublishedVersion) {
    this.lastPublishedVersion = lastPublishedVersion;
  }

  public ProjectBasicModel lastPublishedDate(@Nullable OffsetDateTime lastPublishedDate) {
    this.lastPublishedDate = lastPublishedDate;
    return this;
  }

  /**
   * The instant the project was last published.
   * @return lastPublishedDate
   */
  @Valid 
  @Schema(name = "lastPublishedDate", description = "The instant the project was last published.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastPublishedDate")
  public @Nullable OffsetDateTime getLastPublishedDate() {
    return lastPublishedDate;
  }

  @JsonProperty("lastPublishedDate")
  public void setLastPublishedDate(@Nullable OffsetDateTime lastPublishedDate) {
    this.lastPublishedDate = lastPublishedDate;
  }

  public ProjectBasicModel lastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
    return this;
  }

  /**
   * The instant the project was last modified.
   * @return lastModifiedDate
   */
  @Valid 
  @Schema(name = "lastModifiedDate", description = "The instant the project was last modified.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastModifiedDate")
  public @Nullable OffsetDateTime getLastModifiedDate() {
    return lastModifiedDate;
  }

  @JsonProperty("lastModifiedDate")
  public void setLastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ProjectBasicModel projectBasic = (ProjectBasicModel) o;
    return Objects.equals(this.id, projectBasic.id) &&
        Objects.equals(this.name, projectBasic.name) &&
        Objects.equals(this.description, projectBasic.description) &&
        Objects.equals(this.codeWorkflow, projectBasic.codeWorkflow) &&
        Objects.equals(this.lastVersion, projectBasic.lastVersion) &&
        Objects.equals(this.lastPublishedVersion, projectBasic.lastPublishedVersion) &&
        Objects.equals(this.lastPublishedDate, projectBasic.lastPublishedDate) &&
        Objects.equals(this.lastModifiedDate, projectBasic.lastModifiedDate);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, name, description, codeWorkflow, lastVersion, lastPublishedVersion, lastPublishedDate, lastModifiedDate);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectBasicModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    codeWorkflow: ").append(toIndentedString(codeWorkflow)).append("\n");
    sb.append("    lastVersion: ").append(toIndentedString(lastVersion)).append("\n");
    sb.append("    lastPublishedVersion: ").append(toIndentedString(lastPublishedVersion)).append("\n");
    sb.append("    lastPublishedDate: ").append(toIndentedString(lastPublishedDate)).append("\n");
    sb.append("    lastModifiedDate: ").append(toIndentedString(lastModifiedDate)).append("\n");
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

