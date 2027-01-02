package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppChatFileTypeModel;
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
 * AppChatFileModel
 */

@JsonTypeName("AppChatFile")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T08:56:25.148764+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppChatFileModel {

  private String id;

  private String name;

  private Long size;

  private AppChatFileTypeModel type;

  public AppChatFileModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppChatFileModel(String id, String name, Long size, AppChatFileTypeModel type) {
    this.id = id;
    this.name = name;
    this.size = size;
    this.type = type;
  }

  public AppChatFileModel id(String id) {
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

  public AppChatFileModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull 
  @Schema(name = "name", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public AppChatFileModel size(Long size) {
    this.size = size;
    return this;
  }

  /**
   * The size in bytes.
   * @return size
   */
  @NotNull 
  @Schema(name = "size", description = "The size in bytes.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("size")
  public Long getSize() {
    return size;
  }

  @JsonProperty("size")
  public void setSize(Long size) {
    this.size = size;
  }

  public AppChatFileModel type(AppChatFileTypeModel type) {
    this.type = type;
    return this;
  }

  /**
   * Get type
   * @return type
   */
  @NotNull @Valid 
  @Schema(name = "type", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("type")
  public AppChatFileTypeModel getType() {
    return type;
  }

  @JsonProperty("type")
  public void setType(AppChatFileTypeModel type) {
    this.type = type;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppChatFileModel appChatFile = (AppChatFileModel) o;
    return Objects.equals(this.id, appChatFile.id) &&
        Objects.equals(this.name, appChatFile.name) &&
        Objects.equals(this.size, appChatFile.size) &&
        Objects.equals(this.type, appChatFile.type);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, name, size, type);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppChatFileModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    size: ").append(toIndentedString(size)).append("\n");
    sb.append("    type: ").append(toIndentedString(type)).append("\n");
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

