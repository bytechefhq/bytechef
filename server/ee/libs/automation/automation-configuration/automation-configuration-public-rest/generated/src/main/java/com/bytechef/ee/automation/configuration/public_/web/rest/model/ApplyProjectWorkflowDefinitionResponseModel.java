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
 * ApplyProjectWorkflowDefinitionResponseModel
 */

@JsonTypeName("ApplyProjectWorkflowDefinitionResponse")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T15:53:29.877638+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ApplyProjectWorkflowDefinitionResponseModel {

  private Integer version;

  private List<String> warnings = new ArrayList<>();

  private String workflowId;

  private String workflowUuid;

  public ApplyProjectWorkflowDefinitionResponseModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ApplyProjectWorkflowDefinitionResponseModel(Integer version, List<String> warnings, String workflowId, String workflowUuid) {
    this.version = version;
    this.warnings = warnings;
    this.workflowId = workflowId;
    this.workflowUuid = workflowUuid;
  }

  public ApplyProjectWorkflowDefinitionResponseModel version(Integer version) {
    this.version = version;
    return this;
  }

  /**
   * The new version of the workflow.
   * @return version
   */
  @NotNull 
  @Schema(name = "version", description = "The new version of the workflow.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("version")
  public Integer getVersion() {
    return version;
  }

  @JsonProperty("version")
  public void setVersion(Integer version) {
    this.version = version;
  }

  public ApplyProjectWorkflowDefinitionResponseModel warnings(List<String> warnings) {
    this.warnings = warnings;
    return this;
  }

  public ApplyProjectWorkflowDefinitionResponseModel addWarningsItem(String warningsItem) {
    if (this.warnings == null) {
      this.warnings = new ArrayList<>();
    }
    this.warnings.add(warningsItem);
    return this;
  }

  /**
   * The validation warnings the saved definition still has.
   * @return warnings
   */
  @NotNull 
  @Schema(name = "warnings", description = "The validation warnings the saved definition still has.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("warnings")
  public List<String> getWarnings() {
    return warnings;
  }

  @JsonProperty("warnings")
  public void setWarnings(List<String> warnings) {
    this.warnings = warnings;
  }

  public ApplyProjectWorkflowDefinitionResponseModel workflowId(String workflowId) {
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

  public ApplyProjectWorkflowDefinitionResponseModel workflowUuid(String workflowUuid) {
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
    ApplyProjectWorkflowDefinitionResponseModel applyProjectWorkflowDefinitionResponse = (ApplyProjectWorkflowDefinitionResponseModel) o;
    return Objects.equals(this.version, applyProjectWorkflowDefinitionResponse.version) &&
        Objects.equals(this.warnings, applyProjectWorkflowDefinitionResponse.warnings) &&
        Objects.equals(this.workflowId, applyProjectWorkflowDefinitionResponse.workflowId) &&
        Objects.equals(this.workflowUuid, applyProjectWorkflowDefinitionResponse.workflowUuid);
  }

  @Override
  public int hashCode() {
    return Objects.hash(version, warnings, workflowId, workflowUuid);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ApplyProjectWorkflowDefinitionResponseModel {\n");
    sb.append("    version: ").append(toIndentedString(version)).append("\n");
    sb.append("    warnings: ").append(toIndentedString(warnings)).append("\n");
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

