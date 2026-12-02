package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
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
 * An RFC 9457 problem detail.
 */

@Schema(name = "WorkflowApplyProblem", description = "An RFC 9457 problem detail.")
@JsonTypeName("WorkflowApplyProblem")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T20:42:45.505933+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class WorkflowApplyProblemModel {

  private @Nullable String detail;

  private List<String> problems = new ArrayList<>();

  /**
   * Why nothing was saved.
   */
  public enum ReasonEnum {
    DISALLOWED_COMPONENTS("DISALLOWED_COMPONENTS"),
    
    KIND("KIND"),
    
    NOT_DRAFT("NOT_DRAFT"),
    
    VALIDATION("VALIDATION"),
    
    VERSION_CONFLICT("VERSION_CONFLICT");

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

  private @Nullable Integer status;

  private @Nullable String title;

  private @Nullable String workflowId;

  public WorkflowApplyProblemModel detail(@Nullable String detail) {
    this.detail = detail;
    return this;
  }

  /**
   * What went wrong and what to do next.
   * @return detail
   */
  
  @Schema(name = "detail", description = "What went wrong and what to do next.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("detail")
  public @Nullable String getDetail() {
    return detail;
  }

  @JsonProperty("detail")
  public void setDetail(@Nullable String detail) {
    this.detail = detail;
  }

  public WorkflowApplyProblemModel problems(List<String> problems) {
    this.problems = problems;
    return this;
  }

  public WorkflowApplyProblemModel addProblemsItem(String problemsItem) {
    if (this.problems == null) {
      this.problems = new ArrayList<>();
    }
    this.problems.add(problemsItem);
    return this;
  }

  /**
   * The individual problems: validation errors, kind problems or component names.
   * @return problems
   */
  
  @Schema(name = "problems", description = "The individual problems: validation errors, kind problems or component names.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("problems")
  public List<String> getProblems() {
    return problems;
  }

  @JsonProperty("problems")
  public void setProblems(List<String> problems) {
    this.problems = problems;
  }

  public WorkflowApplyProblemModel reason(@Nullable ReasonEnum reason) {
    this.reason = reason;
    return this;
  }

  /**
   * Why nothing was saved.
   * @return reason
   */
  
  @Schema(name = "reason", description = "Why nothing was saved.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("reason")
  public @Nullable ReasonEnum getReason() {
    return reason;
  }

  @JsonProperty("reason")
  public void setReason(@Nullable ReasonEnum reason) {
    this.reason = reason;
  }

  public WorkflowApplyProblemModel status(@Nullable Integer status) {
    this.status = status;
    return this;
  }

  /**
   * The HTTP status.
   * @return status
   */
  
  @Schema(name = "status", description = "The HTTP status.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("status")
  public @Nullable Integer getStatus() {
    return status;
  }

  @JsonProperty("status")
  public void setStatus(@Nullable Integer status) {
    this.status = status;
  }

  public WorkflowApplyProblemModel title(@Nullable String title) {
    this.title = title;
    return this;
  }

  /**
   * The HTTP status phrase.
   * @return title
   */
  
  @Schema(name = "title", description = "The HTTP status phrase.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("title")
  public @Nullable String getTitle() {
    return title;
  }

  @JsonProperty("title")
  public void setTitle(@Nullable String title) {
    this.title = title;
  }

  public WorkflowApplyProblemModel workflowId(@Nullable String workflowId) {
    this.workflowId = workflowId;
    return this;
  }

  /**
   * With VERSION_CONFLICT after a publish: the id of the project's current DRAFT workflow.
   * @return workflowId
   */
  
  @Schema(name = "workflowId", description = "With VERSION_CONFLICT after a publish: the id of the project's current DRAFT workflow.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowId")
  public @Nullable String getWorkflowId() {
    return workflowId;
  }

  @JsonProperty("workflowId")
  public void setWorkflowId(@Nullable String workflowId) {
    this.workflowId = workflowId;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    WorkflowApplyProblemModel workflowApplyProblem = (WorkflowApplyProblemModel) o;
    return Objects.equals(this.detail, workflowApplyProblem.detail) &&
        Objects.equals(this.problems, workflowApplyProblem.problems) &&
        Objects.equals(this.reason, workflowApplyProblem.reason) &&
        Objects.equals(this.status, workflowApplyProblem.status) &&
        Objects.equals(this.title, workflowApplyProblem.title) &&
        Objects.equals(this.workflowId, workflowApplyProblem.workflowId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(detail, problems, reason, status, title, workflowId);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class WorkflowApplyProblemModel {\n");
    sb.append("    detail: ").append(toIndentedString(detail)).append("\n");
    sb.append("    problems: ").append(toIndentedString(problems)).append("\n");
    sb.append("    reason: ").append(toIndentedString(reason)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    workflowId: ").append(toIndentedString(workflowId)).append("\n");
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

