package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppChatFileLimitsModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * An agent and the last conversation with it.
 */

@Schema(name = "AppChat", description = "An agent and the last conversation with it.")
@JsonTypeName("AppChat")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T08:56:25.148764+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppChatModel {

  private String agentLabel;

  private Boolean remembers;

  private JsonNullable<AppConversationModel> conversation = JsonNullable.<AppConversationModel>undefined();

  private Integer maxMessageLength;

  private AppChatFileLimitsModel files;

  public AppChatModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppChatModel(String agentLabel, Boolean remembers, AppConversationModel conversation, Integer maxMessageLength, AppChatFileLimitsModel files) {
    this.agentLabel = agentLabel;
    this.remembers = remembers;
    this.conversation = JsonNullable.of(conversation);
    this.maxMessageLength = maxMessageLength;
    this.files = files;
  }

  public AppChatModel agentLabel(String agentLabel) {
    this.agentLabel = agentLabel;
    return this;
  }

  /**
   * The name of the agent.
   * @return agentLabel
   */
  @NotNull 
  @Schema(name = "agentLabel", description = "The name of the agent.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("agentLabel")
  public String getAgentLabel() {
    return agentLabel;
  }

  @JsonProperty("agentLabel")
  public void setAgentLabel(String agentLabel) {
    this.agentLabel = agentLabel;
  }

  public AppChatModel remembers(Boolean remembers) {
    this.remembers = remembers;
    return this;
  }

  /**
   * Whether the agent remembers earlier messages of a conversation.
   * @return remembers
   */
  @NotNull 
  @Schema(name = "remembers", description = "Whether the agent remembers earlier messages of a conversation.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("remembers")
  public Boolean getRemembers() {
    return remembers;
  }

  @JsonProperty("remembers")
  public void setRemembers(Boolean remembers) {
    this.remembers = remembers;
  }

  public AppChatModel conversation(AppConversationModel conversation) {
    this.conversation = JsonNullable.of(conversation);
    return this;
  }

  /**
   * Get conversation
   * @return conversation
   */
  /* @Present */ @Valid 
  @Schema(name = "conversation", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("conversation")
  public JsonNullable<AppConversationModel> getConversation() {
    return conversation;
  }

  @JsonProperty("conversation")
  public void setConversation(JsonNullable<AppConversationModel> conversation) {
    this.conversation = conversation;
  }

  public AppChatModel maxMessageLength(Integer maxMessageLength) {
    this.maxMessageLength = maxMessageLength;
    return this;
  }

  /**
   * The most characters of a message.
   * @return maxMessageLength
   */
  @NotNull 
  @Schema(name = "maxMessageLength", description = "The most characters of a message.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("maxMessageLength")
  public Integer getMaxMessageLength() {
    return maxMessageLength;
  }

  @JsonProperty("maxMessageLength")
  public void setMaxMessageLength(Integer maxMessageLength) {
    this.maxMessageLength = maxMessageLength;
  }

  public AppChatModel files(AppChatFileLimitsModel files) {
    this.files = files;
    return this;
  }

  /**
   * Get files
   * @return files
   */
  @NotNull @Valid 
  @Schema(name = "files", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("files")
  public AppChatFileLimitsModel getFiles() {
    return files;
  }

  @JsonProperty("files")
  public void setFiles(AppChatFileLimitsModel files) {
    this.files = files;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppChatModel appChat = (AppChatModel) o;
    return Objects.equals(this.agentLabel, appChat.agentLabel) &&
        Objects.equals(this.remembers, appChat.remembers) &&
        Objects.equals(this.conversation, appChat.conversation) &&
        Objects.equals(this.maxMessageLength, appChat.maxMessageLength) &&
        Objects.equals(this.files, appChat.files);
  }

  @Override
  public int hashCode() {
    return Objects.hash(agentLabel, remembers, conversation, maxMessageLength, files);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppChatModel {\n");
    sb.append("    agentLabel: ").append(toIndentedString(agentLabel)).append("\n");
    sb.append("    remembers: ").append(toIndentedString(remembers)).append("\n");
    sb.append("    conversation: ").append(toIndentedString(conversation)).append("\n");
    sb.append("    maxMessageLength: ").append(toIndentedString(maxMessageLength)).append("\n");
    sb.append("    files: ").append(toIndentedString(files)).append("\n");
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

