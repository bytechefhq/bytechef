package com.bytechef.ee.embedded.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.ConnectedUserWorkflowExecutionModel;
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
 * A page of runs of a workflow.
 */

@Schema(name = "ConnectedUserWorkflowExecutionPage", description = "A page of runs of a workflow.")
@JsonTypeName("ConnectedUserWorkflowExecutionPage")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-04T08:02:08.654334+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ConnectedUserWorkflowExecutionPageModel {

  private List<@Valid ConnectedUserWorkflowExecutionModel> content = new ArrayList<>();

  private Integer totalPages;

  public ConnectedUserWorkflowExecutionPageModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ConnectedUserWorkflowExecutionPageModel(List<@Valid ConnectedUserWorkflowExecutionModel> content, Integer totalPages) {
    this.content = content;
    this.totalPages = totalPages;
  }

  public ConnectedUserWorkflowExecutionPageModel content(List<@Valid ConnectedUserWorkflowExecutionModel> content) {
    this.content = content;
    return this;
  }

  public ConnectedUserWorkflowExecutionPageModel addContentItem(ConnectedUserWorkflowExecutionModel contentItem) {
    if (this.content == null) {
      this.content = new ArrayList<>();
    }
    this.content.add(contentItem);
    return this;
  }

  /**
   * The runs of the page, newest first.
   * @return content
   */
  @NotNull 
  @Schema(name = "content", description = "The runs of the page, newest first.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("content")
  public List<@Valid ConnectedUserWorkflowExecutionModel> getContent() {
    return content;
  }

  @JsonProperty("content")
  public void setContent(List<@Valid ConnectedUserWorkflowExecutionModel> content) {
    this.content = content;
  }

  public ConnectedUserWorkflowExecutionPageModel totalPages(Integer totalPages) {
    this.totalPages = totalPages;
    return this;
  }

  /**
   * The number of pages.
   * @return totalPages
   */
  @NotNull 
  @Schema(name = "totalPages", description = "The number of pages.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("totalPages")
  public Integer getTotalPages() {
    return totalPages;
  }

  @JsonProperty("totalPages")
  public void setTotalPages(Integer totalPages) {
    this.totalPages = totalPages;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ConnectedUserWorkflowExecutionPageModel connectedUserWorkflowExecutionPage = (ConnectedUserWorkflowExecutionPageModel) o;
    return Objects.equals(this.content, connectedUserWorkflowExecutionPage.content) &&
        Objects.equals(this.totalPages, connectedUserWorkflowExecutionPage.totalPages);
  }

  @Override
  public int hashCode() {
    return Objects.hash(content, totalPages);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ConnectedUserWorkflowExecutionPageModel {\n");
    sb.append("    content: ").append(toIndentedString(content)).append("\n");
    sb.append("    totalPages: ").append(toIndentedString(totalPages)).append("\n");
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

