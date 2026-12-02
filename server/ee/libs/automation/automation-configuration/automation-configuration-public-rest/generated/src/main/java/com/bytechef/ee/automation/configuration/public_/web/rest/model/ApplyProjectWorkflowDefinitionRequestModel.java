package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowKindModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * ApplyProjectWorkflowDefinitionRequestModel
 */

@JsonTypeName("ApplyProjectWorkflowDefinitionRequest")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T20:42:45.505933+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ApplyProjectWorkflowDefinitionRequestModel {

  private String definition;

  private @Nullable String expectedWorkflowId;

  private @Nullable WorkflowKindModel kind;

  private Integer version;

  public ApplyProjectWorkflowDefinitionRequestModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ApplyProjectWorkflowDefinitionRequestModel(String definition, Integer version) {
    this.definition = definition;
    this.version = version;
  }

  public ApplyProjectWorkflowDefinitionRequestModel definition(String definition) {
    this.definition = definition;
    return this;
  }

  /**
   * The workflow definition in JSON.
   * @return definition
   */
  @NotNull 
  @Schema(name = "definition", description = "The workflow definition in JSON.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("definition")
  public String getDefinition() {
    return definition;
  }

  @JsonProperty("definition")
  public void setDefinition(String definition) {
    this.definition = definition;
  }

  public ApplyProjectWorkflowDefinitionRequestModel expectedWorkflowId(@Nullable String expectedWorkflowId) {
    this.expectedWorkflowId = expectedWorkflowId;
    return this;
  }

  /**
   * The id of the DRAFT workflow the definition was based on. When the project's DRAFT workflow with this uuid has another id, the project was published since and nothing is saved (VERSION_CONFLICT, with the current DRAFT id in workflowId).
   * @return expectedWorkflowId
   */
  
  @Schema(name = "expectedWorkflowId", description = "The id of the DRAFT workflow the definition was based on. When the project's DRAFT workflow with this uuid has another id, the project was published since and nothing is saved (VERSION_CONFLICT, with the current DRAFT id in workflowId).", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("expectedWorkflowId")
  public @Nullable String getExpectedWorkflowId() {
    return expectedWorkflowId;
  }

  @JsonProperty("expectedWorkflowId")
  public void setExpectedWorkflowId(@Nullable String expectedWorkflowId) {
    this.expectedWorkflowId = expectedWorkflowId;
  }

  public ApplyProjectWorkflowDefinitionRequestModel kind(@Nullable WorkflowKindModel kind) {
    this.kind = kind;
    return this;
  }

  /**
   * Get kind
   * @return kind
   */
  @Valid 
  @Schema(name = "kind", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("kind")
  public @Nullable WorkflowKindModel getKind() {
    return kind;
  }

  @JsonProperty("kind")
  public void setKind(@Nullable WorkflowKindModel kind) {
    this.kind = kind;
  }

  public ApplyProjectWorkflowDefinitionRequestModel version(Integer version) {
    this.version = version;
    return this;
  }

  /**
   * The workflow version the definition was based on.
   * @return version
   */
  @NotNull 
  @Schema(name = "version", description = "The workflow version the definition was based on.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("version")
  public Integer getVersion() {
    return version;
  }

  @JsonProperty("version")
  public void setVersion(Integer version) {
    this.version = version;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ApplyProjectWorkflowDefinitionRequestModel applyProjectWorkflowDefinitionRequest = (ApplyProjectWorkflowDefinitionRequestModel) o;
    return Objects.equals(this.definition, applyProjectWorkflowDefinitionRequest.definition) &&
        Objects.equals(this.expectedWorkflowId, applyProjectWorkflowDefinitionRequest.expectedWorkflowId) &&
        Objects.equals(this.kind, applyProjectWorkflowDefinitionRequest.kind) &&
        Objects.equals(this.version, applyProjectWorkflowDefinitionRequest.version);
  }

  @Override
  public int hashCode() {
    return Objects.hash(definition, expectedWorkflowId, kind, version);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ApplyProjectWorkflowDefinitionRequestModel {\n");
    sb.append("    definition: ").append(toIndentedString(definition)).append("\n");
    sb.append("    expectedWorkflowId: ").append(toIndentedString(expectedWorkflowId)).append("\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    version: ").append(toIndentedString(version)).append("\n");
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

