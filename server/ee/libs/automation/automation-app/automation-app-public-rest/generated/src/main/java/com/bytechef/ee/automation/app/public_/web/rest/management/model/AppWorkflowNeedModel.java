package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.HashMap;
import java.util.Map;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * A workflow the app calls, of its own project or of another one.
 */

@Schema(name = "AppWorkflowNeed", description = "A workflow the app calls, of its own project or of another one.")
@JsonTypeName("AppWorkflowNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppWorkflowNeedModel {

  private String projectUuid;

  private String workflowUuid;

  private Map<String, Object> inputSchema = new HashMap<>();

  private Map<String, Object> outputSchema = new HashMap<>();

  public AppWorkflowNeedModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppWorkflowNeedModel(String projectUuid, String workflowUuid) {
    this.projectUuid = projectUuid;
    this.workflowUuid = workflowUuid;
  }

  public AppWorkflowNeedModel projectUuid(String projectUuid) {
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

  public AppWorkflowNeedModel workflowUuid(String workflowUuid) {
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

  public AppWorkflowNeedModel inputSchema(Map<String, Object> inputSchema) {
    this.inputSchema = inputSchema;
    return this;
  }

  public AppWorkflowNeedModel putInputSchemaItem(String key, Object inputSchemaItem) {
    if (this.inputSchema == null) {
      this.inputSchema = new HashMap<>();
    }
    this.inputSchema.put(key, inputSchemaItem);
    return this;
  }

  /**
   * Get inputSchema
   * @return inputSchema
   */
  
  @Schema(name = "inputSchema", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("inputSchema")
  public Map<String, Object> getInputSchema() {
    return inputSchema;
  }

  @JsonProperty("inputSchema")
  public void setInputSchema(Map<String, Object> inputSchema) {
    this.inputSchema = inputSchema;
  }

  public AppWorkflowNeedModel outputSchema(Map<String, Object> outputSchema) {
    this.outputSchema = outputSchema;
    return this;
  }

  public AppWorkflowNeedModel putOutputSchemaItem(String key, Object outputSchemaItem) {
    if (this.outputSchema == null) {
      this.outputSchema = new HashMap<>();
    }
    this.outputSchema.put(key, outputSchemaItem);
    return this;
  }

  /**
   * Get outputSchema
   * @return outputSchema
   */
  
  @Schema(name = "outputSchema", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("outputSchema")
  public Map<String, Object> getOutputSchema() {
    return outputSchema;
  }

  @JsonProperty("outputSchema")
  public void setOutputSchema(Map<String, Object> outputSchema) {
    this.outputSchema = outputSchema;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppWorkflowNeedModel appWorkflowNeed = (AppWorkflowNeedModel) o;
    return Objects.equals(this.projectUuid, appWorkflowNeed.projectUuid) &&
        Objects.equals(this.workflowUuid, appWorkflowNeed.workflowUuid) &&
        Objects.equals(this.inputSchema, appWorkflowNeed.inputSchema) &&
        Objects.equals(this.outputSchema, appWorkflowNeed.outputSchema);
  }

  @Override
  public int hashCode() {
    return Objects.hash(projectUuid, workflowUuid, inputSchema, outputSchema);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppWorkflowNeedModel {\n");
    sb.append("    projectUuid: ").append(toIndentedString(projectUuid)).append("\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
    sb.append("    inputSchema: ").append(toIndentedString(inputSchema)).append("\n");
    sb.append("    outputSchema: ").append(toIndentedString(outputSchema)).append("\n");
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

