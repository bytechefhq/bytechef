package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * AppMessageInputModel
 */

@JsonTypeName("AppMessageInput")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T09:31:59.260473+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppMessageInputModel {

  private UUID clientMessageId;

  private List<UUID> fileIds = new ArrayList<>();

  private String text;

  public AppMessageInputModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppMessageInputModel(UUID clientMessageId, String text) {
    this.clientMessageId = clientMessageId;
    this.text = text;
  }

  public AppMessageInputModel clientMessageId(UUID clientMessageId) {
    this.clientMessageId = clientMessageId;
    return this;
  }

  /**
   * A UUID the app makes for this message. Send the same one when the same message is sent again.
   * @return clientMessageId
   */
  @NotNull @Valid 
  @Schema(name = "clientMessageId", description = "A UUID the app makes for this message. Send the same one when the same message is sent again.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("clientMessageId")
  public UUID getClientMessageId() {
    return clientMessageId;
  }

  @JsonProperty("clientMessageId")
  public void setClientMessageId(UUID clientMessageId) {
    this.clientMessageId = clientMessageId;
  }

  public AppMessageInputModel fileIds(List<UUID> fileIds) {
    this.fileIds = fileIds;
    return this;
  }

  public AppMessageInputModel addFileIdsItem(UUID fileIdsItem) {
    if (this.fileIds == null) {
      this.fileIds = new ArrayList<>();
    }
    this.fileIds.add(fileIdsItem);
    return this;
  }

  /**
   * The ids of uploaded files that go with the message.
   * @return fileIds
   */
  
  @Schema(name = "fileIds", description = "The ids of uploaded files that go with the message.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("fileIds")
  public List<UUID> getFileIds() {
    return fileIds;
  }

  @JsonProperty("fileIds")
  public void setFileIds(List<UUID> fileIds) {
    this.fileIds = fileIds;
  }

  public AppMessageInputModel text(String text) {
    this.text = text;
    return this;
  }

  /**
   * The message of the person.
   * @return text
   */
  @NotNull 
  @Schema(name = "text", description = "The message of the person.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("text")
  public String getText() {
    return text;
  }

  @JsonProperty("text")
  public void setText(String text) {
    this.text = text;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppMessageInputModel appMessageInput = (AppMessageInputModel) o;
    return Objects.equals(this.clientMessageId, appMessageInput.clientMessageId) &&
        Objects.equals(this.fileIds, appMessageInput.fileIds) &&
        Objects.equals(this.text, appMessageInput.text);
  }

  @Override
  public int hashCode() {
    return Objects.hash(clientMessageId, fileIds, text);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppMessageInputModel {\n");
    sb.append("    clientMessageId: ").append(toIndentedString(clientMessageId)).append("\n");
    sb.append("    fileIds: ").append(toIndentedString(fileIds)).append("\n");
    sb.append("    text: ").append(toIndentedString(text)).append("\n");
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

