package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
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
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T08:56:25.148764+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppMessageInputModel {

  private UUID clientMessageId;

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
        Objects.equals(this.text, appMessageInput.text);
  }

  @Override
  public int hashCode() {
    return Objects.hash(clientMessageId, text);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppMessageInputModel {\n");
    sb.append("    clientMessageId: ").append(toIndentedString(clientMessageId)).append("\n");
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

