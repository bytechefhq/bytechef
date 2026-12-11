package com.bytechef.ee.embedded.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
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
 * A run of a workflow.
 */

@Schema(name = "ConnectedUserWorkflowExecution", description = "A run of a workflow.")
@JsonTypeName("ConnectedUserWorkflowExecution")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-04T08:02:08.654334+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ConnectedUserWorkflowExecutionModel {

  private Long id;

  private String status;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime startDate;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime endDate;

  private @Nullable String error;

  public ConnectedUserWorkflowExecutionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ConnectedUserWorkflowExecutionModel(Long id, String status) {
    this.id = id;
    this.status = status;
  }

  public ConnectedUserWorkflowExecutionModel id(Long id) {
    this.id = id;
    return this;
  }

  /**
   * The id of the run.
   * @return id
   */
  @NotNull 
  @Schema(name = "id", description = "The id of the run.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("id")
  public Long getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(Long id) {
    this.id = id;
  }

  public ConnectedUserWorkflowExecutionModel status(String status) {
    this.status = status;
    return this;
  }

  /**
   * The status of the run.
   * @return status
   */
  @NotNull 
  @Schema(name = "status", description = "The status of the run.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("status")
  public String getStatus() {
    return status;
  }

  @JsonProperty("status")
  public void setStatus(String status) {
    this.status = status;
  }

  public ConnectedUserWorkflowExecutionModel startDate(@Nullable OffsetDateTime startDate) {
    this.startDate = startDate;
    return this;
  }

  /**
   * When the run started.
   * @return startDate
   */
  @Valid 
  @Schema(name = "startDate", description = "When the run started.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("startDate")
  public @Nullable OffsetDateTime getStartDate() {
    return startDate;
  }

  @JsonProperty("startDate")
  public void setStartDate(@Nullable OffsetDateTime startDate) {
    this.startDate = startDate;
  }

  public ConnectedUserWorkflowExecutionModel endDate(@Nullable OffsetDateTime endDate) {
    this.endDate = endDate;
    return this;
  }

  /**
   * When the run ended.
   * @return endDate
   */
  @Valid 
  @Schema(name = "endDate", description = "When the run ended.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("endDate")
  public @Nullable OffsetDateTime getEndDate() {
    return endDate;
  }

  @JsonProperty("endDate")
  public void setEndDate(@Nullable OffsetDateTime endDate) {
    this.endDate = endDate;
  }

  public ConnectedUserWorkflowExecutionModel error(@Nullable String error) {
    this.error = error;
    return this;
  }

  /**
   * Why the run failed, without technical details. Null when it did not fail.
   * @return error
   */
  
  @Schema(name = "error", description = "Why the run failed, without technical details. Null when it did not fail.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("error")
  public @Nullable String getError() {
    return error;
  }

  @JsonProperty("error")
  public void setError(@Nullable String error) {
    this.error = error;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ConnectedUserWorkflowExecutionModel connectedUserWorkflowExecution = (ConnectedUserWorkflowExecutionModel) o;
    return Objects.equals(this.id, connectedUserWorkflowExecution.id) &&
        Objects.equals(this.status, connectedUserWorkflowExecution.status) &&
        Objects.equals(this.startDate, connectedUserWorkflowExecution.startDate) &&
        Objects.equals(this.endDate, connectedUserWorkflowExecution.endDate) &&
        Objects.equals(this.error, connectedUserWorkflowExecution.error);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, status, startDate, endDate, error);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ConnectedUserWorkflowExecutionModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    startDate: ").append(toIndentedString(startDate)).append("\n");
    sb.append("    endDate: ").append(toIndentedString(endDate)).append("\n");
    sb.append("    error: ").append(toIndentedString(error)).append("\n");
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

