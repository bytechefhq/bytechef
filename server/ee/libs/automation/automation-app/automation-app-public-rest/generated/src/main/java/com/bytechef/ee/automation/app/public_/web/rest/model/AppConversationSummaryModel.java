package com.bytechef.ee.automation.app.public_.web.rest.model;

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
 * AppConversationSummaryModel
 */

@JsonTypeName("AppConversationSummary")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T08:56:25.148764+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConversationSummaryModel {

  private String id;

  private String title;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime lastMessageDate;

  private Boolean isRunning;

  public AppConversationSummaryModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppConversationSummaryModel(String id, String title, OffsetDateTime lastMessageDate, Boolean isRunning) {
    this.id = id;
    this.title = title;
    this.lastMessageDate = lastMessageDate;
    this.isRunning = isRunning;
  }

  public AppConversationSummaryModel id(String id) {
    this.id = id;
    return this;
  }

  /**
   * Get id
   * @return id
   */
  @NotNull 
  @Schema(name = "id", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(String id) {
    this.id = id;
  }

  public AppConversationSummaryModel title(String title) {
    this.title = title;
    return this;
  }

  /**
   * The start of the first message.
   * @return title
   */
  @NotNull 
  @Schema(name = "title", description = "The start of the first message.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("title")
  public String getTitle() {
    return title;
  }

  @JsonProperty("title")
  public void setTitle(String title) {
    this.title = title;
  }

  public AppConversationSummaryModel lastMessageDate(OffsetDateTime lastMessageDate) {
    this.lastMessageDate = lastMessageDate;
    return this;
  }

  /**
   * Get lastMessageDate
   * @return lastMessageDate
   */
  @NotNull @Valid 
  @Schema(name = "lastMessageDate", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("lastMessageDate")
  public OffsetDateTime getLastMessageDate() {
    return lastMessageDate;
  }

  @JsonProperty("lastMessageDate")
  public void setLastMessageDate(OffsetDateTime lastMessageDate) {
    this.lastMessageDate = lastMessageDate;
  }

  public AppConversationSummaryModel isRunning(Boolean isRunning) {
    this.isRunning = isRunning;
    return this;
  }

  /**
   * Whether an answer is running.
   * @return isRunning
   */
  @NotNull 
  @Schema(name = "isRunning", description = "Whether an answer is running.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("isRunning")
  public Boolean getIsRunning() {
    return isRunning;
  }

  @JsonProperty("isRunning")
  public void setIsRunning(Boolean isRunning) {
    this.isRunning = isRunning;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppConversationSummaryModel appConversationSummary = (AppConversationSummaryModel) o;
    return Objects.equals(this.id, appConversationSummary.id) &&
        Objects.equals(this.title, appConversationSummary.title) &&
        Objects.equals(this.lastMessageDate, appConversationSummary.lastMessageDate) &&
        Objects.equals(this.isRunning, appConversationSummary.isRunning);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, title, lastMessageDate, isRunning);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConversationSummaryModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    lastMessageDate: ").append(toIndentedString(lastMessageDate)).append("\n");
    sb.append("    isRunning: ").append(toIndentedString(isRunning)).append("\n");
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

