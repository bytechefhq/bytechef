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
 * An agent the app talks to, of its own project or of another one.
 */

@Schema(name = "AppAgentNeed", description = "An agent the app talks to, of its own project or of another one.")
@JsonTypeName("AppAgentNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppAgentNeedModel {

  private String projectUuid;

  private String workflowUuid;

  private @Nullable String label;

  public AppAgentNeedModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppAgentNeedModel(String projectUuid, String workflowUuid) {
    this.projectUuid = projectUuid;
    this.workflowUuid = workflowUuid;
  }

  public AppAgentNeedModel projectUuid(String projectUuid) {
    this.projectUuid = projectUuid;
    return this;
  }

  /**
   * Get projectUuid
   * @return projectUuid
   */
  @NotNull 
  @Schema(name = "projectUuid", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("projectUuid")
  public String getProjectUuid() {
    return projectUuid;
  }

  @JsonProperty("projectUuid")
  public void setProjectUuid(String projectUuid) {
    this.projectUuid = projectUuid;
  }

  public AppAgentNeedModel workflowUuid(String workflowUuid) {
    this.workflowUuid = workflowUuid;
    return this;
  }

  /**
   * Get workflowUuid
   * @return workflowUuid
   */
  @NotNull 
  @Schema(name = "workflowUuid", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflowUuid")
  public String getWorkflowUuid() {
    return workflowUuid;
  }

  @JsonProperty("workflowUuid")
  public void setWorkflowUuid(String workflowUuid) {
    this.workflowUuid = workflowUuid;
  }

  public AppAgentNeedModel label(@Nullable String label) {
    this.label = label;
    return this;
  }

  /**
   * The title of the agent. ByteChef sets it and ignores what a request sends.
   * @return label
   */
  
  @Schema(name = "label", description = "The title of the agent. ByteChef sets it and ignores what a request sends.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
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
    AppAgentNeedModel appAgentNeed = (AppAgentNeedModel) o;
    return Objects.equals(this.projectUuid, appAgentNeed.projectUuid) &&
        Objects.equals(this.workflowUuid, appAgentNeed.workflowUuid) &&
        Objects.equals(this.label, appAgentNeed.label);
  }

  @Override
  public int hashCode() {
    return Objects.hash(projectUuid, workflowUuid, label);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppAgentNeedModel {\n");
    sb.append("    projectUuid: ").append(toIndentedString(projectUuid)).append("\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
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

