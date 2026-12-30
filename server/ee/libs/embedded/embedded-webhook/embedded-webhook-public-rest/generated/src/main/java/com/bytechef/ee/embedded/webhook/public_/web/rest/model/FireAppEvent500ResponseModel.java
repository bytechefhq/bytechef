package com.bytechef.ee.embedded.webhook.public_.web.rest.model;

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
 * FireAppEvent500ResponseModel
 */

@JsonTypeName("fireAppEvent_500_response")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-29T01:55:44.380930+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class FireAppEvent500ResponseModel {

  private @Nullable String title;

  private @Nullable Integer status;

  private @Nullable String detail;

  private @Nullable String instance;

  private List<String> failedWorkflows = new ArrayList<>();

  public FireAppEvent500ResponseModel title(@Nullable String title) {
    this.title = title;
    return this;
  }

  /**
   * Get title
   * @return title
   */
  
  @Schema(name = "title", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("title")
  public @Nullable String getTitle() {
    return title;
  }

  @JsonProperty("title")
  public void setTitle(@Nullable String title) {
    this.title = title;
  }

  public FireAppEvent500ResponseModel status(@Nullable Integer status) {
    this.status = status;
    return this;
  }

  /**
   * Get status
   * @return status
   */
  
  @Schema(name = "status", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("status")
  public @Nullable Integer getStatus() {
    return status;
  }

  @JsonProperty("status")
  public void setStatus(@Nullable Integer status) {
    this.status = status;
  }

  public FireAppEvent500ResponseModel detail(@Nullable String detail) {
    this.detail = detail;
    return this;
  }

  /**
   * Get detail
   * @return detail
   */
  
  @Schema(name = "detail", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("detail")
  public @Nullable String getDetail() {
    return detail;
  }

  @JsonProperty("detail")
  public void setDetail(@Nullable String detail) {
    this.detail = detail;
  }

  public FireAppEvent500ResponseModel instance(@Nullable String instance) {
    this.instance = instance;
    return this;
  }

  /**
   * Get instance
   * @return instance
   */
  
  @Schema(name = "instance", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("instance")
  public @Nullable String getInstance() {
    return instance;
  }

  @JsonProperty("instance")
  public void setInstance(@Nullable String instance) {
    this.instance = instance;
  }

  public FireAppEvent500ResponseModel failedWorkflows(List<String> failedWorkflows) {
    this.failedWorkflows = failedWorkflows;
    return this;
  }

  public FireAppEvent500ResponseModel addFailedWorkflowsItem(String failedWorkflowsItem) {
    if (this.failedWorkflows == null) {
      this.failedWorkflows = new ArrayList<>();
    }
    this.failedWorkflows.add(failedWorkflowsItem);
    return this;
  }

  /**
   * The workflows that were not started. Each entry is an opaque label, normally the uuid of the workflow. Missing when the event could not be processed.
   * @return failedWorkflows
   */
  
  @Schema(name = "failedWorkflows", description = "The workflows that were not started. Each entry is an opaque label, normally the uuid of the workflow. Missing when the event could not be processed.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("failedWorkflows")
  public List<String> getFailedWorkflows() {
    return failedWorkflows;
  }

  @JsonProperty("failedWorkflows")
  public void setFailedWorkflows(List<String> failedWorkflows) {
    this.failedWorkflows = failedWorkflows;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    FireAppEvent500ResponseModel fireAppEvent500Response = (FireAppEvent500ResponseModel) o;
    return Objects.equals(this.title, fireAppEvent500Response.title) &&
        Objects.equals(this.status, fireAppEvent500Response.status) &&
        Objects.equals(this.detail, fireAppEvent500Response.detail) &&
        Objects.equals(this.instance, fireAppEvent500Response.instance) &&
        Objects.equals(this.failedWorkflows, fireAppEvent500Response.failedWorkflows);
  }

  @Override
  public int hashCode() {
    return Objects.hash(title, status, detail, instance, failedWorkflows);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class FireAppEvent500ResponseModel {\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    detail: ").append(toIndentedString(detail)).append("\n");
    sb.append("    instance: ").append(toIndentedString(instance)).append("\n");
    sb.append("    failedWorkflows: ").append(toIndentedString(failedWorkflows)).append("\n");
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

