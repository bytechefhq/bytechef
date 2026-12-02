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
 * ProjectWorkflowSummaryModel
 */

@JsonTypeName("ProjectWorkflowSummary")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T15:53:29.877638+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectWorkflowSummaryModel {

  private String label;

  private Integer version;

  private String workflowId;

  private String workflowUuid;

  public ProjectWorkflowSummaryModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ProjectWorkflowSummaryModel(String label, Integer version, String workflowId, String workflowUuid) {
    this.label = label;
    this.version = version;
    this.workflowId = workflowId;
    this.workflowUuid = workflowUuid;
  }

  public ProjectWorkflowSummaryModel label(String label) {
    this.label = label;
    return this;
  }

  /**
   * The label of the workflow.
   * @return label
   */
  @NotNull 
  @Schema(name = "label", description = "The label of the workflow.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("label")
  public String getLabel() {
    return label;
  }

  @JsonProperty("label")
  public void setLabel(String label) {
    this.label = label;
  }

  public ProjectWorkflowSummaryModel version(Integer version) {
    this.version = version;
    return this;
  }

  /**
   * The version of the workflow.
   * @return version
   */
  @NotNull 
  @Schema(name = "version", description = "The version of the workflow.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("version")
  public Integer getVersion() {
    return version;
  }

  @JsonProperty("version")
  public void setVersion(Integer version) {
    this.version = version;
  }

  public ProjectWorkflowSummaryModel workflowId(String workflowId) {
    this.workflowId = workflowId;
    return this;
  }

  /**
   * The id of the DRAFT workflow.
   * @return workflowId
   */
  @NotNull 
  @Schema(name = "workflowId", description = "The id of the DRAFT workflow.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflowId")
  public String getWorkflowId() {
    return workflowId;
  }

  @JsonProperty("workflowId")
  public void setWorkflowId(String workflowId) {
    this.workflowId = workflowId;
  }

  public ProjectWorkflowSummaryModel workflowUuid(String workflowUuid) {
    this.workflowUuid = workflowUuid;
    return this;
  }

  /**
   * The uuid of the workflow.
   * @return workflowUuid
   */
  @NotNull 
  @Schema(name = "workflowUuid", description = "The uuid of the workflow.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflowUuid")
  public String getWorkflowUuid() {
    return workflowUuid;
  }

  @JsonProperty("workflowUuid")
  public void setWorkflowUuid(String workflowUuid) {
    this.workflowUuid = workflowUuid;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ProjectWorkflowSummaryModel projectWorkflowSummary = (ProjectWorkflowSummaryModel) o;
    return Objects.equals(this.label, projectWorkflowSummary.label) &&
        Objects.equals(this.version, projectWorkflowSummary.version) &&
        Objects.equals(this.workflowId, projectWorkflowSummary.workflowId) &&
        Objects.equals(this.workflowUuid, projectWorkflowSummary.workflowUuid);
  }

  @Override
  public int hashCode() {
    return Objects.hash(label, version, workflowId, workflowUuid);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectWorkflowSummaryModel {\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    version: ").append(toIndentedString(version)).append("\n");
    sb.append("    workflowId: ").append(toIndentedString(workflowId)).append("\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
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

