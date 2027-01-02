package com.bytechef.ee.automation.app.public_.web.rest.management.model;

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
 * An API collection that can fill a need of an app instance.
 */

@Schema(name = "AppBindableApiCollection", description = "An API collection that can fill a need of an app instance.")
@JsonTypeName("AppBindableApiCollection")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T11:13:50.670168+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppBindableApiCollectionModel {

  private @Nullable Long apiCollectionId;

  private @Nullable String name;

  private @Nullable String contextPath;

  private @Nullable Integer collectionVersion;

  private @Nullable Long projectId;

  private @Nullable String projectName;

  private @Nullable Boolean available;

  public AppBindableApiCollectionModel apiCollectionId(@Nullable Long apiCollectionId) {
    this.apiCollectionId = apiCollectionId;
    return this;
  }

  /**
   * Get apiCollectionId
   * @return apiCollectionId
   */
  
  @Schema(name = "apiCollectionId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("apiCollectionId")
  public @Nullable Long getApiCollectionId() {
    return apiCollectionId;
  }

  @JsonProperty("apiCollectionId")
  public void setApiCollectionId(@Nullable Long apiCollectionId) {
    this.apiCollectionId = apiCollectionId;
  }

  public AppBindableApiCollectionModel name(@Nullable String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  
  @Schema(name = "name", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("name")
  public @Nullable String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(@Nullable String name) {
    this.name = name;
  }

  public AppBindableApiCollectionModel contextPath(@Nullable String contextPath) {
    this.contextPath = contextPath;
    return this;
  }

  /**
   * Get contextPath
   * @return contextPath
   */
  
  @Schema(name = "contextPath", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("contextPath")
  public @Nullable String getContextPath() {
    return contextPath;
  }

  @JsonProperty("contextPath")
  public void setContextPath(@Nullable String contextPath) {
    this.contextPath = contextPath;
  }

  public AppBindableApiCollectionModel collectionVersion(@Nullable Integer collectionVersion) {
    this.collectionVersion = collectionVersion;
    return this;
  }

  /**
   * Get collectionVersion
   * @return collectionVersion
   */
  
  @Schema(name = "collectionVersion", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("collectionVersion")
  public @Nullable Integer getCollectionVersion() {
    return collectionVersion;
  }

  @JsonProperty("collectionVersion")
  public void setCollectionVersion(@Nullable Integer collectionVersion) {
    this.collectionVersion = collectionVersion;
  }

  public AppBindableApiCollectionModel projectId(@Nullable Long projectId) {
    this.projectId = projectId;
    return this;
  }

  /**
   * Get projectId
   * @return projectId
   */
  
  @Schema(name = "projectId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectId")
  public @Nullable Long getProjectId() {
    return projectId;
  }

  @JsonProperty("projectId")
  public void setProjectId(@Nullable Long projectId) {
    this.projectId = projectId;
  }

  public AppBindableApiCollectionModel projectName(@Nullable String projectName) {
    this.projectName = projectName;
    return this;
  }

  /**
   * Get projectName
   * @return projectName
   */
  
  @Schema(name = "projectName", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("projectName")
  public @Nullable String getProjectName() {
    return projectName;
  }

  @JsonProperty("projectName")
  public void setProjectName(@Nullable String projectName) {
    this.projectName = projectName;
  }

  public AppBindableApiCollectionModel available(@Nullable Boolean available) {
    this.available = available;
    return this;
  }

  /**
   * Whether the collection's deployment is enabled.
   * @return available
   */
  
  @Schema(name = "available", description = "Whether the collection's deployment is enabled.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("available")
  public @Nullable Boolean getAvailable() {
    return available;
  }

  @JsonProperty("available")
  public void setAvailable(@Nullable Boolean available) {
    this.available = available;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppBindableApiCollectionModel appBindableApiCollection = (AppBindableApiCollectionModel) o;
    return Objects.equals(this.apiCollectionId, appBindableApiCollection.apiCollectionId) &&
        Objects.equals(this.name, appBindableApiCollection.name) &&
        Objects.equals(this.contextPath, appBindableApiCollection.contextPath) &&
        Objects.equals(this.collectionVersion, appBindableApiCollection.collectionVersion) &&
        Objects.equals(this.projectId, appBindableApiCollection.projectId) &&
        Objects.equals(this.projectName, appBindableApiCollection.projectName) &&
        Objects.equals(this.available, appBindableApiCollection.available);
  }

  @Override
  public int hashCode() {
    return Objects.hash(apiCollectionId, name, contextPath, collectionVersion, projectId, projectName, available);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppBindableApiCollectionModel {\n");
    sb.append("    apiCollectionId: ").append(toIndentedString(apiCollectionId)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    contextPath: ").append(toIndentedString(contextPath)).append("\n");
    sb.append("    collectionVersion: ").append(toIndentedString(collectionVersion)).append("\n");
    sb.append("    projectId: ").append(toIndentedString(projectId)).append("\n");
    sb.append("    projectName: ").append(toIndentedString(projectName)).append("\n");
    sb.append("    available: ").append(toIndentedString(available)).append("\n");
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

