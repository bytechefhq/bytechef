package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectVersionModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectWorkflowBasicModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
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
 * A project with its versions and draft workflows.
 */

@Schema(name = "Project", description = "A project with its versions and draft workflows.")
@JsonTypeName("Project")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T05:02:52.839929+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectModel {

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

  private List<@Valid ProjectVersionModel> versions = new ArrayList<>();

  private @Nullable String uuid;

  private List<@Valid ProjectWorkflowBasicModel> workflows = new ArrayList<>();

  public ProjectModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ProjectModel(Long id) {
    this.id = id;
  }

  public ProjectModel id(Long id) {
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

  public ProjectModel name(@Nullable String name) {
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

  public ProjectModel description(@Nullable String description) {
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

  public ProjectModel codeWorkflow(@Nullable Boolean codeWorkflow) {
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

  public ProjectModel lastVersion(@Nullable Integer lastVersion) {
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

  public ProjectModel lastPublishedVersion(@Nullable Integer lastPublishedVersion) {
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

  public ProjectModel lastPublishedDate(@Nullable OffsetDateTime lastPublishedDate) {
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

  public ProjectModel lastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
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

  public ProjectModel versions(List<@Valid ProjectVersionModel> versions) {
    this.versions = versions;
    return this;
  }

  public ProjectModel addVersionsItem(ProjectVersionModel versionsItem) {
    if (this.versions == null) {
      this.versions = new ArrayList<>();
    }
    this.versions.add(versionsItem);
    return this;
  }

  /**
   * The project versions.
   * @return versions
   */
  
  @Schema(name = "versions", description = "The project versions.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("versions")
  public List<@Valid ProjectVersionModel> getVersions() {
    return versions;
  }

  @JsonProperty("versions")
  public void setVersions(List<@Valid ProjectVersionModel> versions) {
    this.versions = versions;
  }

  public ProjectModel uuid(@Nullable String uuid) {
    this.uuid = uuid;
    return this;
  }

  /**
   * The uuid of a project, which a workflow need of an app names.
   * @return uuid
   */
  
  @Schema(name = "uuid", description = "The uuid of a project, which a workflow need of an app names.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("uuid")
  public @Nullable String getUuid() {
    return uuid;
  }

  @JsonProperty("uuid")
  public void setUuid(@Nullable String uuid) {
    this.uuid = uuid;
  }

  public ProjectModel workflows(List<@Valid ProjectWorkflowBasicModel> workflows) {
    this.workflows = workflows;
    return this;
  }

  public ProjectModel addWorkflowsItem(ProjectWorkflowBasicModel workflowsItem) {
    if (this.workflows == null) {
      this.workflows = new ArrayList<>();
    }
    this.workflows.add(workflowsItem);
    return this;
  }

  /**
   * The workflows of the draft version.
   * @return workflows
   */
  
  @Schema(name = "workflows", description = "The workflows of the draft version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflows")
  public List<@Valid ProjectWorkflowBasicModel> getWorkflows() {
    return workflows;
  }

  @JsonProperty("workflows")
  public void setWorkflows(List<@Valid ProjectWorkflowBasicModel> workflows) {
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
    ProjectModel project = (ProjectModel) o;
    return Objects.equals(this.id, project.id) &&
        Objects.equals(this.name, project.name) &&
        Objects.equals(this.description, project.description) &&
        Objects.equals(this.codeWorkflow, project.codeWorkflow) &&
        Objects.equals(this.lastVersion, project.lastVersion) &&
        Objects.equals(this.lastPublishedVersion, project.lastPublishedVersion) &&
        Objects.equals(this.lastPublishedDate, project.lastPublishedDate) &&
        Objects.equals(this.lastModifiedDate, project.lastModifiedDate) &&
        Objects.equals(this.versions, project.versions) &&
        Objects.equals(this.uuid, project.uuid) &&
        Objects.equals(this.workflows, project.workflows);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, name, description, codeWorkflow, lastVersion, lastPublishedVersion, lastPublishedDate, lastModifiedDate, versions, uuid, workflows);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    codeWorkflow: ").append(toIndentedString(codeWorkflow)).append("\n");
    sb.append("    lastVersion: ").append(toIndentedString(lastVersion)).append("\n");
    sb.append("    lastPublishedVersion: ").append(toIndentedString(lastPublishedVersion)).append("\n");
    sb.append("    lastPublishedDate: ").append(toIndentedString(lastPublishedDate)).append("\n");
    sb.append("    lastModifiedDate: ").append(toIndentedString(lastModifiedDate)).append("\n");
    sb.append("    versions: ").append(toIndentedString(versions)).append("\n");
    sb.append("    uuid: ").append(toIndentedString(uuid)).append("\n");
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

