package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppChatFileModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationEndReasonModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationMessageRoleModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationMessageStateModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationRequestModel;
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
 * A message of the person or an answer of the agent.
 */

@Schema(name = "AppConversationMessage", description = "A message of the person or an answer of the agent.")
@JsonTypeName("AppConversationMessage")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T08:56:25.148764+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConversationMessageModel {

  private String id;

  private AppConversationMessageRoleModel role;

  private AppConversationMessageStateModel state;

  private JsonNullable<AppConversationEndReasonModel> endReason = JsonNullable.<AppConversationEndReasonModel>undefined();

  private String text;

  private List<@Valid AppChatFileModel> files = new ArrayList<>();

  private List<@Valid AppConversationRequestModel> requests = new ArrayList<>();

  public AppConversationMessageModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppConversationMessageModel(String id, AppConversationMessageRoleModel role, AppConversationMessageStateModel state, AppConversationEndReasonModel endReason, String text) {
    this.id = id;
    this.role = role;
    this.state = state;
    this.endReason = JsonNullable.of(endReason);
    this.text = text;
  }

  public AppConversationMessageModel id(String id) {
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

  public AppConversationMessageModel role(AppConversationMessageRoleModel role) {
    this.role = role;
    return this;
  }

  /**
   * Get role
   * @return role
   */
  @NotNull @Valid 
  @Schema(name = "role", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("role")
  public AppConversationMessageRoleModel getRole() {
    return role;
  }

  @JsonProperty("role")
  public void setRole(AppConversationMessageRoleModel role) {
    this.role = role;
  }

  public AppConversationMessageModel state(AppConversationMessageStateModel state) {
    this.state = state;
    return this;
  }

  /**
   * Get state
   * @return state
   */
  @NotNull @Valid 
  @Schema(name = "state", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("state")
  public AppConversationMessageStateModel getState() {
    return state;
  }

  @JsonProperty("state")
  public void setState(AppConversationMessageStateModel state) {
    this.state = state;
  }

  public AppConversationMessageModel endReason(AppConversationEndReasonModel endReason) {
    this.endReason = JsonNullable.of(endReason);
    return this;
  }

  /**
   * Why an answer ended early, or null.
   * @return endReason
   */
  /* @Present */ @Valid 
  @Schema(name = "endReason", description = "Why an answer ended early, or null.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("endReason")
  public JsonNullable<AppConversationEndReasonModel> getEndReason() {
    return endReason;
  }

  @JsonProperty("endReason")
  public void setEndReason(JsonNullable<AppConversationEndReasonModel> endReason) {
    this.endReason = endReason;
  }

  public AppConversationMessageModel text(String text) {
    this.text = text;
    return this;
  }

  /**
   * Markdown in an answer. The text comes from an AI model, so show it as text and never as HTML.
   * @return text
   */
  @NotNull 
  @Schema(name = "text", description = "Markdown in an answer. The text comes from an AI model, so show it as text and never as HTML.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("text")
  public String getText() {
    return text;
  }

  @JsonProperty("text")
  public void setText(String text) {
    this.text = text;
  }

  public AppConversationMessageModel files(List<@Valid AppChatFileModel> files) {
    this.files = files;
    return this;
  }

  public AppConversationMessageModel addFilesItem(AppChatFileModel filesItem) {
    if (this.files == null) {
      this.files = new ArrayList<>();
    }
    this.files.add(filesItem);
    return this;
  }

  /**
   * The files the person sent; absent without files.
   * @return files
   */
  
  @Schema(name = "files", description = "The files the person sent; absent without files.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("files")
  public List<@Valid AppChatFileModel> getFiles() {
    return files;
  }

  @JsonProperty("files")
  public void setFiles(List<@Valid AppChatFileModel> files) {
    this.files = files;
  }

  public AppConversationMessageModel requests(List<@Valid AppConversationRequestModel> requests) {
    this.requests = requests;
    return this;
  }

  public AppConversationMessageModel addRequestsItem(AppConversationRequestModel requestsItem) {
    if (this.requests == null) {
      this.requests = new ArrayList<>();
    }
    this.requests.add(requestsItem);
    return this;
  }

  /**
   * The approvals and questions of an answer, the oldest first; absent without requests. The answer waits while the last one is open.
   * @return requests
   */
  
  @Schema(name = "requests", description = "The approvals and questions of an answer, the oldest first; absent without requests. The answer waits while the last one is open.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("requests")
  public List<@Valid AppConversationRequestModel> getRequests() {
    return requests;
  }

  @JsonProperty("requests")
  public void setRequests(List<@Valid AppConversationRequestModel> requests) {
    this.requests = requests;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppConversationMessageModel appConversationMessage = (AppConversationMessageModel) o;
    return Objects.equals(this.id, appConversationMessage.id) &&
        Objects.equals(this.role, appConversationMessage.role) &&
        Objects.equals(this.state, appConversationMessage.state) &&
        Objects.equals(this.endReason, appConversationMessage.endReason) &&
        Objects.equals(this.text, appConversationMessage.text) &&
        Objects.equals(this.files, appConversationMessage.files) &&
        Objects.equals(this.requests, appConversationMessage.requests);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, role, state, endReason, text, files, requests);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConversationMessageModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    role: ").append(toIndentedString(role)).append("\n");
    sb.append("    state: ").append(toIndentedString(state)).append("\n");
    sb.append("    endReason: ").append(toIndentedString(endReason)).append("\n");
    sb.append("    text: ").append(toIndentedString(text)).append("\n");
    sb.append("    files: ").append(toIndentedString(files)).append("\n");
    sb.append("    requests: ").append(toIndentedString(requests)).append("\n");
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

