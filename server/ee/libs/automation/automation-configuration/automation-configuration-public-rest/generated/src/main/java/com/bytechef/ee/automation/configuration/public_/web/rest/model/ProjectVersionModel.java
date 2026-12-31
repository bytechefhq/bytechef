package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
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
 * A version of a project.
 */

@Schema(name = "ProjectVersion", description = "A version of a project.")
@JsonTypeName("ProjectVersion")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectVersionModel {

  private @Nullable Integer version;

  /**
   * The status of the project version.
   */
  public enum StatusEnum {
    DRAFT("DRAFT"),
    
    PUBLISHED("PUBLISHED");

    private final String value;

    StatusEnum(String value) {
      this.value = value;
    }

    @JsonValue
    public String getValue() {
      return value;
    }

    @Override
    public String toString() {
      return String.valueOf(value);
    }

    @JsonCreator
    public static StatusEnum fromValue(String value) {
      for (StatusEnum b : StatusEnum.values()) {
        if (b.value.equalsIgnoreCase(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private @Nullable StatusEnum status;

  private @Nullable String description;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime publishedDate;

  public ProjectVersionModel version(@Nullable Integer version) {
    this.version = version;
    return this;
  }

  /**
   * The project version.
   * @return version
   */
  
  @Schema(name = "version", description = "The project version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("version")
  public @Nullable Integer getVersion() {
    return version;
  }

  @JsonProperty("version")
  public void setVersion(@Nullable Integer version) {
    this.version = version;
  }

  public ProjectVersionModel status(@Nullable StatusEnum status) {
    this.status = status;
    return this;
  }

  /**
   * The status of the project version.
   * @return status
   */
  
  @Schema(name = "status", description = "The status of the project version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("status")
  public @Nullable StatusEnum getStatus() {
    return status;
  }

  @JsonProperty("status")
  public void setStatus(@Nullable StatusEnum status) {
    this.status = status;
  }

  public ProjectVersionModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * The description of the project version.
   * @return description
   */
  
  @Schema(name = "description", description = "The description of the project version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public ProjectVersionModel publishedDate(@Nullable OffsetDateTime publishedDate) {
    this.publishedDate = publishedDate;
    return this;
  }

  /**
   * The instant the project version was published.
   * @return publishedDate
   */
  @Valid 
  @Schema(name = "publishedDate", description = "The instant the project version was published.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("publishedDate")
  public @Nullable OffsetDateTime getPublishedDate() {
    return publishedDate;
  }

  @JsonProperty("publishedDate")
  public void setPublishedDate(@Nullable OffsetDateTime publishedDate) {
    this.publishedDate = publishedDate;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ProjectVersionModel projectVersion = (ProjectVersionModel) o;
    return Objects.equals(this.version, projectVersion.version) &&
        Objects.equals(this.status, projectVersion.status) &&
        Objects.equals(this.description, projectVersion.description) &&
        Objects.equals(this.publishedDate, projectVersion.publishedDate);
  }

  @Override
  public int hashCode() {
    return Objects.hash(version, status, description, publishedDate);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectVersionModel {\n");
    sb.append("    version: ").append(toIndentedString(version)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    publishedDate: ").append(toIndentedString(publishedDate)).append("\n");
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

