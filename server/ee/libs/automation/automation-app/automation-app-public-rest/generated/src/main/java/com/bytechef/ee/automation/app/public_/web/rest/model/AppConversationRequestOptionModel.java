package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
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
 * AppConversationRequestOptionModel
 */

@JsonTypeName("AppConversationRequestOption")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T15:01:29.975170+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConversationRequestOptionModel {

  private String label;

  private JsonNullable<String> description = JsonNullable.<String>undefined();

  public AppConversationRequestOptionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppConversationRequestOptionModel(String label, String description) {
    this.label = label;
    this.description = JsonNullable.of(description);
  }

  public AppConversationRequestOptionModel label(String label) {
    this.label = label;
    return this;
  }

  /**
   * Get label
   * @return label
   */
  @NotNull 
  @Schema(name = "label", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("label")
  public String getLabel() {
    return label;
  }

  @JsonProperty("label")
  public void setLabel(String label) {
    this.label = label;
  }

  public AppConversationRequestOptionModel description(String description) {
    this.description = JsonNullable.of(description);
    return this;
  }

  /**
   * Get description
   * @return description
   */
  /* @Present */ 
  @Schema(name = "description", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("description")
  public JsonNullable<String> getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(JsonNullable<String> description) {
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
    AppConversationRequestOptionModel appConversationRequestOption = (AppConversationRequestOptionModel) o;
    return Objects.equals(this.label, appConversationRequestOption.label) &&
        Objects.equals(this.description, appConversationRequestOption.description);
  }

  @Override
  public int hashCode() {
    return Objects.hash(label, description);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConversationRequestOptionModel {\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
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

