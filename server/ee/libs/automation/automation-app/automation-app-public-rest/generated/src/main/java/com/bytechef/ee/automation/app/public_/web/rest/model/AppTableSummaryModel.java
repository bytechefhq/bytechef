package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableGroupModel;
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
 * AppTableSummaryModel
 */

@JsonTypeName("AppTableSummary")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableSummaryModel {

  private List<@Valid AppTableGroupModel> groups = new ArrayList<>();

  private Boolean isTruncated;

  private String timeZone;

  public AppTableSummaryModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableSummaryModel(List<@Valid AppTableGroupModel> groups, Boolean isTruncated, String timeZone) {
    this.groups = groups;
    this.isTruncated = isTruncated;
    this.timeZone = timeZone;
  }

  public AppTableSummaryModel groups(List<@Valid AppTableGroupModel> groups) {
    this.groups = groups;
    return this;
  }

  public AppTableSummaryModel addGroupsItem(AppTableGroupModel groupsItem) {
    if (this.groups == null) {
      this.groups = new ArrayList<>();
    }
    this.groups.add(groupsItem);
    return this;
  }

  /**
   * Get groups
   * @return groups
   */
  @NotNull 
  @Schema(name = "groups", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("groups")
  public List<@Valid AppTableGroupModel> getGroups() {
    return groups;
  }

  @JsonProperty("groups")
  public void setGroups(List<@Valid AppTableGroupModel> groups) {
    this.groups = groups;
  }

  public AppTableSummaryModel isTruncated(Boolean isTruncated) {
    this.isTruncated = isTruncated;
    return this;
  }

  /**
   * True when there are more groups than the limit.
   * @return isTruncated
   */
  @NotNull 
  @Schema(name = "isTruncated", description = "True when there are more groups than the limit.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("isTruncated")
  public Boolean getIsTruncated() {
    return isTruncated;
  }

  @JsonProperty("isTruncated")
  public void setIsTruncated(Boolean isTruncated) {
    this.isTruncated = isTruncated;
  }

  public AppTableSummaryModel timeZone(String timeZone) {
    this.timeZone = timeZone;
    return this;
  }

  /**
   * The time zone that was used.
   * @return timeZone
   */
  @NotNull 
  @Schema(name = "timeZone", description = "The time zone that was used.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("timeZone")
  public String getTimeZone() {
    return timeZone;
  }

  @JsonProperty("timeZone")
  public void setTimeZone(String timeZone) {
    this.timeZone = timeZone;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableSummaryModel appTableSummary = (AppTableSummaryModel) o;
    return Objects.equals(this.groups, appTableSummary.groups) &&
        Objects.equals(this.isTruncated, appTableSummary.isTruncated) &&
        Objects.equals(this.timeZone, appTableSummary.timeZone);
  }

  @Override
  public int hashCode() {
    return Objects.hash(groups, isTruncated, timeZone);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableSummaryModel {\n");
    sb.append("    groups: ").append(toIndentedString(groups)).append("\n");
    sb.append("    isTruncated: ").append(toIndentedString(isTruncated)).append("\n");
    sb.append("    timeZone: ").append(toIndentedString(timeZone)).append("\n");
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

