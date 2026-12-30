package com.bytechef.ee.embedded.execution.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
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
 * The problem detail of a refused workflow execution restart.
 */

@Schema(name = "WorkflowExecutionRestartProblem", description = "The problem detail of a refused workflow execution restart.")
@JsonTypeName("WorkflowExecutionRestartProblem")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-28T12:30:22.250238+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class WorkflowExecutionRestartProblemModel {

  private @Nullable String title;

  private @Nullable Integer status;

  private @Nullable String detail;

  /**
   * Why the execution cannot be restarted. Set only on a 409, and absent there when other writes kept changing the execution.
   */
  public enum ReasonEnum {
    NOT_FAILED("NOT_FAILED"),
    
    SUBFLOW_EXECUTION("SUBFLOW_EXECUTION"),
    
    INSTANCE_DISABLED("INSTANCE_DISABLED"),
    
    WORKFLOW_DISABLED("WORKFLOW_DISABLED"),
    
    WORKFLOW_VERSION_UNAVAILABLE("WORKFLOW_VERSION_UNAVAILABLE"),
    
    CONNECTION_INVALID("CONNECTION_INVALID");

    private final String value;

    ReasonEnum(String value) {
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
    public static ReasonEnum fromValue(String value) {
      for (ReasonEnum b : ReasonEnum.values()) {
        if (b.value.equalsIgnoreCase(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private @Nullable ReasonEnum reason;

  public WorkflowExecutionRestartProblemModel title(@Nullable String title) {
    this.title = title;
    return this;
  }

  /**
   * A short summary of the problem.
   * @return title
   */
  
  @Schema(name = "title", description = "A short summary of the problem.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("title")
  public @Nullable String getTitle() {
    return title;
  }

  @JsonProperty("title")
  public void setTitle(@Nullable String title) {
    this.title = title;
  }

  public WorkflowExecutionRestartProblemModel status(@Nullable Integer status) {
    this.status = status;
    return this;
  }

  /**
   * The HTTP status code.
   * @return status
   */
  
  @Schema(name = "status", description = "The HTTP status code.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("status")
  public @Nullable Integer getStatus() {
    return status;
  }

  @JsonProperty("status")
  public void setStatus(@Nullable Integer status) {
    this.status = status;
  }

  public WorkflowExecutionRestartProblemModel detail(@Nullable String detail) {
    this.detail = detail;
    return this;
  }

  /**
   * An explanation of the problem.
   * @return detail
   */
  
  @Schema(name = "detail", description = "An explanation of the problem.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("detail")
  public @Nullable String getDetail() {
    return detail;
  }

  @JsonProperty("detail")
  public void setDetail(@Nullable String detail) {
    this.detail = detail;
  }

  public WorkflowExecutionRestartProblemModel reason(@Nullable ReasonEnum reason) {
    this.reason = reason;
    return this;
  }

  /**
   * Why the execution cannot be restarted. Set only on a 409, and absent there when other writes kept changing the execution.
   * @return reason
   */
  
  @Schema(name = "reason", description = "Why the execution cannot be restarted. Set only on a 409, and absent there when other writes kept changing the execution.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("reason")
  public @Nullable ReasonEnum getReason() {
    return reason;
  }

  @JsonProperty("reason")
  public void setReason(@Nullable ReasonEnum reason) {
    this.reason = reason;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    WorkflowExecutionRestartProblemModel workflowExecutionRestartProblem = (WorkflowExecutionRestartProblemModel) o;
    return Objects.equals(this.title, workflowExecutionRestartProblem.title) &&
        Objects.equals(this.status, workflowExecutionRestartProblem.status) &&
        Objects.equals(this.detail, workflowExecutionRestartProblem.detail) &&
        Objects.equals(this.reason, workflowExecutionRestartProblem.reason);
  }

  @Override
  public int hashCode() {
    return Objects.hash(title, status, detail, reason);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class WorkflowExecutionRestartProblemModel {\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    detail: ").append(toIndentedString(detail)).append("\n");
    sb.append("    reason: ").append(toIndentedString(reason)).append("\n");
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

