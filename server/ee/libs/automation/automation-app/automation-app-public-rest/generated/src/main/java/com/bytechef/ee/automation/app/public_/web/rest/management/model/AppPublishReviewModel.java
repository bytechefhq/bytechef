package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppPublishReviewStateModel;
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
 * What a project publish does with one app.
 */

@Schema(name = "AppPublishReview", description = "What a project publish does with one app.")
@JsonTypeName("AppPublishReview")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppPublishReviewModel {

  private @Nullable Long appId;

  private @Nullable String name;

  private @Nullable AppPublishReviewStateModel state;

  private @Nullable String details;

  private @Nullable Boolean needsAcceptedAfterSource;

  private @Nullable String contentKey;

  public AppPublishReviewModel appId(@Nullable Long appId) {
    this.appId = appId;
    return this;
  }

  /**
   * Get appId
   * @return appId
   */
  
  @Schema(name = "appId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("appId")
  public @Nullable Long getAppId() {
    return appId;
  }

  @JsonProperty("appId")
  public void setAppId(@Nullable Long appId) {
    this.appId = appId;
  }

  public AppPublishReviewModel name(@Nullable String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  
  @Schema(name = "name", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("name")
  public @Nullable String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(@Nullable String name) {
    this.name = name;
  }

  public AppPublishReviewModel state(@Nullable AppPublishReviewStateModel state) {
    this.state = state;
    return this;
  }

  /**
   * Get state
   * @return state
   */
  @Valid 
  @Schema(name = "state", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("state")
  public @Nullable AppPublishReviewStateModel getState() {
    return state;
  }

  @JsonProperty("state")
  public void setState(@Nullable AppPublishReviewStateModel state) {
    this.state = state;
  }

  public AppPublishReviewModel details(@Nullable String details) {
    this.details = details;
    return this;
  }

  /**
   * Get details
   * @return details
   */
  
  @Schema(name = "details", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("details")
  public @Nullable String getDetails() {
    return details;
  }

  @JsonProperty("details")
  public void setDetails(@Nullable String details) {
    this.details = details;
  }

  public AppPublishReviewModel needsAcceptedAfterSource(@Nullable Boolean needsAcceptedAfterSource) {
    this.needsAcceptedAfterSource = needsAcceptedAfterSource;
    return this;
  }

  /**
   * Whether the accepted needs changed after the accepted screen was accepted, so that the last accepted version may not fit together.
   * @return needsAcceptedAfterSource
   */
  
  @Schema(name = "needsAcceptedAfterSource", description = "Whether the accepted needs changed after the accepted screen was accepted, so that the last accepted version may not fit together.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("needsAcceptedAfterSource")
  public @Nullable Boolean getNeedsAcceptedAfterSource() {
    return needsAcceptedAfterSource;
  }

  @JsonProperty("needsAcceptedAfterSource")
  public void setNeedsAcceptedAfterSource(@Nullable Boolean needsAcceptedAfterSource) {
    this.needsAcceptedAfterSource = needsAcceptedAfterSource;
  }

  public AppPublishReviewModel contentKey(@Nullable String contentKey) {
    this.contentKey = contentKey;
    return this;
  }

  /**
   * The key to acknowledge on the publish, for CHANGED, WORKFLOW_MISSING and AGENT_MISSING. It is valid for the accepted content of this review only. SOURCE_UNREAD has none, because only a person in Studio or the chat can confirm that the source was read.
   * @return contentKey
   */
  
  @Schema(name = "contentKey", description = "The key to acknowledge on the publish, for CHANGED, WORKFLOW_MISSING and AGENT_MISSING. It is valid for the accepted content of this review only. SOURCE_UNREAD has none, because only a person in Studio or the chat can confirm that the source was read.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("contentKey")
  public @Nullable String getContentKey() {
    return contentKey;
  }

  @JsonProperty("contentKey")
  public void setContentKey(@Nullable String contentKey) {
    this.contentKey = contentKey;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppPublishReviewModel appPublishReview = (AppPublishReviewModel) o;
    return Objects.equals(this.appId, appPublishReview.appId) &&
        Objects.equals(this.name, appPublishReview.name) &&
        Objects.equals(this.state, appPublishReview.state) &&
        Objects.equals(this.details, appPublishReview.details) &&
        Objects.equals(this.needsAcceptedAfterSource, appPublishReview.needsAcceptedAfterSource) &&
        Objects.equals(this.contentKey, appPublishReview.contentKey);
  }

  @Override
  public int hashCode() {
    return Objects.hash(appId, name, state, details, needsAcceptedAfterSource, contentKey);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppPublishReviewModel {\n");
    sb.append("    appId: ").append(toIndentedString(appId)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    state: ").append(toIndentedString(state)).append("\n");
    sb.append("    details: ").append(toIndentedString(details)).append("\n");
    sb.append("    needsAcceptedAfterSource: ").append(toIndentedString(needsAcceptedAfterSource)).append("\n");
    sb.append("    contentKey: ").append(toIndentedString(contentKey)).append("\n");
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

