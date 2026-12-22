package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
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
 * What a pull from the git repository did with the project.
 */

@Schema(name = "ProjectPullResult", description = "What a pull from the git repository did with the project.")
@JsonTypeName("ProjectPullResult")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:50:24.762611+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectPullResultModel {

  private List<String> publishBlockers = new ArrayList<>();

  private Boolean published;

  public ProjectPullResultModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ProjectPullResultModel(List<String> publishBlockers, Boolean published) {
    this.publishBlockers = publishBlockers;
    this.published = published;
  }

  public ProjectPullResultModel publishBlockers(List<String> publishBlockers) {
    this.publishBlockers = publishBlockers;
    return this;
  }

  public ProjectPullResultModel addPublishBlockersItem(String publishBlockersItem) {
    if (this.publishBlockers == null) {
      this.publishBlockers = new ArrayList<>();
    }
    this.publishBlockers.add(publishBlockersItem);
    return this;
  }

  /**
   * Why the pulled content was not published, one line per content that is not ready. An app that is not accepted is named. Empty when the project was published or the branch has nothing to pull.
   * @return publishBlockers
   */
  @NotNull 
  @Schema(name = "publishBlockers", description = "Why the pulled content was not published, one line per content that is not ready. An app that is not accepted is named. Empty when the project was published or the branch has nothing to pull.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("publishBlockers")
  public List<String> getPublishBlockers() {
    return publishBlockers;
  }

  @JsonProperty("publishBlockers")
  public void setPublishBlockers(List<String> publishBlockers) {
    this.publishBlockers = publishBlockers;
  }

  public ProjectPullResultModel published(Boolean published) {
    this.published = published;
    return this;
  }

  /**
   * If the pulled content was published as a new project version.
   * @return published
   */
  @NotNull 
  @Schema(name = "published", description = "If the pulled content was published as a new project version.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("published")
  public Boolean getPublished() {
    return published;
  }

  @JsonProperty("published")
  public void setPublished(Boolean published) {
    this.published = published;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ProjectPullResultModel projectPullResult = (ProjectPullResultModel) o;
    return Objects.equals(this.publishBlockers, projectPullResult.publishBlockers) &&
        Objects.equals(this.published, projectPullResult.published);
  }

  @Override
  public int hashCode() {
    return Objects.hash(publishBlockers, published);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectPullResultModel {\n");
    sb.append("    publishBlockers: ").append(toIndentedString(publishBlockers)).append("\n");
    sb.append("    published: ").append(toIndentedString(published)).append("\n");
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

