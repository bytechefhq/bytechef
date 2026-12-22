package com.bytechef.ee.automation.configuration.public_.web.rest.model;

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
 * PublishProjectRequestModel
 */

@JsonTypeName("PublishProjectRequest")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T11:14:00.267378+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class PublishProjectRequestModel {

  private List<String> acknowledgedContentKeys = new ArrayList<>();

  private @Nullable String description;

  public PublishProjectRequestModel acknowledgedContentKeys(List<String> acknowledgedContentKeys) {
    this.acknowledgedContentKeys = acknowledgedContentKeys;
    return this;
  }

  public PublishProjectRequestModel addAcknowledgedContentKeysItem(String acknowledgedContentKeysItem) {
    if (this.acknowledgedContentKeys == null) {
      this.acknowledgedContentKeys = new ArrayList<>();
    }
    this.acknowledgedContentKeys.add(acknowledgedContentKeysItem);
    return this;
  }

  /**
   * The keys of the content the publisher acknowledges, as the publish review lists them: content that changed since it was accepted, which is published as last accepted, and content that needs a workflow the version does not have, whose calls to that workflow fail. Without its key, such content stops the publish with a conflict.
   * @return acknowledgedContentKeys
   */
  
  @Schema(name = "acknowledgedContentKeys", description = "The keys of the content the publisher acknowledges, as the publish review lists them: content that changed since it was accepted, which is published as last accepted, and content that needs a workflow the version does not have, whose calls to that workflow fail. Without its key, such content stops the publish with a conflict.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acknowledgedContentKeys")
  public List<String> getAcknowledgedContentKeys() {
    return acknowledgedContentKeys;
  }

  @JsonProperty("acknowledgedContentKeys")
  public void setAcknowledgedContentKeys(List<String> acknowledgedContentKeys) {
    this.acknowledgedContentKeys = acknowledgedContentKeys;
  }

  public PublishProjectRequestModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * The description of the published version.
   * @return description
   */
  
  @Schema(name = "description", description = "The description of the published version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PublishProjectRequestModel publishProjectRequest = (PublishProjectRequestModel) o;
    return Objects.equals(this.acknowledgedContentKeys, publishProjectRequest.acknowledgedContentKeys) &&
        Objects.equals(this.description, publishProjectRequest.description);
  }

  @Override
  public int hashCode() {
    return Objects.hash(acknowledgedContentKeys, description);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PublishProjectRequestModel {\n");
    sb.append("    acknowledgedContentKeys: ").append(toIndentedString(acknowledgedContentKeys)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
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

